package com.myhuanxing.app.manager.mock

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationProvider
import android.location.provider.ProviderProperties
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.myhuanxing.app.data.CoordinateAuto
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.manager.log.RunLog

/**
 * Root-free location injection using Android's public test-provider API.
 *
 * No Xposed/LSPosed, no Root, no account, no server. The device owner must explicitly
 * select MyHuanXing as the mock-location app (developer options) or grant the app-op:
 *
 *   adb shell appops set com.myhuanxing.app android:mock_location allow
 *
 * Android will still mark the injected locations as mock. Only one runtime mode should be
 * active at a time.
 *
 * Anti-real-location-flash measures (learned from mature open-source mock providers):
 *  - Register gps/network/fused with zero hardware/network requirements and ACCURACY_FINE so
 *    Android's fusion layer ranks our test providers highest.
 *  - Keep an internal LocationListener attached (including passive) so LocationManagerService
 *    immediately flushes mLastLocation caches for every provider.
 *  - Burst 40 x 120 ms on start, then inject every 200 ms continuously; a detected real-location
 *    overwrite triggers an immediate refill plus a 20-shot recovery burst, rebuilding the provider
 *    only when it is actually missing/disabled or the overwrite persists.
 *  - Verify getLastKnownLocation every 300 ms across gps/network/fused: a non-mock fix or a fix
 *    >75 m away from the target means the real location won. Avoid needless remove/add cycles here,
 *    because the brief gap lets SDKs such as AMap cache the real fix for ~10 s.
 *  - Emit crisp GPS fix metadata (accuracy <= 3 m, elapsedRealtimeUncertaintyNanos,
 *    satellites/Cn0 extras) so third-party SDKs prefer our fix over Wi-Fi/cell triangulation.
 *
 * Lifecycle safety: adding/enabling providers is transactional — a failed start removes every
 * provider it added, and stopping always attempts removal even if disabling one provider fails,
 * so a failed start can never leave orphaned test providers behind.
 */
object MockProviderEngine {
    private const val TAG = "MyHuanXing.MockProvider"

    /** Order matters: GPS is the required base; NETWORK/fused are FLP reinforcements. */
    private val PROVIDERS = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        "fused",
    )

    private const val STARTUP_BURST_COUNT = 40
    private const val BURST_INTERVAL_MS = 120L
    private const val INJECT_INTERVAL_MS = 200L
    private const val RECOVERY_BURST_COUNT = 20
    private const val COVERAGE_CHECK_INTERVAL_MS = 300L
    private const val COVERAGE_DISTANCE_METERS = 75.0
    private const val PROVIDER_REBUILD_COOLDOWN_MS = 2_000L
    private const val CONSECUTIVE_OVERWRITES_BEFORE_REBUILD = 3
    private const val FOREGROUND_START_TIMEOUT_MS = 5_000L

    /** Dedicated ticker thread so binder calls never run on the main looper. */
    private val handler = Handler(HandlerThread("MockProviderTicker").apply { start() }.looper)

    /** Keeps AOSP LocationManagerService mLastLocation caches actively flushed. */
    private val keepAliveListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = Unit
    }

    @Volatile
    private var config: Config? = null

    @Volatile
    private var running = false

    data class Config(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float = 3f,
        val altitude: Double = 0.0,
        val speed: Float = 0f,
        val bearing: Float = 0f,
        val intervalMs: Long = 1000L,
    )

    /** Ticks pushed since the current start(); used for low-noise heartbeat diagnostics. */
    private var tickCount = 0L

    /** Number of providers that accepted the latest push. */
    @Volatile
    private var lastDelivered = 0

    /** Last reported failure set size so provider-specific errors are logged on transition only. */
    private var lastFailureCount = 0

    private var burstRemaining = 0
    private var recoveryBurstRemaining = 0
    private var consecutiveOverwrites = 0
    private var lastRebuildAttemptMillis = 0L
    private var lastCoverageCheckMillis = 0L
    private var keepAliveAttached = false
    private var activeProviders = emptyList<String>()

    /** Invalidates delayed startup checks when a session is stopped or restarted. */
    private var startupGeneration = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val current = config ?: return
            val now = System.currentTimeMillis()
            val error = push(current)
            tickCount++
            if (tickCount <= 5L || tickCount % 60L == 0L) {
                RunLog.i(
                    "Provider",
                    "tick #$tickCount delivered=$lastDelivered/${PROVIDERS.size}" +
                        (error?.let { " error=$it" } ?: ""),
                )
            }
            if (!running) return
            val manager = appContext?.getSystemService(LocationManager::class.java)
            if (manager != null && now - lastCoverageCheckMillis >= COVERAGE_CHECK_INTERVAL_MS) {
                lastCoverageCheckMillis = now
                verifyAndRecover(manager, current, now)
            }
            if (!running) return
            handler.postDelayed(this, nextDelayMillis(current))
        }
    }

    private fun nextDelayMillis(current: Config): Long = when {
        recoveryBurstRemaining > 0 -> {
            recoveryBurstRemaining--
            BURST_INTERVAL_MS
        }
        burstRemaining > 0 -> {
            burstRemaining--
            BURST_INTERVAL_MS
        }
        else -> INJECT_INTERVAL_MS.coerceAtMost(current.intervalMs.coerceAtLeast(100L))
    }

    /** Starts injecting. Returns null on success or a human-readable error. */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(context: Context, initial: Config): String? {
        // Tear down any leftover providers without stopping the keep-alive service: a restart
        // (new point, joystick frame, app restore) should not briefly drop the foreground
        // service that keeps this process alive once the user switches to the target app.
        stopInternal(context)
        val startupGenerationForThisStart = startupGeneration
        tickCount = 0L
        lastFailureCount = 0
        burstRemaining = STARTUP_BURST_COUNT
        recoveryBurstRemaining = 0
        consecutiveOverwrites = 0
        lastRebuildAttemptMillis = 0L
        lastCoverageCheckMillis = 0L
        appContext = context.applicationContext
        val prefs = com.myhuanxing.app.data.repository.PreferencesRepository(context.applicationContext)
        // Same derivation used when the pick's datum was saved (saveLastClickedLocation).
        mapDatumTag = CoordinateAuto.datumOfMapSource(prefs.getMapSource()).tag
        coordinateTag = prefs.getCoordinateSystem()
        val manager = context.getSystemService(LocationManager::class.java) ?: return "LocationManager unavailable"
        // Clean up leftovers first (process killed before stop(), or a stale provider from a
        // previous build), otherwise addTestProvider throws and the user is wrongly told they
        // lack the app-op. Attempting to remove an absent provider is harmless.
        PROVIDERS.forEach { removeProviderQuietly(manager, it) }

        val addedProviders = mutableListOf<String>()
        val providerResults = mutableListOf<String>()
        PROVIDERS.forEach { provider ->
            val added = registerProvider(manager, provider)
            if (added) addedProviders += provider
            providerResults += "$provider=${if (added) "ok" else "FAIL"}"
        }
        RunLog.i("Provider", "addTestProvider ${providerResults.joinToString(", ")}")

        val gpsAdded = LocationManager.GPS_PROVIDER in addedProviders
        if (!gpsAdded) {
            cleanupProviders(manager, addedProviders)
            MockProviderService.stop(context)
            return "Cannot create GPS test provider (${providerResults.joinToString(", ")}). " +
                "Check app-op: cmd appops get ${context.packageName} android:mock_location"
        }

        activeProviders = addedProviders
        attachKeepAlive(manager, addedProviders)
        config = initial
        running = true
        val pushError = push(initial)
        if (pushError != null) {
            running = false
            config = null
            detachKeepAlive(manager)
            activeProviders = emptyList()
            cleanupProviders(manager, addedProviders)
            MockProviderService.stop(context)
            return pushError
        }
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, BURST_INTERVAL_MS)
        // Keep this process unfrozen while the user is in a target app. Without a foreground
        // service the OS freezes MyHuanXing shortly after it leaves the screen, the push stops,
        // and the target app falls back to the real location within about a second.
        val serviceRequestAccepted = MockProviderService.start(context.applicationContext)
        RunLog.i(
            "Service",
            "foreground service start request accepted=$serviceRequestAccepted",
        )
        if (!serviceRequestAccepted) {
            stopInternal(context)
            MockProviderService.stop(context)
            return "Android rejected the foreground-service start request"
        }
        // startForegroundService() returning only means Android accepted the request. The
        // service must still execute onStartCommand() and successfully call startForeground().
        // Verify that asynchronously so we never block the main thread waiting for the service.
        handler.postDelayed({
            if (startupGeneration != startupGenerationForThisStart || !running) return@postDelayed
            if (!MockProviderService.isForegroundStarted()) {
                RunLog.e(
                    "Service",
                    "foreground service did not enter foreground within ${FOREGROUND_START_TIMEOUT_MS}ms; stopping provider session",
                )
                stopInternal(context.applicationContext)
                MockProviderService.stop(context.applicationContext)
            }
        }, FOREGROUND_START_TIMEOUT_MS)
        Log.i(
            TAG,
            "Mock provider started at ${initial.latitude}, ${initial.longitude}; " +
                "enabledProviders=${addedProviders.joinToString()}",
        )
        return null
    }

    /** Replaces the injected coordinate without restarting the provider. */
    @Synchronized
    fun update(next: Config) {
        config = next
        if (running) push(next)
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun stop(context: Context) {
        stopInternal(context)
        MockProviderService.stop(context)
    }

    /** Removes test providers and stops ticking without touching the foreground service. */
    @SuppressLint("MissingPermission")
    @Synchronized
    private fun stopInternal(context: Context) {
        startupGeneration++
        running = false
        handler.removeCallbacks(tick)
        config = null
        burstRemaining = 0
        recoveryBurstRemaining = 0
        consecutiveOverwrites = 0
        val manager = context.getSystemService(LocationManager::class.java)
        if (manager != null) {
            detachKeepAlive(manager)
            activeProviders = emptyList()
            PROVIDERS.forEach { removeProviderQuietly(manager, it) }
        }
        appContext = null
    }

    fun isRunning(): Boolean = running

    /**
     * True when the system currently lets this app act as the mock-location provider
     * (`android:mock_location` app-op is allowed). Used by the mode screen readiness card so
     * Developer mode shows its real prerequisites instead of LSPosed module / scope status.
     */
    fun isMockLocationGranted(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return@runCatching false
        appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_MOCK_LOCATION,
            Process.myUid(),
            context.packageName,
        ) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** Disables and removes [provider], continuing to the removal even if disabling failed. */
    @SuppressLint("MissingPermission")
    private fun removeProviderQuietly(manager: LocationManager, provider: String) {
        runCatching { manager.setTestProviderEnabled(provider, false) }
            .onFailure { Log.w(TAG, "Failed to disable $provider: ${it.message}") }
        runCatching { manager.removeTestProvider(provider) }
            .onFailure { Log.w(TAG, "Failed to remove $provider: ${it.message}") }
    }

    @SuppressLint("MissingPermission")
    private fun cleanupProviders(manager: LocationManager, providers: Collection<String>) {
        providers.forEach { removeProviderQuietly(manager, it) }
    }

    /** Registers one test provider with zero hardware requirements so FLP ranks it highest. */
    @SuppressLint("MissingPermission")
    private fun registerProvider(manager: LocationManager, provider: String): Boolean {
        runCatching { manager.removeTestProvider(provider) }
        val added = runCatching {
            manager.addTestProvider(
                provider,
                false, // requiresNetwork
                false, // requiresSatellite
                false, // requiresCell
                false, // hasMonetaryCost
                true,  // supportsAltitude
                true,  // supportsSpeed
                true,  // supportsBearing
                ProviderProperties.POWER_USAGE_LOW,
                ProviderProperties.ACCURACY_FINE,
            )
        }.onFailure {
            RunLog.w("Provider", "$provider add failed: ${it.javaClass.simpleName}: ${it.message}")
        }.isSuccess
        if (!added) return false

        // Registration alone is not readiness: status and enabled state must both succeed.
        val enabled = runCatching {
            manager.setTestProviderStatus(
                provider,
                LocationProvider.AVAILABLE,
                null,
                System.currentTimeMillis(),
            )
            manager.setTestProviderEnabled(provider, true)
            manager.isProviderEnabled(provider)
        }.onFailure {
            RunLog.w("Provider", "$provider enable failed: ${it.javaClass.simpleName}: ${it.message}")
        }.getOrDefault(false)

        if (!enabled) {
            RunLog.w("Provider", "$provider registered but is not enabled; rolling back")
            removeProviderQuietly(manager, provider)
            return false
        }
        return true
    }

    /** Keeps AOSP and passive last-known caches flushed while injecting. */
    @SuppressLint("MissingPermission")
    private fun attachKeepAlive(manager: LocationManager, providers: List<String>) {
        if (keepAliveAttached) return
        (providers + LocationManager.PASSIVE_PROVIDER).distinct().forEach { provider ->
            runCatching {
                manager.requestLocationUpdates(provider, 0L, 0f, keepAliveListener, handler.looper)
            }.onFailure {
                RunLog.w("Provider", "$provider keep-alive listener failed: ${it.javaClass.simpleName}")
            }
        }
        keepAliveAttached = true
    }

    @SuppressLint("MissingPermission")
    private fun detachKeepAlive(manager: LocationManager) {
        if (!keepAliveAttached) return
        runCatching { manager.removeUpdates(keepAliveListener) }
        keepAliveAttached = false
    }

    /**
     * Detects a real-location overwrite via getLastKnownLocation and repairs it.
     * A fresh last-known fix that is not marked mock, or sits >75 m from the target, means the
     * real location won the fusion race. Removing and re-adding a test provider opens a brief
     * window where the target app can read and cache the real fix (AMap holds it for ~10 s), so
     * we first refill the live provider and burst; a rebuild is reserved for a provider that is
     * actually missing/disabled or overwritten repeatedly.
     */
    @SuppressLint("MissingPermission")
    private fun verifyAndRecover(manager: LocationManager, current: Config, now: Long) {
        val (lat, lon) = injectedCoordinates(current)
        val candidates = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            "fused",
        )
        for (provider in candidates) {
            val observed = runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            val age = now - observed.time
            if (age < -1_000L || age > 5_000L) continue
            val isMock = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                observed.isMock
            } else {
                @Suppress("DEPRECATION")
                observed.isFromMockProvider
            }
            val distance = distanceMeters(observed.latitude, observed.longitude, lat, lon)
            val overwritten = !isMock || distance > COVERAGE_DISTANCE_METERS
            if (!overwritten) continue
            consecutiveOverwrites++
            RunLog.w(
                "Provider",
                "coverage detected on $provider: mock=$isMock distance=${distance.toInt()}m " +
                    "streak=$consecutiveOverwrites",
            )
            val exists = runCatching { manager.allProviders.contains(provider) }.getOrDefault(true)
            val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(true)
            val shouldRebuild = (!exists || !enabled ||
                consecutiveOverwrites >= CONSECUTIVE_OVERWRITES_BEFORE_REBUILD) &&
                now - lastRebuildAttemptMillis >= PROVIDER_REBUILD_COOLDOWN_MS
            if (shouldRebuild) {
                lastRebuildAttemptMillis = now
                consecutiveOverwrites = 0
                if (registerProvider(manager, provider)) {
                    if (provider !in activeProviders) activeProviders = activeProviders + provider
                    detachKeepAlive(manager)
                    attachKeepAlive(manager, activeProviders)
                    RunLog.i("Provider", "rebuilt $provider after persistent overwrite")
                } else {
                    RunLog.w("Provider", "recovery failed: cannot rebuild $provider")
                    return
                }
            }
            push(current)
            recoveryBurstRemaining = RECOVERY_BURST_COUNT
            return
        }
        consecutiveOverwrites = 0
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    private fun push(value: Config): String? {
        val (lat, lon) = injectedCoordinates(value)
        val manager = appContext?.getSystemService(LocationManager::class.java)
            ?: return "LocationManager unavailable"
        val now = System.currentTimeMillis()
        val elapsedNanos = SystemClock.elapsedRealtimeNanos()

        var delivered = 0
        var gpsDelivered = false
        val failures = mutableListOf<String>()
        PROVIDERS.forEach { provider ->
            val location = buildLocation(provider, lat, lon, value, now, elapsedNanos)
            var ok = runCatching { manager.setTestProviderLocation(provider, location) }.isSuccess
            if (!ok) {
                // OEM ROMs occasionally drop a test provider in the background; recover once.
                val dropped = runCatching { manager.getLastKnownLocation(provider) }.isFailure
                if (dropped && registerProvider(manager, provider)) {
                    RunLog.w("Provider", "$provider was dropped by ROM, rebuilt")
                    ok = runCatching { manager.setTestProviderLocation(provider, location) }.isSuccess
                }
            }
            if (ok) {
                delivered++
                if (provider == LocationManager.GPS_PROVIDER) gpsDelivered = true
            } else {
                failures += "$provider=${providerFailureKind(manager, provider)}"
            }
        }
        lastDelivered = delivered
        if (failures.size != lastFailureCount) {
            lastFailureCount = failures.size
            if (failures.isNotEmpty()) {
                RunLog.w(
                    "Provider",
                    "delivery $delivered/${PROVIDERS.size} failed: ${failures.joinToString(",")}",
                )
            }
        }
        // GPS is the required base provider; NETWORK/fused are optional on some ROMs.
        if (!gpsDelivered) {
            return "Injection failed: GPS test provider did not accept the location"
        }
        return null
    }

    /** Converts a picked coordinate into the system (WGS-84) datum. */
    private fun injectedCoordinates(value: Config): Pair<Double, Double> {
        // A picked coordinate is in the datum of the tiles it was picked on (AMap = GCJ-02,
        // OpenFreeMap = WGS-84), but setTestProviderLocation writes into Android's system
        // Location API, which is WGS-84 by contract. The target map SDK converts WGS-84 to its
        // own tile datum when drawing. Convert here in AUTO mode so a GCJ-02 pick isn't offset
        // a second time (~500 m, seen as the marker jumping across streets on AMap).
        // This is the app-process counterpart of the Xposed-side LocationUtil calibration,
        // so developer mode and hook mode agree on the injected datum.
        val datum = CoordinateSystem.fromTag(mapDatumTag)
        val target = CoordinateAuto.injectionTarget(coordinateTag)
        return CoordinateTransform.convert(value.latitude, value.longitude, datum, target)
    }

    /** Crisp fix metadata so third-party SDKs rank our mock fix above Wi-Fi/cell fusion. */
    private fun buildLocation(
        provider: String,
        lat: Double,
        lon: Double,
        value: Config,
        now: Long,
        elapsedNanos: Long,
    ): Location = Location(provider).apply {
        latitude = lat
        longitude = lon
        accuracy = value.accuracy.coerceAtMost(if (provider == LocationManager.GPS_PROVIDER) 3f else 5f)
        altitude = value.altitude
        speed = value.speed
        bearing = value.bearing
        time = now
        elapsedRealtimeNanos = elapsedNanos
        elapsedRealtimeUncertaintyNanos = 1_000_000.0
        verticalAccuracyMeters = (accuracy * 1.4f).coerceAtLeast(1.5f)
        speedAccuracyMetersPerSecond = 0.5f
        bearingAccuracyDegrees = 5.0f
        extras = Bundle().apply {
            putInt("satellites", 14)
            putFloat("meanCn0", 36.0f)
            putFloat("maxCn0", 42.0f)
        }
    }

    @SuppressLint("MissingPermission")
    private fun providerFailureKind(manager: LocationManager, provider: String): String {
        val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        val exists = runCatching { manager.allProviders.contains(provider) }.getOrDefault(false)
        return when {
            !exists -> "missing"
            !enabled -> "disabled"
            else -> "rejected"
        }
    }

    private fun distanceMeters(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
    ): Double {
        val radius = 6_371_000.0
        val lat1 = Math.toRadians(startLat)
        val lat2 = Math.toRadians(endLat)
        val dLat = Math.toRadians(endLat - startLat)
        val dLon = Math.toRadians(endLon - startLon)
        val a = sinHalf(dLat) * sinHalf(dLat) +
            kotlin.math.cos(lat1) * kotlin.math.cos(lat2) * sinHalf(dLon) * sinHalf(dLon)
        return 2.0 * radius * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1.0 - a))
    }

    private fun sinHalf(x: Double): Double = kotlin.math.sin(x / 2.0)

    /** Application context retained while running so the recurring tick can reach LocationManager. */
    @Volatile
    private var appContext: Context? = null

    /** Coordinate settings captured at start so push() can convert to the system (WGS-84) datum. */
    @Volatile
    private var mapDatumTag: String? = null
    @Volatile
    private var coordinateTag: String? = null
}
