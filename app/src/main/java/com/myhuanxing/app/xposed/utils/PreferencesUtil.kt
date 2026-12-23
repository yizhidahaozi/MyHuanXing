package com.myhuanxing.app.xposed.utils

import android.content.SharedPreferences
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.myhuanxing.app.data.DEFAULT_ACCURACY
import com.myhuanxing.app.data.DEFAULT_ALTITUDE
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_RANDOMIZE_RADIUS
import com.myhuanxing.app.data.DEFAULT_SPEED
import com.myhuanxing.app.data.DEFAULT_SPEED_ACCURACY
import com.myhuanxing.app.data.DEFAULT_VERTICAL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_WIFI_BSSID
import com.myhuanxing.app.data.DEFAULT_WIFI_RSSI
import com.myhuanxing.app.data.DEFAULT_WIFI_SSID
import com.myhuanxing.app.data.KEY_ACCURACY
import com.myhuanxing.app.data.KEY_ALTITUDE
import com.myhuanxing.app.data.DEFAULT_COORDINATE_SYSTEM
import com.myhuanxing.app.data.DEFAULT_ENABLE_WIFI_IDENTITY
import com.myhuanxing.app.data.DEFAULT_GPS_NOISE
import com.myhuanxing.app.data.DEFAULT_MAP_DATUM
import com.myhuanxing.app.data.DEFAULT_ENABLE_MOCK_LOCATION_MASK
import com.myhuanxing.app.data.DEFAULT_INJECTION_MODE
import com.myhuanxing.app.data.DEFAULT_RUNTIME_MODE
import com.myhuanxing.app.data.KEY_COORDINATE_SYSTEM
import com.myhuanxing.app.data.KEY_ENABLE_WIFI_IDENTITY
import com.myhuanxing.app.data.KEY_MAP_DATUM
import com.myhuanxing.app.data.KEY_INJECTION_MODE
import com.myhuanxing.app.data.KEY_PER_APP_PROFILES
import com.myhuanxing.app.data.ScopeProfile
import com.myhuanxing.app.data.ScopeProfiles
import com.myhuanxing.app.data.KEY_ENABLE_MOCK_LOCATION_MASK
import com.myhuanxing.app.data.KEY_ENABLE_SYSTEM_HOOKS
import com.myhuanxing.app.data.KEY_GNSS_ORBITS
import com.myhuanxing.app.data.KEY_GNSS_ORBITS_VERSION
import com.myhuanxing.app.data.KEY_GPS_NOISE
import com.myhuanxing.app.data.KEY_HIDE_FAKE_LOCATION_TOAST
import com.myhuanxing.app.data.KEY_IS_PLAYING
import com.myhuanxing.app.data.KEY_JOYSTICK_STATE
import com.myhuanxing.app.data.KEY_LAST_CLICKED_LOCATION
import com.myhuanxing.app.data.KEY_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.KEY_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.KEY_RANDOMIZE_RADIUS
import com.myhuanxing.app.data.KEY_RUNTIME_MODE
import com.myhuanxing.app.data.KEY_SPEED
import com.myhuanxing.app.data.KEY_SPEED_ACCURACY
import com.myhuanxing.app.data.KEY_TARGET_APPS
import com.myhuanxing.app.data.KEY_USE_ACCURACY
import com.myhuanxing.app.data.KEY_USE_ALTITUDE
import com.myhuanxing.app.data.KEY_USE_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.KEY_USE_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.KEY_USE_RANDOMIZE
import com.myhuanxing.app.data.KEY_USE_SPEED
import com.myhuanxing.app.data.KEY_USE_SPEED_ACCURACY
import com.myhuanxing.app.data.KEY_USE_VERTICAL_ACCURACY
import com.myhuanxing.app.data.KEY_VERTICAL_ACCURACY
import com.myhuanxing.app.data.KEY_WIFI_BSSID
import com.myhuanxing.app.data.KEY_WIFI_RSSI
import com.myhuanxing.app.data.KEY_WIFI_SSID
import com.myhuanxing.app.data.MAC_ADDRESS_REGEX
import com.myhuanxing.app.data.MAX_WIFI_RSSI
import com.myhuanxing.app.data.MIN_WIFI_RSSI
import com.myhuanxing.app.data.model.JoystickState
import com.myhuanxing.app.data.model.LastClickedLocation
import com.myhuanxing.app.data.normalizeWifiSsid
import com.myhuanxing.app.xposed.utils.PreferencesUtil.gson
import com.myhuanxing.app.xposed.utils.PreferencesUtil.init
import java.util.concurrent.atomic.AtomicLong

/**
 * Hook-side accessor for the LSPosed remote [SharedPreferences] written by the manager app.
 *
 * All spoofing settings (coordinates, toggles, target app list) live in the remote preference
 * group and are read here on every hook intercept, ensuring hooks always reflect the latest
 * manager state without requiring a process restart.
 *
 * Must be initialised via [init] before any getter is called. Typically called from
 * [com.myhuanxing.app.xposed.ModuleEntry.onPackageLoaded].
 */
object PreferencesUtil {
    private const val TAG = "[PreferencesUtil]"
    private val gson = Gson()

    /**
     * Optional logger wired in by [com.myhuanxing.app.xposed.ModuleEntry].
     * Routes log calls through the libxposed logging channel.
     */
    @Volatile var logger: ((Int, String, String) -> Unit)? = null
    private fun log(msg: String, priority: Int = Log.INFO) = logger?.invoke(priority, TAG, msg)

    @Volatile private var preferences: SharedPreferences? = null

    /**
     * IMPORTANT: must be held as a strong reference. [SharedPreferences] registers listeners
     * weakly, so a listener with no other reference will be GC'd and silently stop firing.
     */
    private val changeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        versionCounter.incrementAndGet()
        synchronized(cacheLock) {
            scopeProfilesRaw = null
            scopeProfilesValue = null
            targetAppsRaw = null
            targetAppsValue = null
        }
        log("Remote pref changed: $key")
    }

    /**
     * Monotonic counter bumped on every preference change. [LocationUtil] compares it to the
     * version its cached snapshot was built from, so an edited setting is picked up immediately
     * instead of waiting for the snapshot time-to-live to expire.
     */
    private val versionCounter = AtomicLong(0L)
    val version: Long get() = versionCounter.get()

    private val cacheLock = Any()
    @Volatile private var scopeProfilesRaw: String? = null
    @Volatile private var scopeProfilesValue: Map<String, ScopeProfile>? = null
    @Volatile private var targetAppsRaw: String? = null
    @Volatile private var targetAppsValue: Set<String>? = null

    /**
     * Initialises this util with the LSPosed remote [SharedPreferences] for the module's
     * settings group. Registers a change listener used for cache invalidation and logging.
     *
     * Safe to call multiple times — re-registering the same instance is a no-op, and a
     * different instance replaces the listener instead of leaking a duplicate registration.
     */
    @Synchronized
    fun init(prefs: SharedPreferences) {
        if (preferences === prefs) return
        preferences?.unregisterOnSharedPreferenceChangeListener(changeListener)
        preferences = prefs
        prefs.registerOnSharedPreferenceChangeListener(changeListener)
        versionCounter.incrementAndGet()
        synchronized(cacheLock) {
            scopeProfilesRaw = null
            scopeProfilesValue = null
            targetAppsRaw = null
            targetAppsValue = null
        }
        log("Initialized with remote preferences")
    }

    /**
     * Runtime mode selected in the manager. Developer / ROOT modes inject through Android's
     * test provider in the manager process, so hook installation must be suppressed in apps
     * that are still (accidentally) in the LSPosed scope.
     */
    fun getRuntimeMode(): String =
        preferences?.getString(KEY_RUNTIME_MODE, DEFAULT_RUNTIME_MODE) ?: DEFAULT_RUNTIME_MODE

    /** @return `true` if spoofing is currently active, `false`/`null` if not set. */
    fun getIsPlaying(): Boolean? = getPreference(KEY_IS_PLAYING)
    fun getLastClickedLocation(): LastClickedLocation? = getPreference(KEY_LAST_CLICKED_LOCATION)
    fun getUseAccuracy(): Boolean? = getPreference(KEY_USE_ACCURACY)
    fun getAccuracy(): Double? = getPreference(KEY_ACCURACY)
    fun getUseAltitude(): Boolean? = getPreference(KEY_USE_ALTITUDE)
    fun getAltitude(): Double? = getPreference(KEY_ALTITUDE)
    fun getUseRandomize(): Boolean? = getPreference(KEY_USE_RANDOMIZE)
    fun getRandomizeRadius(): Double? = getPreference(KEY_RANDOMIZE_RADIUS)
    fun getGpsNoise(): String =
        preferences?.getString(KEY_GPS_NOISE, DEFAULT_GPS_NOISE) ?: DEFAULT_GPS_NOISE
    fun getUseVerticalAccuracy(): Boolean? = getPreference(KEY_USE_VERTICAL_ACCURACY)
    fun getVerticalAccuracy(): Float? = getPreference(KEY_VERTICAL_ACCURACY)
    fun getUseMeanSeaLevel(): Boolean? = getPreference(KEY_USE_MEAN_SEA_LEVEL)
    fun getMeanSeaLevel(): Double? = getPreference(KEY_MEAN_SEA_LEVEL)
    fun getUseMeanSeaLevelAccuracy(): Boolean? = getPreference(KEY_USE_MEAN_SEA_LEVEL_ACCURACY)
    fun getMeanSeaLevelAccuracy(): Float? = getPreference(KEY_MEAN_SEA_LEVEL_ACCURACY)
    fun getUseSpeed(): Boolean? = getPreference(KEY_USE_SPEED)
    fun getSpeed(): Float? = getPreference(KEY_SPEED)
    fun getUseSpeedAccuracy(): Boolean? = getPreference(KEY_USE_SPEED_ACCURACY)
    fun getSpeedAccuracy(): Float? = getPreference(KEY_SPEED_ACCURACY)
    fun getHideFakeLocationToast(): Boolean? = getPreference(KEY_HIDE_FAKE_LOCATION_TOAST)
    fun getJoystickState(): JoystickState? = getPreference(KEY_JOYSTICK_STATE)
    fun getEnableSystemHooks(): Boolean = preferences?.getBoolean(KEY_ENABLE_SYSTEM_HOOKS, false) ?: false

    /** Coordinate system the target app expects. Defaults to [DEFAULT_COORDINATE_SYSTEM] (AUTO). */
    fun getCoordinateSystem(): String =
        preferences?.getString(KEY_COORDINATE_SYSTEM, DEFAULT_COORDINATE_SYSTEM) ?: DEFAULT_COORDINATE_SYSTEM

    /** Datum of the map tiles the picked point came from. Defaults to [DEFAULT_MAP_DATUM]. */
    fun getMapDatum(): String =
        preferences?.getString(KEY_MAP_DATUM, DEFAULT_MAP_DATUM) ?: DEFAULT_MAP_DATUM

    /** LSPosed hook-install timing selected in the manager (FAST / TWO_STAGE / CLASSIC). */
    fun getInjectionMode(): String =
        preferences?.getString(KEY_INJECTION_MODE, DEFAULT_INJECTION_MODE) ?: DEFAULT_INJECTION_MODE

    /**
     * Per-app overrides keyed by the package name of the process this hook set runs in.
     * The raw JSON string is compared first, so an unchanged profile map is served from cache
     * instead of being re-parsed on every hook call; an edited map is picked up immediately.
     */
    fun getScopeProfiles(): Map<String, ScopeProfile> {
        val raw = preferences?.getString(KEY_PER_APP_PROFILES, null)
        if (scopeProfilesRaw == raw) {
            scopeProfilesValue?.let { return it }
        }
        val parsed = ScopeProfiles.parse(raw)
        synchronized(cacheLock) {
            scopeProfilesRaw = raw
            scopeProfilesValue = parsed
        }
        return parsed
    }

    /** Coordinate system for [packageName], falling back to the global setting. */
    fun getCoordinateSystemFor(packageName: String?): String =
        ScopeProfiles.coordinateSystemFor(getScopeProfiles(), packageName, getCoordinateSystem())

    /** Randomize flag for [packageName], falling back to the global setting. */
    fun getUseRandomizeFor(packageName: String?): Boolean =
        ScopeProfiles.useRandomizeFor(getScopeProfiles(), packageName, getUseRandomize() ?: false)

    /** Randomize radius for [packageName], falling back to the global setting. */
    fun getRandomizeRadiusFor(packageName: String?): Double =
        ScopeProfiles.randomizeRadiusFor(
            getScopeProfiles(), packageName, getRandomizeRadius() ?: DEFAULT_RANDOMIZE_RADIUS
        )

    /** GPS noise tag for [packageName], falling back to the global setting. */
    fun getGpsNoiseFor(packageName: String?): String =
        ScopeProfiles.gpsNoiseFor(getScopeProfiles(), packageName, getGpsNoise())

    /** Opt-in mock-location flag masking, adapted from auag0/HideMockLocation. */
    fun getEnableMockLocationMask(): Boolean =
        preferences?.getBoolean(KEY_ENABLE_MOCK_LOCATION_MASK, DEFAULT_ENABLE_MOCK_LOCATION_MASK)
            ?: DEFAULT_ENABLE_MOCK_LOCATION_MASK
    fun getGnssOrbits(): String? = preferences?.getString(KEY_GNSS_ORBITS, null)
    fun getGnssOrbitsVersion(): Long = preferences?.getLong(KEY_GNSS_ORBITS_VERSION, 0L) ?: 0L

    fun getWifiSsid(): String =
        normalizeWifiSsid(preferences?.getString(KEY_WIFI_SSID, DEFAULT_WIFI_SSID))

    fun getWifiBssid(): String =
        preferences?.getString(KEY_WIFI_BSSID, DEFAULT_WIFI_BSSID)?.trim()?.takeIf(MAC_ADDRESS_REGEX::matches)
            ?: DEFAULT_WIFI_BSSID

    fun getWifiRssi(): Int =
        preferences?.getInt(KEY_WIFI_RSSI, DEFAULT_WIFI_RSSI)?.coerceIn(MIN_WIFI_RSSI, MAX_WIFI_RSSI)
            ?: DEFAULT_WIFI_RSSI

    /** Whether the optional Wi-Fi identity spoofing feature is enabled in the manager. */
    fun getEnableWifiIdentity(): Boolean =
        preferences?.getBoolean(KEY_ENABLE_WIFI_IDENTITY, DEFAULT_ENABLE_WIFI_IDENTITY)
            ?: DEFAULT_ENABLE_WIFI_IDENTITY

    /**
     * Returns the set of package names selected by the user as spoofing targets.
     *
     * Stored as a JSON array in remote preferences and parsed on each call.
     * Returns an empty set if preferences are uninitialised, the key is absent, or parsing fails.
     */
    fun getTargetApps(): Set<String> {
        val prefs = preferences ?: return emptySet()
        val json = prefs.getString(KEY_TARGET_APPS, null)
        if (targetAppsRaw == json) {
            targetAppsValue?.let { return it }
        }
        val parsed = if (json == null) {
            emptySet()
        } else {
            runCatching {
                val type = object : TypeToken<List<String>>() {}.type
                gson.fromJson<List<String>?>(json, type)?.toSet() ?: emptySet()
            }.onFailure { log("Error parsing $KEY_TARGET_APPS JSON: ${it.message}", Log.ERROR) }
                .getOrDefault(emptySet())
        }
        synchronized(cacheLock) {
            targetAppsRaw = json
            targetAppsValue = parsed
        }
        return parsed
    }

    /**
     * Generic preference reader. Dispatches to the correct [SharedPreferences] getter based
     * on the reified type [T]:
     * - [Double] — stored as raw long bits via [java.lang.Double.doubleToRawLongBits] to work
     *   around the lack of a `putDouble` API on [SharedPreferences].
     * - [Float] / [Boolean] — stored natively.
     * - Everything else — stored as a JSON string and deserialised with [gson].
     *
     * Returns `null` if preferences are not yet initialised or the key is absent.
     */
    private inline fun <reified T> getPreference(key: String): T? {
        val preferences = preferences ?: return null
        return when (T::class) {
            Double::class -> {
                val defaultValue = when (key) {
                    KEY_ACCURACY -> java.lang.Double.doubleToRawLongBits(DEFAULT_ACCURACY)
                    KEY_ALTITUDE -> java.lang.Double.doubleToRawLongBits(DEFAULT_ALTITUDE)
                    KEY_RANDOMIZE_RADIUS -> java.lang.Double.doubleToRawLongBits(DEFAULT_RANDOMIZE_RADIUS)
                    KEY_MEAN_SEA_LEVEL -> java.lang.Double.doubleToRawLongBits(DEFAULT_MEAN_SEA_LEVEL)
                    else -> -1L
                }
                val bits = preferences.getLong(key, defaultValue)
                java.lang.Double.longBitsToDouble(bits) as? T
            }
            Float::class -> {
                val defaultValue = when (key) {
                    KEY_VERTICAL_ACCURACY -> DEFAULT_VERTICAL_ACCURACY
                    KEY_MEAN_SEA_LEVEL_ACCURACY -> DEFAULT_MEAN_SEA_LEVEL_ACCURACY
                    KEY_SPEED -> DEFAULT_SPEED
                    KEY_SPEED_ACCURACY -> DEFAULT_SPEED_ACCURACY
                    else -> -1f
                }
                preferences.getFloat(key, defaultValue) as? T
            }
            Boolean::class -> preferences.getBoolean(key, false) as? T
            else -> {
                val json = preferences.getString(key, null) ?: return null
                runCatching { gson.fromJson(json, T::class.java) }
                    .onFailure { log("Error parsing $key JSON: ${it.message}", Log.ERROR) }
                    .getOrNull()
            }
        }
    }

}
