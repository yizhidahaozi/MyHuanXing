package com.myhuanxing.app.manager.mock

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.LocationProvider
import android.location.provider.ProviderProperties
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
 * We feed three providers on every tick: GPS, NETWORK and the hidden "fused" provider.
 * Modern Android's Fused Location Provider cross-checks GPS against Wi-Fi/cell scans and can
 * snap the marker back to the real position ("rubber-banding" — seen as the map dot jumping
 * across streets). Fillings all three channels makes FLP accept our fix instead of the real one.
 * A provider that cannot be added/enabled is simply skipped; GPS is the only required one.
 *
 * Lifecycle safety: adding/enabling providers is transactional — a failed start removes every
 * provider it added, and stopping always attempts removal even if disabling one provider fails,
 * so a failed start can never leave orphaned test providers behind.
 */
object MockProviderEngine {
    private const val TAG = "MyHuanXing.MockProvider"

    /** Order matters: GPS is the required base; NETWORK/fused are best-effort FLP reinforcements. */
    private val PROVIDERS = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        "fused",
    )

    /** Dedicated ticker thread so the 1 Hz binder calls never run on the main looper. */
    private val handler = Handler(HandlerThread("MockProviderTicker").apply { start() }.looper)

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

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val current = config ?: return
            val error = push(current)
            tickCount++
            if (tickCount <= 5L || tickCount % 60L == 0L) {
                RunLog.i(
                    "Provider",
                    "tick #$tickCount delivered=$lastDelivered/${PROVIDERS.size}" +
                        (error?.let { " error=$it" } ?: ""),
                )
            }
            if (running) {
                handler.postDelayed(this, current.intervalMs.coerceAtLeast(100L))
            }
        }
    }

    /** Starts injecting. Returns null on success or a human-readable error. */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(context: Context, initial: Config): String? {
        // Tear down any leftover providers without stopping the keep-alive service: a restart
        // (new point, joystick frame, app restore) should not briefly drop the foreground
        // service that keeps this process alive once the user switches to the target app.
        stopInternal(context)
        tickCount = 0L
        lastFailureCount = 0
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
            val added = runCatching {
                manager.addTestProvider(
                    provider,
                    false, // requiresNetwork
                    provider == LocationManager.GPS_PROVIDER, // requiresSatellite: only GPS
                    false, // requiresCell
                    false, // hasMonetaryCost
                    true,  // supportsAltitude
                    true,  // supportsSpeed
                    true,  // supportsBearing
                    ProviderProperties.POWER_USAGE_LOW, // powerRequirement: POWER_LOW
                    ProviderProperties.ACCURACY_FINE, // accuracy: ACCURACY_FINE
                )
            }.onFailure {
                RunLog.w(
                    "Provider",
                    "$provider add failed: ${it.javaClass.simpleName}: ${it.message}"
                )
            }.isSuccess
            if (added) {
                addedProviders += provider
                // Android 11+ OEM ROMs may treat a newly added test provider as unavailable
                // until its status is explicitly set, so clients silently keep the real fix.
                // Status/enable failures are non-fatal once the provider itself exists; location
                // delivery is verified by the initial push below.
                runCatching {
                    manager.setTestProviderStatus(
                        provider,
                        LocationProvider.AVAILABLE,
                        null,
                        System.currentTimeMillis(),
                    )
                    manager.setTestProviderEnabled(provider, true)
                }.onFailure {
                    RunLog.w("Provider", "$provider enable failed: ${it.javaClass.simpleName}: ${it.message}")
                }
            }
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

        config = initial
        running = true
        val pushError = push(initial)
        if (pushError != null) {
            running = false
            config = null
            cleanupProviders(manager, addedProviders)
            MockProviderService.stop(context)
            return pushError
        }
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, initial.intervalMs.coerceAtLeast(100L))
        // Keep this process unfrozen while the user is in a target app. Without a foreground
        // service the OS freezes MyHuanXing shortly after it leaves the screen, the 1 Hz push
        // stops, and the target app falls back to the real location within about a second.
        MockProviderService.start(context.applicationContext)
        Log.i(TAG, "Mock provider started at ${initial.latitude}, ${initial.longitude} on ${PROVIDERS.size} providers")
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
        running = false
        handler.removeCallbacks(tick)
        config = null
        val manager = context.getSystemService(LocationManager::class.java)
        if (manager != null) {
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

    @SuppressLint("MissingPermission")
    @Synchronized
    private fun push(value: Config): String? {
        // A picked coordinate is in the datum of the tiles it was picked on (AMap = GCJ-02,
        // OpenFreeMap = WGS-84), but setTestProviderLocation writes into Android's system
        // Location API, which is WGS-84 by contract. The target map SDK converts WGS-84 to its
        // own tile datum when drawing. Convert here in AUTO mode so a GCJ-02 pick isn't offset
        // a second time (~500 m, seen as the marker jumping across streets on AMap).
        // This is the app-process counterpart of the Xposed-side LocationUtil calibration,
        // so developer mode and hook mode agree on the injected datum.
        val datum = CoordinateSystem.fromTag(mapDatumTag)
        val target = CoordinateAuto.injectionTarget(coordinateTag)
        val (lat, lon) = CoordinateTransform.convert(value.latitude, value.longitude, datum, target)
        val manager = appContext?.getSystemService(LocationManager::class.java)
            ?: return "LocationManager unavailable"
        val now = System.currentTimeMillis()
        val elapsedNanos = SystemClock.elapsedRealtimeNanos()

        var delivered = 0
        val failures = mutableListOf<String>()
        PROVIDERS.forEach { provider ->
            val location = Location(provider).apply {
                latitude = lat
                longitude = lon
                accuracy = value.accuracy
                altitude = value.altitude
                speed = value.speed
                bearing = value.bearing
                time = now
                elapsedRealtimeNanos = elapsedNanos
            }
            runCatching { manager.setTestProviderLocation(provider, location) }
                .onSuccess { delivered++ }
                .onFailure { failures += "$provider=${it.javaClass.simpleName}" }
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
        // Only GPS is required; a missing NETWORK/fused provider is a normal no-op on some ROMs.
        return if (delivered == 0) "Injection failed: no test provider accepted the location" else null
    }

    /** Application context retained while running so the recurring tick can reach LocationManager. */
    @Volatile
    private var appContext: Context? = null

    /** Coordinate settings captured at start so push() can convert to the system (WGS-84) datum. */
    @Volatile
    private var mapDatumTag: String? = null
    @Volatile
    private var coordinateTag: String? = null
}
