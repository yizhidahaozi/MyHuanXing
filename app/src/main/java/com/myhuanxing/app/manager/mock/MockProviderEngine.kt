package com.myhuanxing.app.manager.mock

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.LocationProvider
import android.os.Handler
import android.os.Looper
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
 * Android will still mark the injected locations as mock; enable the optional
 * mock-location masking hooks in the Xposed path when that matters for your test.
 * Only one runtime mode should be active at a time.
 *
 * We feed three providers on every tick: GPS, NETWORK and the hidden "fused" provider.
 * Modern Android's Fused Location Provider cross-checks GPS against Wi-Fi/cell scans and can
 * snap the marker back to the real position ("rubber-banding" — seen as the map dot jumping
 * across streets). Fillings all three channels makes FLP accept our fix instead of the real one.
 * A provider that cannot be added/enabled is simply skipped; GPS is the only required one.
 */
object MockProviderEngine {
    private const val TAG = "MyHuanXing.MockProvider"

    /** Order matters: GPS is the required base; NETWORK/fused are best-effort FLP reinforcements. */
    private val PROVIDERS = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        "fused",
    )

    private val handler = Handler(Looper.getMainLooper())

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

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val current = config ?: return
            push(current)?.let { Log.w(TAG, it) }
            handler.postDelayed(this, current.intervalMs.coerceAtLeast(100L))
        }
    }

    /** Starts injecting. Returns null on success or a human-readable error. */
    @SuppressLint("MissingPermission")
    fun start(context: Context, initial: Config): String? {
        stop(context)
        appContext = context.applicationContext
        val prefs = com.myhuanxing.app.data.repository.PreferencesRepository(context.applicationContext)
        // Same derivation used when the pick's datum was saved (saveLastClickedLocation).
        mapDatumTag = CoordinateAuto.datumOfMapSource(prefs.getMapSource()).tag
        coordinateTag = prefs.getCoordinateSystem()
        val manager = context.getSystemService(LocationManager::class.java) ?: return "LocationManager unavailable"
        // Clean up leftovers first (process killed before stop(), or a stale provider from a
        // previous build), otherwise addTestProvider throws and the user is wrongly told they
        // lack the app-op. Attempting to remove an absent provider is harmless.
        PROVIDERS.forEach { runCatching { manager.removeTestProvider(it) } }

        var gpsAdded = false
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
                    1,     // powerRequirement: POWER_LOW
                    1,     // accuracy: ACCURACY_FINE
                )
                // Android 11+ OEM ROMs may treat a newly added test provider as unavailable
                // until its status is explicitly set, so clients silently keep the real fix.
                manager.setTestProviderStatus(
                    provider,
                    LocationProvider.AVAILABLE,
                    null,
                    System.currentTimeMillis(),
                )
                manager.setTestProviderEnabled(provider, true)
            }.onFailure {
                RunLog.w(
                    "Provider",
                    "$provider add failed: ${it.javaClass.simpleName}: ${it.message}"
                )
            }.isSuccess
            providerResults += "$provider=${if (added) "ok" else "FAIL"}"
            if (provider == LocationManager.GPS_PROVIDER) gpsAdded = added
        }
        RunLog.i("Provider", "addTestProvider ${providerResults.joinToString(", ")}")
        if (!gpsAdded) {
            return "Cannot create GPS test provider (${providerResults.joinToString(", ")}). " +
                "Check app-op: cmd appops get ${context.packageName} android:mock_location"
        }
        config = initial
        running = true
        push(initial)?.let {
            running = false
            return it
        }
        handler.postDelayed(tick, initial.intervalMs.coerceAtLeast(100L))
        Log.i(TAG, "Mock provider started at ${initial.latitude}, ${initial.longitude} on ${PROVIDERS.size} providers")
        return null
    }

    /** Replaces the injected coordinate without restarting the provider. */
    fun update(next: Config) {
        config = next
        if (running) push(next)
    }

    @SuppressLint("MissingPermission")
    fun stop(context: Context) {
        running = false
        handler.removeCallbacks(tick)
        config = null
        val manager = context.getSystemService(LocationManager::class.java) ?: return
        PROVIDERS.forEach { provider ->
            runCatching {
                manager.setTestProviderEnabled(provider, false)
                manager.removeTestProvider(provider)
            }.onFailure { Log.w(TAG, "Failed to remove $provider: ${it.message}") }
        }
    }

    fun isRunning(): Boolean = running

    @SuppressLint("MissingPermission")
    private fun push(value: Config): String? {
        // A picked coordinate is in the datum of the tiles it was picked on (AMap = GCJ-02,
        // OpenFreeMap = WGS-84), but setTestProviderLocation writes into Android's system
        // Location API, which is WGS-84 by contract. The target map SDK converts WGS-84 to its
        // own tile datum when drawing. Convert here in AUTO mode so a GCJ-02 pick isn't offset
        // a second time (~500 m, seen as the marker jumping across streets on AMap).
        // This is the app-process counterpart of the Xposed-side LocationUtil calibration,
        // so developer mode, ROOT mode and hook mode all agree on the injected datum.
        val datum = CoordinateSystem.fromTag(mapDatumTag)
        val target = CoordinateAuto.injectionTarget(coordinateTag)
        val (lat, lon) = CoordinateTransform.convert(value.latitude, value.longitude, datum, target)
        val manager = appContext?.getSystemService(LocationManager::class.java)
            ?: return "LocationManager unavailable"
        val now = System.currentTimeMillis()
        val elapsedNanos = SystemClock.elapsedRealtimeNanos()

        var delivered = 0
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
            val ok = runCatching { manager.setTestProviderLocation(provider, location) }.isSuccess
            if (ok) delivered++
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
