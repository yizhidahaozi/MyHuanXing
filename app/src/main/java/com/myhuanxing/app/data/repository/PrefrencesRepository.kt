// PreferencesRepository.kt
package com.myhuanxing.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken
import com.myhuanxing.app.data.CoordinateAuto
import com.myhuanxing.app.data.DEFAULT_COORDINATE_SYSTEM
import com.myhuanxing.app.data.DEFAULT_MAP_DATUM
import com.myhuanxing.app.data.DEFAULT_ENABLE_MOCK_LOCATION_MASK
import com.myhuanxing.app.data.DEFAULT_RUNTIME_MODE
import com.myhuanxing.app.data.KEY_COORDINATE_SYSTEM
import com.myhuanxing.app.data.KEY_MAP_DATUM
import com.myhuanxing.app.data.KEY_ENABLE_MOCK_LOCATION_MASK
import com.myhuanxing.app.data.KEY_GPS_NOISE
import com.myhuanxing.app.data.KEY_PREF_MIGRATION_VERSION
import com.myhuanxing.app.data.KEY_PERMISSIONS_GATE_DONE
import com.myhuanxing.app.data.KEY_RUNTIME_MODE
import com.myhuanxing.app.data.KEY_AUTO_RELAUNCH_TARGETS
import com.myhuanxing.app.data.KEY_AUTO_RELAUNCH_PACKAGES
import com.myhuanxing.app.data.KEY_UPDATE_AVAILABLE_TAG
import com.myhuanxing.app.data.DEFAULT_AUTO_RELAUNCH_TARGETS
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.DEFAULT_ACCURACY
import com.myhuanxing.app.data.DEFAULT_ALTITUDE
import com.myhuanxing.app.data.DEFAULT_ENABLE_BROADCAST_CONTROL
import com.myhuanxing.app.data.DEFAULT_INJECTION_MODE
import com.myhuanxing.app.data.KEY_INJECTION_MODE
import com.myhuanxing.app.data.KEY_PER_APP_PROFILES
import com.myhuanxing.app.data.ScopeProfile
import com.myhuanxing.app.data.ScopeProfiles
import com.myhuanxing.app.data.GpsNoise
import com.myhuanxing.app.data.QualityValues
import com.myhuanxing.app.data.QualityPreset
import com.myhuanxing.app.data.QualityPresets
import com.myhuanxing.app.data.SceneValues
import com.myhuanxing.app.data.DEFAULT_ENABLE_SYSTEM_HOOKS
import com.myhuanxing.app.data.DEFAULT_ENABLE_WIFI_IDENTITY
import com.myhuanxing.app.data.DEFAULT_AMAP_SEARCH_KEY
import com.myhuanxing.app.data.DEFAULT_GEOCODING_SERVER_URL
import com.myhuanxing.app.data.DEFAULT_GPS_NOISE
import com.myhuanxing.app.data.DEFAULT_HIDE_FAKE_LOCATION_TOAST
import com.myhuanxing.app.data.DEFAULT_LANGUAGE_TAG
import com.myhuanxing.app.data.DEFAULT_MAP_ZOOM
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_RANDOMIZE_RADIUS
import com.myhuanxing.app.data.DEFAULT_ROUTING_SERVER_URL
import com.myhuanxing.app.data.DEFAULT_SPEED
import com.myhuanxing.app.data.DEFAULT_SPEED_ACCURACY
import com.myhuanxing.app.data.DEFAULT_THEME_OPTION
import com.myhuanxing.app.data.DEFAULT_USE_ACCURACY
import com.myhuanxing.app.data.DEFAULT_USE_ALTITUDE
import com.myhuanxing.app.data.DEFAULT_USE_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_USE_RANDOMIZE
import com.myhuanxing.app.data.DEFAULT_USE_SPEED
import com.myhuanxing.app.data.DEFAULT_USE_SPEED_ACCURACY
import com.myhuanxing.app.data.DEFAULT_USE_VERTICAL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_VERTICAL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_WIFI_BSSID
import com.myhuanxing.app.data.DEFAULT_WIFI_RSSI
import com.myhuanxing.app.data.DEFAULT_WIFI_SSID
import com.myhuanxing.app.data.JOYSTICK_MAX_SPEED_MPS
import com.myhuanxing.app.data.JOYSTICK_MIN_SPEED_MPS
import com.myhuanxing.app.data.KEY_ACCURACY
import com.myhuanxing.app.data.KEY_ALTITUDE
import com.myhuanxing.app.data.KEY_ENABLE_BROADCAST_CONTROL
import com.myhuanxing.app.data.KEY_ENABLE_SYSTEM_HOOKS
import com.myhuanxing.app.data.KEY_ENABLE_WIFI_IDENTITY
import com.myhuanxing.app.data.KEY_FAVORITES
import com.myhuanxing.app.data.KEY_FAB_POSITION_X
import com.myhuanxing.app.data.KEY_FAB_POSITION_Y
import com.myhuanxing.app.data.KEY_ROUTE_PANEL_POSITION_X
import com.myhuanxing.app.data.KEY_ROUTE_PANEL_POSITION_Y
import com.myhuanxing.app.data.KEY_AMAP_SEARCH_KEY
import com.myhuanxing.app.data.KEY_GEOCODING_SERVER_URL
import com.myhuanxing.app.data.KEY_GNSS_ORBITS
import com.myhuanxing.app.data.KEY_GNSS_ORBITS_VERSION
import com.myhuanxing.app.data.KEY_HIDE_FAKE_LOCATION_TOAST
import com.myhuanxing.app.data.KEY_IS_PLAYING
import com.myhuanxing.app.data.KEY_JOYSTICK_MAX_SPEED
import com.myhuanxing.app.data.KEY_JOYSTICK_MODE
import com.myhuanxing.app.data.KEY_JOYSTICK_OVERLAY_X
import com.myhuanxing.app.data.KEY_JOYSTICK_OVERLAY_Y
import com.myhuanxing.app.data.KEY_JOYSTICK_PRESET_BIKE
import com.myhuanxing.app.data.KEY_JOYSTICK_PRESET_DRIVE
import com.myhuanxing.app.data.KEY_JOYSTICK_PRESET_RUN
import com.myhuanxing.app.data.KEY_JOYSTICK_PRESET_WALK
import com.myhuanxing.app.data.KEY_JOYSTICK_SELECTED_PRESET
import com.myhuanxing.app.data.KEY_JOYSTICK_STATE
import com.myhuanxing.app.data.KEY_LANGUAGE_TAG
import com.myhuanxing.app.data.KEY_LAST_CLICKED_LOCATION
import com.myhuanxing.app.data.KEY_LOCATION_HISTORY
import com.myhuanxing.app.data.LOCATION_HISTORY_LIMIT
import com.myhuanxing.app.data.KEY_MAP_MODE
import com.myhuanxing.app.data.KEY_MAP_RENDERER
import com.myhuanxing.app.data.KEY_MAP_STYLE_URL
import com.myhuanxing.app.data.KEY_MAP_SOURCE
import com.myhuanxing.app.data.DEFAULT_MAP_SOURCE
import com.myhuanxing.app.data.KEY_MAP_ZOOM
import com.myhuanxing.app.data.KEY_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.KEY_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.KEY_RANDOMIZE_RADIUS
import com.myhuanxing.app.data.KEY_ROUTES
import com.myhuanxing.app.data.KEY_ROUTE_DRAFT
import com.myhuanxing.app.data.KEY_ROUTE_OVERLAY_X
import com.myhuanxing.app.data.KEY_ROUTE_OVERLAY_Y
import com.myhuanxing.app.data.KEY_ROUTING_SERVER_URL
import com.myhuanxing.app.data.KEY_SPEED
import com.myhuanxing.app.data.KEY_SPEED_ACCURACY
import com.myhuanxing.app.data.KEY_TARGET_APPS
import com.myhuanxing.app.data.KEY_THEME_OPTION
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
import com.myhuanxing.app.data.REMOTE_PREFS_GROUP
import com.myhuanxing.app.data.SHARED_PREFS_FILE
import com.myhuanxing.app.data.model.FavoriteLocation
import com.myhuanxing.app.data.model.JoystickMode
import com.myhuanxing.app.data.model.JoystickPreset
import com.myhuanxing.app.data.model.JoystickSettings
import com.myhuanxing.app.data.model.JoystickState
import com.myhuanxing.app.data.model.LastClickedLocation
import com.myhuanxing.app.data.model.MapMode
import com.myhuanxing.app.data.model.MapRenderer
import com.myhuanxing.app.data.model.Route
import com.myhuanxing.app.data.model.RouteDraft
import com.myhuanxing.app.data.model.SpoofingBackup
import com.myhuanxing.app.data.model.RouteJson
import com.myhuanxing.app.data.normalizeMapStyleUrl
import com.myhuanxing.app.data.normalizeRoutingServerUrl
import com.myhuanxing.app.data.normalizeServerUrl
import com.myhuanxing.app.data.normalizeWifiSsid
import com.myhuanxing.app.manager.App
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.util.Locale
import java.util.UUID

/**
 * Single-source-of-truth preferences store.
 *
 * Each setting lives in exactly one place:
 *  - Hook-shared settings (read by the Xposed module) live in the LSPosed remote
 *    preferences exposed through [App.service]. They are only available while the
 *    XposedService is bound; when it isn't, reads fall back to defaults and writes
 *    are dropped (the UI is gated behind a bound service anyway).
 *  - Manager-only settings (language, favorites, broadcast control) live in a local
 *    [SharedPreferences] file so they are always available, including at startup and
 *    when the module is disabled.
 *
 * Doubles are encoded as raw long bits because [SharedPreferences] has no putDouble,
 * keeping read/write symmetry with the hook-side PreferencesUtil.
 */
class PreferencesRepository(context: Context) {
    private companion object {
        /** Process-wide: serializes marker writes across the per-caller repository instances. */
        val markerLock = Any()
    }

    private val tag = "PreferencesRepository"

    private val gson = Gson()

    private val localPrefs: SharedPreferences =
        context.getSharedPreferences(SHARED_PREFS_FILE, Context.MODE_PRIVATE)

    /**
     * Local mirror of the hook-shared preferences.
     *
     * Developer and ROOT modes deliberately run without LSPosed, so [remotePrefs] is null there.
     * Without a mirror every manager-side write (isPlaying, marker, joystick frames, quality)
     * would be silently dropped and those two modes would look enabled but do nothing. All
     * remote writes are therefore mirrored locally, and reads fall back to the mirror whenever
     * the Xposed service is not bound. When the service binds, [syncMirrorToRemote] pushes the
     * mirrored values into the real remote preferences so hooks see the same state.
     */
    private val remoteMirror: SharedPreferences =
        context.getSharedPreferences(SHARED_PREFS_FILE + "_remote_mirror", Context.MODE_PRIVATE)

    private fun remotePrefs(): SharedPreferences? =
        App.service?.getRemotePreferences(REMOTE_PREFS_GROUP)

    /** Store used for hook-shared settings: real remote preferences when bound, mirror otherwise. */
    private fun effectiveRemote(): SharedPreferences = remotePrefs() ?: remoteMirror

    // region Flow helpers

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> remoteFlow(key: String, default: T, read: (SharedPreferences) -> T): Flow<T> =
        App.serviceState.flatMapLatest { service ->
            val prefs = service?.getRemotePreferences(REMOTE_PREFS_GROUP)
            if (prefs == null) {
                // No Xposed service (Developer / ROOT mode or module disabled): observe the
                // mirror instead of emitting a frozen default forever.
                prefsChangeFlow(remoteMirror, setOf(key)) { read(remoteMirror) }
            } else {
                prefsChangeFlow(prefs, setOf(key)) { read(prefs) }
            }
        }

    private fun <T> localFlow(key: String, read: (SharedPreferences) -> T): Flow<T> =
        localFlow(setOf(key), read)

    private fun <T> localFlow(keys: Set<String>, read: (SharedPreferences) -> T): Flow<T> =
        prefsChangeFlow(localPrefs, keys) { read(localPrefs) }

    private fun <T> prefsChangeFlow(
        prefs: SharedPreferences,
        keys: Set<String>,
        read: () -> T
    ): Flow<T> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == null || changedKey in keys) trySend(read())
        }
        trySend(read())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // endregion

    // region Write helpers

    private inline fun editRemote(action: SharedPreferences.Editor.() -> Unit) {
        // Always write the mirror first: developer / ROOT modes have no remote preferences at
        // all, and hook modes must keep the mirror current so a later rebind can restore state.
        remoteMirror.edit(action = action)
        val prefs = remotePrefs()
        if (prefs == null) {
            Log.d(tag, "Remote preferences unavailable; value kept in local mirror")
            return
        }
        prefs.edit(action = action)
    }

    /**
     * Copies every mirrored hook setting into the real remote preferences once the LSPosed
     * service becomes available. The module is read-only on its side, so the manager mirror is
     * authoritative and no remote value can be lost by this sync.
     */
    fun syncMirrorToRemote() {
        val remote = remotePrefs() ?: return
        val snapshot = remoteMirror.all
        if (snapshot.isEmpty()) return
        remote.edit {
            for ((key, value) in snapshot) {
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> @Suppress("UNCHECKED_CAST") putStringSet(key, value as Set<String>)
                }
            }
        }
        Log.i(tag, "Synced ${snapshot.size} mirrored settings to remote preferences")
    }

    private inline fun editLocal(action: SharedPreferences.Editor.() -> Unit) {
        localPrefs.edit(action = action)
    }

    private fun readRemoteDouble(key: String, default: Double): Double {
        val prefs = effectiveRemote()
        val bits = prefs.getLong(key, java.lang.Double.doubleToRawLongBits(default))
        return java.lang.Double.longBitsToDouble(bits)
    }

    // endregion

    // region Is Playing (remote)
    fun getIsPlayingFlow(): Flow<Boolean> = remoteFlow(KEY_IS_PLAYING, false) { it.getBoolean(KEY_IS_PLAYING, false) }
    suspend fun saveIsPlaying(isPlaying: Boolean) = editRemote { putBoolean(KEY_IS_PLAYING, isPlaying) }
    fun getIsPlaying(): Boolean = effectiveRemote().getBoolean(KEY_IS_PLAYING, false) ?: false
    // endregion

    // region GNSS orbits (remote, not part of settings backup)
    fun getGnssOrbits(): String? = effectiveRemote().getString(KEY_GNSS_ORBITS, null)
    fun getGnssOrbitsVersion(): Long = effectiveRemote().getLong(KEY_GNSS_ORBITS_VERSION, 0L) ?: 0L
    fun saveGnssOrbits(encoded: String, version: Long) = editRemote {
        putString(KEY_GNSS_ORBITS, encoded)
        putLong(KEY_GNSS_ORBITS_VERSION, version)
    }
    // endregion

    // region Last Clicked Location (remote)
    fun getLastClickedLocationFlow(): Flow<LastClickedLocation?> =
        remoteFlow<LastClickedLocation?>(KEY_LAST_CLICKED_LOCATION, null) {
            parseLastClickedLocation(it.getString(KEY_LAST_CLICKED_LOCATION, null))
        }

    suspend fun saveLastClickedLocation(latitude: Double, longitude: Double) {
        val json = gson.toJson(LastClickedLocation(latitude, longitude))
        // Record the datum of the tiles the point was picked on so the hook can convert from the
        // real source system instead of assuming WGS-84 (AMap tiles are GCJ-02).
        val datumTag = CoordinateAuto.datumOfMapSource(getMapSource()).tag
        synchronized(markerLock) {
            editRemote {
                putString(KEY_LAST_CLICKED_LOCATION, json)
                putString(KEY_MAP_DATUM, datumTag)
            }
        }
    }

    fun getLastClickedLocation(): LastClickedLocation? =
        parseLastClickedLocation(effectiveRemote().getString(KEY_LAST_CLICKED_LOCATION, null))

    suspend fun clearLastClickedLocation() {
        synchronized(markerLock) { editRemote { remove(KEY_LAST_CLICKED_LOCATION) } }
        saveIsPlaying(false)
        Log.d(tag, "Cleared 'LastClickedLocation' and set 'IsPlaying' to false")
    }

    private fun parseLastClickedLocation(json: String?): LastClickedLocation? {
        if (json == null) return null
        return try {
            gson.fromJson(json, LastClickedLocation::class.java)
        } catch (e: JsonSyntaxException) {
            Log.e(tag, "Error parsing LastClickedLocation: ${e.message}")
            null
        }
    }
    // endregion

    // region Location history (local) — recent map picks, newest first.
    private val locationHistoryType = object : TypeToken<List<LastClickedLocation>>() {}.type

    fun getLocationHistory(): List<LastClickedLocation> {
        val json = localPrefs.getString(KEY_LOCATION_HISTORY, null) ?: return emptyList()
        return try {
            val parsed: List<LastClickedLocation>? = gson.fromJson(json, locationHistoryType)
            parsed?.filter {
                it.latitude.isFinite() && it.longitude.isFinite() &&
                    it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
            } ?: emptyList()
        } catch (e: JsonSyntaxException) {
            Log.e(tag, "Error parsing location history: ${e.message}")
            emptyList()
        }
    }

    /** Records a pick, de-duplicating nearby points and capping the list. */
    fun addLocationHistory(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        val history = getLocationHistory().toMutableList()
        // Within ~10 m of the most recent pick: treat as the same spot (avoids drag spam).
        val nearest = history.firstOrNull()
        if (nearest != null &&
            kotlin.math.abs(nearest.latitude - latitude) < 1e-4 &&
            kotlin.math.abs(nearest.longitude - longitude) < 1e-4
        ) return
        // Remove any older duplicate within ~10 m so the list stays distinct.
        history.removeAll {
            kotlin.math.abs(it.latitude - latitude) < 1e-4 && kotlin.math.abs(it.longitude - longitude) < 1e-4
        }
        history.add(0, LastClickedLocation(latitude, longitude))
        val capped = history.take(LOCATION_HISTORY_LIMIT)
        editLocal { putString(KEY_LOCATION_HISTORY, gson.toJson(capped)) }
    }

    fun clearLocationHistory() = editLocal { remove(KEY_LOCATION_HISTORY) }
    // endregion

    // region Joystick State (remote)
    /** Publishes the joystick motion override without touching the marker. */
    fun saveJoystickState(state: JoystickState) =
        editRemote { putString(KEY_JOYSTICK_STATE, gson.toJson(state)) }

    /**
     * Writes the joystick state and, if the marker still exists, its new position in a single
     * remote-prefs edit; serialized with [clearLastClickedLocation] so a cleared marker is never revived.
     */
    fun saveJoystickFrame(latitude: Double, longitude: Double, state: JoystickState) =
        synchronized(markerLock) {
            val markerExists = getLastClickedLocation() != null
            editRemote {
                if (markerExists) {
                    putString(KEY_LAST_CLICKED_LOCATION, gson.toJson(LastClickedLocation(latitude, longitude)))
                }
                putString(KEY_JOYSTICK_STATE, gson.toJson(state))
            }
        }
    // endregion

    // region Use Accuracy / Accuracy (remote)
    fun getUseAccuracyFlow(): Flow<Boolean> = remoteFlow(KEY_USE_ACCURACY, DEFAULT_USE_ACCURACY) { it.getBoolean(KEY_USE_ACCURACY, DEFAULT_USE_ACCURACY) }
    suspend fun saveUseAccuracy(useAccuracy: Boolean) = editRemote { putBoolean(KEY_USE_ACCURACY, useAccuracy) }
    fun getUseAccuracy(): Boolean = effectiveRemote().getBoolean(KEY_USE_ACCURACY, DEFAULT_USE_ACCURACY) ?: DEFAULT_USE_ACCURACY

    fun getAccuracyFlow(): Flow<Double> = remoteFlow(KEY_ACCURACY, DEFAULT_ACCURACY) { readRemoteDouble(KEY_ACCURACY, DEFAULT_ACCURACY) }
    suspend fun saveAccuracy(accuracy: Double) = editRemote { putLong(KEY_ACCURACY, java.lang.Double.doubleToRawLongBits(accuracy)) }

    /**
     * Enables accuracy and sets its value in one remote transaction, so a hook reading the
     * preferences never sees "enabled" paired with the previous value.
     */
    suspend fun saveAccuracyEnabled(accuracy: Double) = editRemote {
        putBoolean(KEY_USE_ACCURACY, true)
        putLong(KEY_ACCURACY, java.lang.Double.doubleToRawLongBits(accuracy))
    }
    fun getAccuracy(): Double = readRemoteDouble(KEY_ACCURACY, DEFAULT_ACCURACY)
    // endregion

    // region Use Altitude / Altitude (remote)
    fun getUseAltitudeFlow(): Flow<Boolean> = remoteFlow(KEY_USE_ALTITUDE, DEFAULT_USE_ALTITUDE) { it.getBoolean(KEY_USE_ALTITUDE, DEFAULT_USE_ALTITUDE) }
    suspend fun saveUseAltitude(useAltitude: Boolean) = editRemote { putBoolean(KEY_USE_ALTITUDE, useAltitude) }
    fun getUseAltitude(): Boolean = effectiveRemote().getBoolean(KEY_USE_ALTITUDE, DEFAULT_USE_ALTITUDE) ?: DEFAULT_USE_ALTITUDE

    fun getAltitudeFlow(): Flow<Double> = remoteFlow(KEY_ALTITUDE, DEFAULT_ALTITUDE) { readRemoteDouble(KEY_ALTITUDE, DEFAULT_ALTITUDE) }
    suspend fun saveAltitude(altitude: Double) = editRemote { putLong(KEY_ALTITUDE, java.lang.Double.doubleToRawLongBits(altitude)) }
    fun getAltitude(): Double = readRemoteDouble(KEY_ALTITUDE, DEFAULT_ALTITUDE)
    // endregion

    // region Use Randomize / Randomize Radius (remote)
    fun getUseRandomizeFlow(): Flow<Boolean> = remoteFlow(KEY_USE_RANDOMIZE, DEFAULT_USE_RANDOMIZE) { it.getBoolean(KEY_USE_RANDOMIZE, DEFAULT_USE_RANDOMIZE) }
    suspend fun saveUseRandomize(randomize: Boolean) = editRemote { putBoolean(KEY_USE_RANDOMIZE, randomize) }
    fun getUseRandomize(): Boolean = effectiveRemote().getBoolean(KEY_USE_RANDOMIZE, DEFAULT_USE_RANDOMIZE) ?: DEFAULT_USE_RANDOMIZE

    fun getRandomizeRadiusFlow(): Flow<Double> = remoteFlow(KEY_RANDOMIZE_RADIUS, DEFAULT_RANDOMIZE_RADIUS) { readRemoteDouble(KEY_RANDOMIZE_RADIUS, DEFAULT_RANDOMIZE_RADIUS) }
    suspend fun saveRandomizeRadius(radius: Double) = editRemote { putLong(KEY_RANDOMIZE_RADIUS, java.lang.Double.doubleToRawLongBits(radius)) }
    fun getRandomizeRadius(): Double = readRemoteDouble(KEY_RANDOMIZE_RADIUS, DEFAULT_RANDOMIZE_RADIUS)

    fun getGpsNoiseFlow(): Flow<GpsNoise> = remoteFlow(KEY_GPS_NOISE, GpsNoise.OFF) {
        GpsNoise.fromTag(it.getString(KEY_GPS_NOISE, DEFAULT_GPS_NOISE))
    }
    suspend fun saveGpsNoise(noise: GpsNoise) = editRemote { putString(KEY_GPS_NOISE, noise.tag) }
    fun getGpsNoise(): GpsNoise =
        GpsNoise.fromTag(effectiveRemote().getString(KEY_GPS_NOISE, DEFAULT_GPS_NOISE))
    // endregion

    // region Vertical Accuracy (remote)
    fun getUseVerticalAccuracyFlow(): Flow<Boolean> = remoteFlow(KEY_USE_VERTICAL_ACCURACY, DEFAULT_USE_VERTICAL_ACCURACY) { it.getBoolean(KEY_USE_VERTICAL_ACCURACY, DEFAULT_USE_VERTICAL_ACCURACY) }
    suspend fun saveUseVerticalAccuracy(useVerticalAccuracy: Boolean) = editRemote { putBoolean(KEY_USE_VERTICAL_ACCURACY, useVerticalAccuracy) }
    fun getUseVerticalAccuracy(): Boolean = effectiveRemote().getBoolean(KEY_USE_VERTICAL_ACCURACY, DEFAULT_USE_VERTICAL_ACCURACY) ?: DEFAULT_USE_VERTICAL_ACCURACY

    fun getVerticalAccuracyFlow(): Flow<Float> = remoteFlow(KEY_VERTICAL_ACCURACY, DEFAULT_VERTICAL_ACCURACY) { it.getFloat(KEY_VERTICAL_ACCURACY, DEFAULT_VERTICAL_ACCURACY) }
    suspend fun saveVerticalAccuracy(verticalAccuracy: Float) = editRemote { putFloat(KEY_VERTICAL_ACCURACY, verticalAccuracy) }
    fun getVerticalAccuracy(): Float = effectiveRemote().getFloat(KEY_VERTICAL_ACCURACY, DEFAULT_VERTICAL_ACCURACY) ?: DEFAULT_VERTICAL_ACCURACY
    // endregion

    // region Mean Sea Level (remote)
    fun getUseMeanSeaLevelFlow(): Flow<Boolean> = remoteFlow(KEY_USE_MEAN_SEA_LEVEL, DEFAULT_USE_MEAN_SEA_LEVEL) { it.getBoolean(KEY_USE_MEAN_SEA_LEVEL, DEFAULT_USE_MEAN_SEA_LEVEL) }
    suspend fun saveUseMeanSeaLevel(useMeanSeaLevel: Boolean) = editRemote { putBoolean(KEY_USE_MEAN_SEA_LEVEL, useMeanSeaLevel) }
    fun getUseMeanSeaLevel(): Boolean = effectiveRemote().getBoolean(KEY_USE_MEAN_SEA_LEVEL, DEFAULT_USE_MEAN_SEA_LEVEL) ?: DEFAULT_USE_MEAN_SEA_LEVEL

    fun getMeanSeaLevelFlow(): Flow<Double> = remoteFlow(KEY_MEAN_SEA_LEVEL, DEFAULT_MEAN_SEA_LEVEL) { readRemoteDouble(KEY_MEAN_SEA_LEVEL, DEFAULT_MEAN_SEA_LEVEL) }
    suspend fun saveMeanSeaLevel(meanSeaLevel: Double) = editRemote { putLong(KEY_MEAN_SEA_LEVEL, java.lang.Double.doubleToRawLongBits(meanSeaLevel)) }
    fun getMeanSeaLevel(): Double = readRemoteDouble(KEY_MEAN_SEA_LEVEL, DEFAULT_MEAN_SEA_LEVEL)

    fun getUseMeanSeaLevelAccuracyFlow(): Flow<Boolean> = remoteFlow(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY) { it.getBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY) }
    suspend fun saveUseMeanSeaLevelAccuracy(useMeanSeaLevelAccuracy: Boolean) = editRemote { putBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, useMeanSeaLevelAccuracy) }
    fun getUseMeanSeaLevelAccuracy(): Boolean = effectiveRemote().getBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY) ?: DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY

    fun getMeanSeaLevelAccuracyFlow(): Flow<Float> = remoteFlow(KEY_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_MEAN_SEA_LEVEL_ACCURACY) { it.getFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_MEAN_SEA_LEVEL_ACCURACY) }
    suspend fun saveMeanSeaLevelAccuracy(meanSeaLevelAccuracy: Float) = editRemote { putFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, meanSeaLevelAccuracy) }
    fun getMeanSeaLevelAccuracy(): Float = effectiveRemote().getFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_MEAN_SEA_LEVEL_ACCURACY) ?: DEFAULT_MEAN_SEA_LEVEL_ACCURACY
    // endregion

    // region Speed (remote)
    fun getUseSpeedFlow(): Flow<Boolean> = remoteFlow(KEY_USE_SPEED, DEFAULT_USE_SPEED) { it.getBoolean(KEY_USE_SPEED, DEFAULT_USE_SPEED) }
    suspend fun saveUseSpeed(useSpeed: Boolean) = editRemote { putBoolean(KEY_USE_SPEED, useSpeed) }
    fun getUseSpeed(): Boolean = effectiveRemote().getBoolean(KEY_USE_SPEED, DEFAULT_USE_SPEED) ?: DEFAULT_USE_SPEED

    fun getSpeedFlow(): Flow<Float> = remoteFlow(KEY_SPEED, DEFAULT_SPEED) { it.getFloat(KEY_SPEED, DEFAULT_SPEED) }
    suspend fun saveSpeed(speed: Float) = editRemote { putFloat(KEY_SPEED, speed) }
    fun getSpeed(): Float = effectiveRemote().getFloat(KEY_SPEED, DEFAULT_SPEED) ?: DEFAULT_SPEED

    fun getUseSpeedAccuracyFlow(): Flow<Boolean> = remoteFlow(KEY_USE_SPEED_ACCURACY, DEFAULT_USE_SPEED_ACCURACY) { it.getBoolean(KEY_USE_SPEED_ACCURACY, DEFAULT_USE_SPEED_ACCURACY) }
    suspend fun saveUseSpeedAccuracy(useSpeedAccuracy: Boolean) = editRemote { putBoolean(KEY_USE_SPEED_ACCURACY, useSpeedAccuracy) }
    fun getUseSpeedAccuracy(): Boolean = effectiveRemote().getBoolean(KEY_USE_SPEED_ACCURACY, DEFAULT_USE_SPEED_ACCURACY) ?: DEFAULT_USE_SPEED_ACCURACY

    fun getSpeedAccuracyFlow(): Flow<Float> = remoteFlow(KEY_SPEED_ACCURACY, DEFAULT_SPEED_ACCURACY) { it.getFloat(KEY_SPEED_ACCURACY, DEFAULT_SPEED_ACCURACY) }
    suspend fun saveSpeedAccuracy(speedAccuracy: Float) = editRemote { putFloat(KEY_SPEED_ACCURACY, speedAccuracy) }
    fun getSpeedAccuracy(): Float = effectiveRemote().getFloat(KEY_SPEED_ACCURACY, DEFAULT_SPEED_ACCURACY) ?: DEFAULT_SPEED_ACCURACY
    // endregion

    // region Location quality preset (batch)
    /**
     * Applies every spoofing-related value from a backup in one remote-preferences transaction,
     * so the hook side never observes a half-restored configuration (for example a "use accuracy"
     * flag paired with the previous accuracy value).
     */
    fun applySpoofingBackup(s: SpoofingBackup) {
        val bssid = s.wifiBssid.trim().let {
            if (MAC_ADDRESS_REGEX.matches(it)) it.uppercase(Locale.US) else DEFAULT_WIFI_BSSID
        }
        val targetAppsJson = gson.toJson(
            s.targetApps.filter { it.isNotBlank() }.distinct().sorted()
        )
        editRemote {
            putBoolean(KEY_USE_RANDOMIZE, s.useRandomize)
            putLong(KEY_RANDOMIZE_RADIUS, java.lang.Double.doubleToRawLongBits(s.randomizeRadius))
            s.gpsNoise?.let { putString(KEY_GPS_NOISE, GpsNoise.fromTag(it).tag) }
            putBoolean(KEY_USE_ACCURACY, s.useAccuracy)
            putLong(KEY_ACCURACY, java.lang.Double.doubleToRawLongBits(s.accuracy))
            putBoolean(KEY_USE_ALTITUDE, s.useAltitude)
            putLong(KEY_ALTITUDE, java.lang.Double.doubleToRawLongBits(s.altitude))
            putBoolean(KEY_USE_VERTICAL_ACCURACY, s.useVerticalAccuracy)
            putFloat(KEY_VERTICAL_ACCURACY, s.verticalAccuracy)
            putBoolean(KEY_USE_MEAN_SEA_LEVEL, s.useMeanSeaLevel)
            putLong(KEY_MEAN_SEA_LEVEL, java.lang.Double.doubleToRawLongBits(s.meanSeaLevel))
            putBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, s.useMeanSeaLevelAccuracy)
            putFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, s.meanSeaLevelAccuracy)
            putBoolean(KEY_USE_SPEED, s.useSpeed)
            putFloat(KEY_SPEED, s.speed)
            putBoolean(KEY_USE_SPEED_ACCURACY, s.useSpeedAccuracy)
            putFloat(KEY_SPEED_ACCURACY, s.speedAccuracy)
            putBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, s.hideFakeLocationToast)
            putString(KEY_TARGET_APPS, targetAppsJson)
            putBoolean(KEY_ENABLE_WIFI_IDENTITY, s.wifiIdentityEnabled)
            putString(KEY_WIFI_SSID, normalizeWifiSsid(s.wifiSsid))
            putString(KEY_WIFI_BSSID, bssid)
            putInt(KEY_WIFI_RSSI, s.wifiRssi.coerceIn(MIN_WIFI_RSSI, MAX_WIFI_RSSI))
        }
    }

    /**
     * Applies every quality field in a single remote-preferences transaction so the hook side
     * never observes a half-applied preset. Doubles are stored as raw bits to match the existing
     * [saveAccuracy] / [saveAltitude] / [saveRandomizeRadius] representation.
     */
    fun applyQualityValues(v: QualityValues) = editRemote {
        putBoolean(KEY_USE_ACCURACY, v.useAccuracy)
        putLong(KEY_ACCURACY, java.lang.Double.doubleToRawLongBits(v.accuracy.toDouble()))
        putBoolean(KEY_USE_VERTICAL_ACCURACY, v.useVerticalAccuracy)
        putFloat(KEY_VERTICAL_ACCURACY, v.verticalAccuracy)
        putBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, v.useMeanSeaLevelAccuracy)
        putFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, v.meanSeaLevelAccuracy)
        putBoolean(KEY_USE_SPEED_ACCURACY, v.useSpeedAccuracy)
        putFloat(KEY_SPEED_ACCURACY, v.speedAccuracy)
        putBoolean(KEY_USE_RANDOMIZE, v.useRandomize)
        putLong(KEY_RANDOMIZE_RADIUS, java.lang.Double.doubleToRawLongBits(v.randomizeRadius.toDouble()))
    }

    /**
     * Applies a one-tap scene preset. Values that belong to the remote (hook-side) preference
     * group are written in a single transaction, and manager-only values in a single local
     * transaction, so no consumer ever observes a half-applied scene.
     */
    fun applyScene(scene: SceneValues) {
        editRemote {
            putString(KEY_COORDINATE_SYSTEM, scene.coordinateTag)
            // Runtime mode must reach the module too: it decides whether hooks or the
            // in-process test provider are active, so stale remote mode would double-inject.
            putString(KEY_RUNTIME_MODE, scene.runtimeMode)
            putBoolean(KEY_ENABLE_SYSTEM_HOOKS, scene.runtimeMode == MODE_SYSTEM_HOOK)
            putString(KEY_GPS_NOISE, scene.gpsNoise.tag)
            putBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, scene.hideFakeToast)
            val q = QualityPresets.valuesFor(scene.quality)
            putBoolean(KEY_USE_ACCURACY, q.useAccuracy)
            putLong(KEY_ACCURACY, java.lang.Double.doubleToRawLongBits(q.accuracy.toDouble()))
            putBoolean(KEY_USE_VERTICAL_ACCURACY, q.useVerticalAccuracy)
            putFloat(KEY_VERTICAL_ACCURACY, q.verticalAccuracy)
            putBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, q.useMeanSeaLevelAccuracy)
            putFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, q.meanSeaLevelAccuracy)
            putBoolean(KEY_USE_SPEED_ACCURACY, q.useSpeedAccuracy)
            putFloat(KEY_SPEED_ACCURACY, q.speedAccuracy)
            putBoolean(KEY_USE_RANDOMIZE, q.useRandomize)
            putLong(KEY_RANDOMIZE_RADIUS, java.lang.Double.doubleToRawLongBits(q.randomizeRadius.toDouble()))
        }
        editLocal {
            putString(KEY_RUNTIME_MODE, scene.runtimeMode)
            putString(KEY_JOYSTICK_MODE, scene.joystickMode.name)
            putString(KEY_JOYSTICK_SELECTED_PRESET, scene.joystickPreset.name)
        }
    }

    /** Current scene-related values as a plain snapshot, used to detect the active scene. */
    fun currentSceneValues(): SceneValues = SceneValues(
        runtimeMode = getRuntimeMode(),
        coordinateTag = getCoordinateSystem(),
        quality = QualityPresets.detect(currentQualityValues()),
        joystickMode = getJoystickSettings().mode,
        joystickPreset = getJoystickSettings().selectedPreset,
        hideFakeToast = getHideFakeLocationToast(),
        gpsNoise = getGpsNoise(),
    )

    /** Current quality fields as a plain snapshot, used to detect which preset is active. */
    fun currentQualityValues(): QualityValues = QualityValues(
        useAccuracy = getUseAccuracy(),
        accuracy = getAccuracy().toFloat(),
        useVerticalAccuracy = getUseVerticalAccuracy(),
        verticalAccuracy = getVerticalAccuracy(),
        useMeanSeaLevelAccuracy = getUseMeanSeaLevelAccuracy(),
        meanSeaLevelAccuracy = getMeanSeaLevelAccuracy(),
        useSpeedAccuracy = getUseSpeedAccuracy(),
        speedAccuracy = getSpeedAccuracy(),
        useRandomize = getUseRandomize(),
        randomizeRadius = getRandomizeRadius().toFloat(),
    )
    // endregion

    // region Enable System-Level Hooks (remote)
    fun getEnableSystemHooksFlow(): Flow<Boolean> = remoteFlow(KEY_ENABLE_SYSTEM_HOOKS, DEFAULT_ENABLE_SYSTEM_HOOKS) { it.getBoolean(KEY_ENABLE_SYSTEM_HOOKS, DEFAULT_ENABLE_SYSTEM_HOOKS) }
    suspend fun saveEnableSystemHooks(enabled: Boolean) = editRemote { putBoolean(KEY_ENABLE_SYSTEM_HOOKS, enabled) }
    fun getEnableSystemHooks(): Boolean = effectiveRemote().getBoolean(KEY_ENABLE_SYSTEM_HOOKS, DEFAULT_ENABLE_SYSTEM_HOOKS) ?: DEFAULT_ENABLE_SYSTEM_HOOKS
    // endregion

    // region Enable Wi-Fi Identity Hooks (remote)
    fun getEnableWifiIdentityFlow(): Flow<Boolean> =
        remoteFlow(KEY_ENABLE_WIFI_IDENTITY, DEFAULT_ENABLE_WIFI_IDENTITY) {
            it.getBoolean(KEY_ENABLE_WIFI_IDENTITY, DEFAULT_ENABLE_WIFI_IDENTITY)
        }

    suspend fun saveEnableWifiIdentity(enabled: Boolean) =
        editRemote { putBoolean(KEY_ENABLE_WIFI_IDENTITY, enabled) }

    fun getEnableWifiIdentity(): Boolean =
        effectiveRemote().getBoolean(KEY_ENABLE_WIFI_IDENTITY, DEFAULT_ENABLE_WIFI_IDENTITY)
            ?: DEFAULT_ENABLE_WIFI_IDENTITY
    // endregion

    // region Hide Fake Location Toast (remote)
    fun getHideFakeLocationToastFlow(): Flow<Boolean> = remoteFlow(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST) { it.getBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST) }
    suspend fun saveHideFakeLocationToast(hideFakeLocationToast: Boolean) = editRemote { putBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, hideFakeLocationToast) }
    fun getHideFakeLocationToast(): Boolean = effectiveRemote().getBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST) ?: DEFAULT_HIDE_FAKE_LOCATION_TOAST

    /**
     * v2.4.0 made the activation toast opt-in. Existing installs carried an explicit `false`
     * from the old default, so migrate that value once to `true`; a fresh install has no key
     * and already uses the quiet default.
     */
    fun migrateLegacyToastPreference() {
        if (localPrefs.getInt(KEY_PREF_MIGRATION_VERSION, 0) >= 1) return
        val remote = remotePrefs()
        if (remote != null && remote.contains(KEY_HIDE_FAKE_LOCATION_TOAST) &&
            !remote.getBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST)
        ) {
            editRemote { putBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, true) }
        }
        editLocal { putInt(KEY_PREF_MIGRATION_VERSION, 1) }
    }

    /**
     * Whether the one-time startup permission gate has been completed. Purely local: it must be
     * readable on the very first composition, before any Xposed service can bind.
     */
    fun isPermissionsGateDone(): Boolean =
        localPrefs.getBoolean(KEY_PERMISSIONS_GATE_DONE, false)

    /** Called when the user taps "Enter app" on the permission gate. */
    fun markPermissionsGateDone() = editLocal { putBoolean(KEY_PERMISSIONS_GATE_DONE, true) }
    // endregion

    // region Wi-Fi identity (remote)
    fun getWifiSsidFlow(): Flow<String> =
        remoteFlow(KEY_WIFI_SSID, DEFAULT_WIFI_SSID) {
            normalizeWifiSsid(it.getString(KEY_WIFI_SSID, DEFAULT_WIFI_SSID))
        }

    suspend fun saveWifiSsid(ssid: String) =
        editRemote { putString(KEY_WIFI_SSID, normalizeWifiSsid(ssid)) }

    fun getWifiBssidFlow(): Flow<String> =
        remoteFlow(KEY_WIFI_BSSID, DEFAULT_WIFI_BSSID) {
            normalizeWifiBssid(it.getString(KEY_WIFI_BSSID, DEFAULT_WIFI_BSSID).orEmpty())
        }

    suspend fun saveWifiBssid(bssid: String) =
        editRemote { putString(KEY_WIFI_BSSID, normalizeWifiBssid(bssid)) }

    fun getWifiRssiFlow(): Flow<Int> =
        remoteFlow(KEY_WIFI_RSSI, DEFAULT_WIFI_RSSI) {
            it.getInt(KEY_WIFI_RSSI, DEFAULT_WIFI_RSSI).coerceIn(MIN_WIFI_RSSI, MAX_WIFI_RSSI)
        }

    suspend fun saveWifiRssi(rssi: Int) =
        editRemote { putInt(KEY_WIFI_RSSI, rssi.coerceIn(MIN_WIFI_RSSI, MAX_WIFI_RSSI)) }

    private fun normalizeWifiBssid(bssid: String): String {
        val trimmed = bssid.trim()
        return if (MAC_ADDRESS_REGEX.matches(trimmed)) {
            trimmed.uppercase(Locale.US)
        } else {
            DEFAULT_WIFI_BSSID
        }
    }
    // endregion

    // region Target Apps (remote)
    fun getTargetAppsFlow(): Flow<Set<String>> =
        remoteFlow(KEY_TARGET_APPS, emptySet()) { parseTargetApps(it.getString(KEY_TARGET_APPS, null)) }

    suspend fun saveTargetApps(packageNames: Set<String>) {
        val normalized = packageNames
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        val json = gson.toJson(normalized)
        editRemote { putString(KEY_TARGET_APPS, json) }
    }

    fun getTargetApps(): Set<String> = parseTargetApps(effectiveRemote().getString(KEY_TARGET_APPS, null))

    private fun parseTargetApps(json: String?): Set<String> {
        if (json.isNullOrBlank()) return emptySet()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(json, type).toSet()
        } catch (e: JsonSyntaxException) {
            Log.e(tag, "Error parsing target apps: ${e.message}")
            emptySet()
        }
    }
    // endregion

    // region Favorites (local)
    fun getFavoritesFlow(): Flow<List<FavoriteLocation>> =
        localFlow(KEY_FAVORITES) { parseFavorites(it.getString(KEY_FAVORITES, null)) }

    suspend fun addFavorite(favorite: FavoriteLocation) {
        val updated = getFavorites().toMutableList().apply { add(favorite) }
        saveFavorites(updated)
        Log.d(tag, "Added Favorite: $favorite")
    }

    suspend fun removeFavorite(favorite: FavoriteLocation) {
        val updated = getFavorites().toMutableList().apply { remove(favorite) }
        saveFavorites(updated)
        Log.d(tag, "Removed Favorite: $favorite")
    }

    suspend fun updateFavorite(old: FavoriteLocation, new: FavoriteLocation) {
        val updated = getFavorites().toMutableList().apply {
            val index = indexOf(old)
            if (index != -1) set(index, new)
        }
        saveFavorites(updated)
        Log.d(tag, "Updated Favorite: $old -> $new")
    }

    /** Replaces the entire favorites list (used by settings import). */
    suspend fun replaceFavorites(favorites: List<FavoriteLocation>) {
        saveFavorites(favorites)
        Log.d(tag, "Replaced favorites with ${favorites.size} entries")
    }

    fun getFavorites(): List<FavoriteLocation> = parseFavorites(localPrefs.getString(KEY_FAVORITES, null))

    private fun saveFavorites(favorites: List<FavoriteLocation>) {
        val json = gson.toJson(favorites)
        editLocal { putString(KEY_FAVORITES, json) }
    }

    private fun parseFavorites(json: String?): List<FavoriteLocation> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<FavoriteLocation>>() {}.type
            gson.fromJson(json, type)
        } catch (e: JsonSyntaxException) {
            Log.e(tag, "Error parsing Favorites: ${e.message}")
            emptyList()
        }
    }
    // endregion

    // region Joystick (local)
    private val joystickSettingsKeys = setOf(
        KEY_JOYSTICK_MODE,
        KEY_JOYSTICK_MAX_SPEED,
        KEY_JOYSTICK_PRESET_WALK,
        KEY_JOYSTICK_PRESET_RUN,
        KEY_JOYSTICK_PRESET_BIKE,
        KEY_JOYSTICK_PRESET_DRIVE,
        KEY_JOYSTICK_SELECTED_PRESET,
    )

    fun getJoystickSettingsFlow(): Flow<JoystickSettings> =
        localFlow(joystickSettingsKeys, ::readJoystickSettings)

    fun getJoystickSettings(): JoystickSettings = readJoystickSettings(localPrefs)

    fun saveJoystickMode(mode: JoystickMode) =
        editLocal { putString(KEY_JOYSTICK_MODE, mode.name) }

    fun saveJoystickSelectedPreset(preset: JoystickPreset) =
        editLocal { putString(KEY_JOYSTICK_SELECTED_PRESET, preset.name) }

    fun saveJoystickMaxSpeed(speedMps: Float) =
        editLocal { putFloat(KEY_JOYSTICK_MAX_SPEED, speedMps) }

    fun saveJoystickPresetSpeed(preset: JoystickPreset, speedMps: Float) =
        editLocal { putFloat(presetSpeedKey(preset), speedMps) }

    /** Replaces every joystick setting at once (used by settings import). */
    fun saveJoystickSettings(settings: JoystickSettings) = editLocal {
        putString(KEY_JOYSTICK_MODE, settings.mode.name)
        putFloat(KEY_JOYSTICK_MAX_SPEED, settings.maxSpeedMps)
        JoystickPreset.entries.forEach { putFloat(presetSpeedKey(it), settings.presetSpeedMps(it)) }
        putString(KEY_JOYSTICK_SELECTED_PRESET, settings.selectedPreset.name)
    }

    fun getJoystickOverlayPosition(): Pair<Int, Int>? =
        if (localPrefs.contains(KEY_JOYSTICK_OVERLAY_X) && localPrefs.contains(KEY_JOYSTICK_OVERLAY_Y)) {
            localPrefs.getInt(KEY_JOYSTICK_OVERLAY_X, 0) to localPrefs.getInt(KEY_JOYSTICK_OVERLAY_Y, 0)
        } else {
            null
        }

    fun saveJoystickOverlayPosition(x: Int, y: Int) = editLocal {
        putInt(KEY_JOYSTICK_OVERLAY_X, x)
        putInt(KEY_JOYSTICK_OVERLAY_Y, y)
    }

    private fun readJoystickSettings(prefs: SharedPreferences): JoystickSettings {
        val defaults = JoystickSettings()
        val modeName = prefs.getString(KEY_JOYSTICK_MODE, null)
        val presetName = prefs.getString(KEY_JOYSTICK_SELECTED_PRESET, null)
        return JoystickSettings(
            mode = JoystickMode.entries.firstOrNull { it.name == modeName } ?: defaults.mode,
            maxSpeedMps = readJoystickSpeed(prefs, KEY_JOYSTICK_MAX_SPEED, defaults.maxSpeedMps),
            walkSpeedMps = readJoystickSpeed(prefs, KEY_JOYSTICK_PRESET_WALK, defaults.walkSpeedMps),
            runSpeedMps = readJoystickSpeed(prefs, KEY_JOYSTICK_PRESET_RUN, defaults.runSpeedMps),
            bikeSpeedMps = readJoystickSpeed(prefs, KEY_JOYSTICK_PRESET_BIKE, defaults.bikeSpeedMps),
            driveSpeedMps = readJoystickSpeed(prefs, KEY_JOYSTICK_PRESET_DRIVE, defaults.driveSpeedMps),
            selectedPreset = JoystickPreset.entries.firstOrNull { it.name == presetName } ?: defaults.selectedPreset,
        )
    }

    /** A stored speed outside the supported range (e.g. hand-edited prefs) falls back to [default]. */
    private fun readJoystickSpeed(prefs: SharedPreferences, key: String, default: Float): Float =
        prefs.getFloat(key, default).takeIf { it in JOYSTICK_MIN_SPEED_MPS..JOYSTICK_MAX_SPEED_MPS } ?: default

    private fun presetSpeedKey(preset: JoystickPreset): String = when (preset) {
        JoystickPreset.WALK -> KEY_JOYSTICK_PRESET_WALK
        JoystickPreset.RUN -> KEY_JOYSTICK_PRESET_RUN
        JoystickPreset.BIKE -> KEY_JOYSTICK_PRESET_BIKE
        JoystickPreset.DRIVE -> KEY_JOYSTICK_PRESET_DRIVE
    }
    // endregion
    // region Routes (local)
    fun getRoutesFlow(): Flow<List<Route>> =
        localFlow(KEY_ROUTES) { RouteJson.parseRoutes(it.getString(KEY_ROUTES, null)) }

    fun getRoutes(): List<Route> = RouteJson.parseRoutes(localPrefs.getString(KEY_ROUTES, null))

    fun getRoute(id: String): Route? = getRoutes().firstOrNull { it.id == id }

    /** Inserts [route], or replaces the saved route with the same id. */
    fun saveRoute(route: Route) {
        val routes = getRoutes().toMutableList()
        val index = routes.indexOfFirst { it.id == route.id }
        if (index >= 0) routes[index] = route else routes.add(route)
        writeRoutes(routes)
    }

    fun deleteRoute(id: String) = writeRoutes(getRoutes().filterNot { it.id == id })

    /** Replaces every saved route (used by settings import). */
    fun replaceRoutes(routes: List<Route>) = writeRoutes(routes)

    private fun writeRoutes(routes: List<Route>) =
        editLocal { putString(KEY_ROUTES, RouteJson.gson.toJson(routes)) }

    /** The route being edited; an empty draft when none is stored or it can't be read. */
    fun getRouteDraft(): RouteDraft =
        RouteJson.parseDraft(localPrefs.getString(KEY_ROUTE_DRAFT, null))
            ?: RouteDraft(Route(id = UUID.randomUUID().toString(), followRoads = true))

    fun saveRouteDraft(draft: RouteDraft) =
        editLocal { putString(KEY_ROUTE_DRAFT, RouteJson.gson.toJson(draft)) }

    fun getMapMode(): MapMode {
        val name = localPrefs.getString(KEY_MAP_MODE, null)
        return MapMode.entries.firstOrNull { it.name == name } ?: MapMode.LOCATION
    }

    fun saveMapMode(mode: MapMode) = editLocal { putString(KEY_MAP_MODE, mode.name) }

    fun getRouteOverlayPosition(): Pair<Int, Int>? =
        if (localPrefs.contains(KEY_ROUTE_OVERLAY_X) && localPrefs.contains(KEY_ROUTE_OVERLAY_Y)) {
            localPrefs.getInt(KEY_ROUTE_OVERLAY_X, 0) to localPrefs.getInt(KEY_ROUTE_OVERLAY_Y, 0)
        } else {
            null
        }

    fun saveRouteOverlayPosition(x: Int, y: Int) = editLocal {
        putInt(KEY_ROUTE_OVERLAY_X, x)
        putInt(KEY_ROUTE_OVERLAY_Y, y)
    }

    /**
     * Draggable start/stop FAB position as 0..1 fractions of the usable screen area.
     * Fractions (instead of raw pixels) keep it in place across rotation / screen changes.
     * Both keys must exist for a stored position to be considered valid.
     */
    fun getFabPositionX(): Float? =
        if (localPrefs.contains(KEY_FAB_POSITION_X) && localPrefs.contains(KEY_FAB_POSITION_Y)) {
            val x = localPrefs.getFloat(KEY_FAB_POSITION_X, -1f)
            if (x in 0f..1f) x else null
        } else {
            null
        }

    fun getFabPositionY(): Float? =
        if (localPrefs.contains(KEY_FAB_POSITION_X) && localPrefs.contains(KEY_FAB_POSITION_Y)) {
            val y = localPrefs.getFloat(KEY_FAB_POSITION_Y, -1f)
            if (y in 0f..1f) y else null
        } else {
            null
        }

    fun saveFabPosition(nx: Float, ny: Float) = editLocal {
        putFloat(KEY_FAB_POSITION_X, nx.coerceIn(0f, 1f))
        putFloat(KEY_FAB_POSITION_Y, ny.coerceIn(0f, 1f))
    }

    /**
     * Draggable route panel position as 0..1 fractions of the usable screen area. Same scheme as
     * the FAB so the whole card stays reachable after rotation / display-size changes. Both keys
     * must exist for a stored position to be valid.
     */
    fun getRoutePanelPositionX(): Float? =
        if (localPrefs.contains(KEY_ROUTE_PANEL_POSITION_X) && localPrefs.contains(KEY_ROUTE_PANEL_POSITION_Y)) {
            val x = localPrefs.getFloat(KEY_ROUTE_PANEL_POSITION_X, -1f)
            if (x in 0f..1f) x else null
        } else {
            null
        }

    fun getRoutePanelPositionY(): Float? =
        if (localPrefs.contains(KEY_ROUTE_PANEL_POSITION_X) && localPrefs.contains(KEY_ROUTE_PANEL_POSITION_Y)) {
            val y = localPrefs.getFloat(KEY_ROUTE_PANEL_POSITION_Y, -1f)
            if (y in 0f..1f) y else null
        } else {
            null
        }

    fun saveRoutePanelPosition(nx: Float, ny: Float) = editLocal {
        putFloat(KEY_ROUTE_PANEL_POSITION_X, nx.coerceIn(0f, 1f))
        putFloat(KEY_ROUTE_PANEL_POSITION_Y, ny.coerceIn(0f, 1f))
    }
    // endregion
    // region Geocoding server (local)
    fun getGeocodingServerUrlFlow(): Flow<String> = localFlow(KEY_GEOCODING_SERVER_URL, ::readGeocodingServerUrl)

    fun getGeocodingServerUrl(): String = readGeocodingServerUrl(localPrefs)

    suspend fun saveGeocodingServerUrl(url: String) = editLocal { putString(KEY_GEOCODING_SERVER_URL, url) }

    /** A missing or invalid stored URL (e.g. hand-edited prefs) falls back to the default server. */
    private fun readGeocodingServerUrl(prefs: SharedPreferences): String =
        normalizeServerUrl(prefs.getString(KEY_GEOCODING_SERVER_URL, null)) ?: DEFAULT_GEOCODING_SERVER_URL

    // Optional AMap Web-service key used for Chinese address search; empty disables AMap search.
    fun getAmapSearchKeyFlow(): Flow<String> = localFlow(KEY_AMAP_SEARCH_KEY, ::readAmapSearchKey)

    fun getAmapSearchKey(): String = readAmapSearchKey(localPrefs)

    suspend fun saveAmapSearchKey(key: String) = editLocal { putString(KEY_AMAP_SEARCH_KEY, key.trim()) }

    private fun readAmapSearchKey(prefs: SharedPreferences): String =
        prefs.getString(KEY_AMAP_SEARCH_KEY, null)?.trim() ?: DEFAULT_AMAP_SEARCH_KEY
    // endregion
    // region Routing server (local)
    fun getRoutingServerUrlFlow(): Flow<String> = localFlow(KEY_ROUTING_SERVER_URL, ::readRoutingServerUrl)

    fun getRoutingServerUrl(): String = readRoutingServerUrl(localPrefs)

    suspend fun saveRoutingServerUrl(url: String) = editLocal { putString(KEY_ROUTING_SERVER_URL, url) }

    /** A missing or invalid stored URL falls back to the default server. */
    private fun readRoutingServerUrl(prefs: SharedPreferences): String =
        normalizeRoutingServerUrl(prefs.getString(KEY_ROUTING_SERVER_URL, null)) ?: DEFAULT_ROUTING_SERVER_URL
    // endregion
    // region Map renderer (local)
    fun getMapRendererFlow(): Flow<MapRenderer> = localFlow(KEY_MAP_RENDERER, ::readMapRenderer)

    fun getMapRenderer(): MapRenderer = readMapRenderer(localPrefs)

    suspend fun saveMapRenderer(renderer: MapRenderer) = editLocal { putString(KEY_MAP_RENDERER, renderer.tag) }

    private fun readMapRenderer(prefs: SharedPreferences): MapRenderer =
        MapRenderer.fromTag(prefs.getString(KEY_MAP_RENDERER, null))

    /** Blank means the default OpenFreeMap styles. */
    fun getMapStyleUrlFlow(): Flow<String> = localFlow(KEY_MAP_STYLE_URL, ::readMapStyleUrl)

    fun getMapStyleUrl(): String = readMapStyleUrl(localPrefs)

    suspend fun saveMapStyleUrl(url: String) = editLocal { putString(KEY_MAP_STYLE_URL, url) }

    /** A missing or invalid stored URL falls back to blank (the default styles). */
    private fun readMapStyleUrl(prefs: SharedPreferences): String =
        normalizeMapStyleUrl(prefs.getString(KEY_MAP_STYLE_URL, null)) ?: ""
    // endregion
    // region Map source (local)
    fun getMapSourceFlow(): Flow<String> = localFlow(KEY_MAP_SOURCE) {
        it.getString(KEY_MAP_SOURCE, DEFAULT_MAP_SOURCE) ?: DEFAULT_MAP_SOURCE
    }

    fun getMapSource(): String =
        localPrefs.getString(KEY_MAP_SOURCE, DEFAULT_MAP_SOURCE) ?: DEFAULT_MAP_SOURCE

    suspend fun saveMapSource(source: String) = editLocal { putString(KEY_MAP_SOURCE, source) }
    // endregion
    // region Map Zoom (local)
    fun getMapZoom(): Double {
        val bits = localPrefs.getLong(KEY_MAP_ZOOM, java.lang.Double.doubleToRawLongBits(DEFAULT_MAP_ZOOM))
        return java.lang.Double.longBitsToDouble(bits)
    }

    fun saveMapZoom(zoom: Double) =
        editLocal { putLong(KEY_MAP_ZOOM, java.lang.Double.doubleToRawLongBits(zoom)) }
    // endregion

    // region Broadcast Control (local)
    fun getEnableBroadcastControlFlow(): Flow<Boolean> = localFlow(KEY_ENABLE_BROADCAST_CONTROL) { it.getBoolean(KEY_ENABLE_BROADCAST_CONTROL, DEFAULT_ENABLE_BROADCAST_CONTROL) }
    suspend fun saveEnableBroadcastControl(enable: Boolean) = editLocal { putBoolean(KEY_ENABLE_BROADCAST_CONTROL, enable) }
    // endregion

    // region Language (local; shared with LocaleController)
    fun getLanguageTagFlow(): Flow<String> = localFlow(KEY_LANGUAGE_TAG) { it.getString(KEY_LANGUAGE_TAG, DEFAULT_LANGUAGE_TAG) ?: DEFAULT_LANGUAGE_TAG }
    suspend fun saveLanguageTag(languageTag: String) = editLocal { putString(KEY_LANGUAGE_TAG, languageTag) }
    // endregion

    // region Theme (local)
    fun getThemeOptionFlow(): Flow<String> = localFlow(KEY_THEME_OPTION) { it.getString(KEY_THEME_OPTION, DEFAULT_THEME_OPTION) ?: DEFAULT_THEME_OPTION }
    suspend fun saveThemeOption(themeTag: String) = editLocal { putString(KEY_THEME_OPTION, themeTag) }
    // endregion

    // region MyHuanXing coordinate system (remote: read by the hook side)
    fun getCoordinateSystemFlow(): Flow<String> = remoteFlow(KEY_COORDINATE_SYSTEM, DEFAULT_COORDINATE_SYSTEM) {
        it.getString(KEY_COORDINATE_SYSTEM, DEFAULT_COORDINATE_SYSTEM) ?: DEFAULT_COORDINATE_SYSTEM
    }
    fun getCoordinateSystem(): String =
        effectiveRemote().getString(KEY_COORDINATE_SYSTEM, DEFAULT_COORDINATE_SYSTEM) ?: DEFAULT_COORDINATE_SYSTEM
    suspend fun saveCoordinateSystem(tag: String) = editRemote { putString(KEY_COORDINATE_SYSTEM, tag) }
    // endregion

    // region MyHuanXing mock-location masking (remote: read by the hook side)
    fun getEnableMockLocationMaskFlow(): Flow<Boolean> =
        remoteFlow(KEY_ENABLE_MOCK_LOCATION_MASK, DEFAULT_ENABLE_MOCK_LOCATION_MASK) {
            it.getBoolean(KEY_ENABLE_MOCK_LOCATION_MASK, DEFAULT_ENABLE_MOCK_LOCATION_MASK)
        }
    fun getEnableMockLocationMask(): Boolean =
        effectiveRemote().getBoolean(KEY_ENABLE_MOCK_LOCATION_MASK, DEFAULT_ENABLE_MOCK_LOCATION_MASK)
            ?: DEFAULT_ENABLE_MOCK_LOCATION_MASK
    suspend fun saveEnableMockLocationMask(enable: Boolean) = editRemote {
        putBoolean(KEY_ENABLE_MOCK_LOCATION_MASK, enable)
    }
    // endregion

    // region MyHuanXing runtime mode (local: manager UI only)
    /** Legacy value of the removed ROOT mode; migrated to Developer mode on read. */
    private val LEGACY_MODE_ROOT = "ROOT"

    private fun normalizeRuntimeMode(stored: String?): String {
        val value = stored ?: DEFAULT_RUNTIME_MODE
        if (value != LEGACY_MODE_ROOT) return value
        // ROOT mode was removed; reuse the equivalent test-provider mode so an old selection
        // keeps working instead of leaving no mode selected / drifting between manager and hook.
        localPrefs.edit().putString(KEY_RUNTIME_MODE, MODE_MOCK_PROVIDER).apply()
        remoteMirror.edit().putString(KEY_RUNTIME_MODE, MODE_MOCK_PROVIDER).apply()
        remotePrefs()?.edit()?.putString(KEY_RUNTIME_MODE, MODE_MOCK_PROVIDER)?.apply()
        return MODE_MOCK_PROVIDER
    }

    fun getRuntimeModeFlow(): Flow<String> = localFlow(KEY_RUNTIME_MODE) {
        normalizeRuntimeMode(it.getString(KEY_RUNTIME_MODE, null))
    }
    fun getRuntimeMode(): String =
        normalizeRuntimeMode(localPrefs.getString(KEY_RUNTIME_MODE, null))
    suspend fun saveRuntimeMode(mode: String) {
        editLocal { putString(KEY_RUNTIME_MODE, mode) }
        // Mirror to the module side so it can skip location hooks in Developer / ROOT mode.
        editRemote { putString(KEY_RUNTIME_MODE, mode) }
    }
    // endregion

    // region Auto relaunch targets (local: manager-only behaviour, never a scope request)
    fun getAutoRelaunchTargetsFlow(): Flow<Boolean> = localFlow(KEY_AUTO_RELAUNCH_TARGETS) {
        it.getBoolean(KEY_AUTO_RELAUNCH_TARGETS, DEFAULT_AUTO_RELAUNCH_TARGETS)
    }
    fun getAutoRelaunchTargets(): Boolean =
        localPrefs.getBoolean(KEY_AUTO_RELAUNCH_TARGETS, DEFAULT_AUTO_RELAUNCH_TARGETS)
    suspend fun saveAutoRelaunchTargets(enabled: Boolean) =
        editLocal { putBoolean(KEY_AUTO_RELAUNCH_TARGETS, enabled) }

    fun getAutoRelaunchPackagesFlow(): Flow<Set<String>> =
        localFlow(KEY_AUTO_RELAUNCH_PACKAGES) { parseTargetApps(it.getString(KEY_AUTO_RELAUNCH_PACKAGES, null)) }
    fun getAutoRelaunchPackages(): Set<String> =
        parseTargetApps(localPrefs.getString(KEY_AUTO_RELAUNCH_PACKAGES, null))
    suspend fun saveAutoRelaunchPackages(packageNames: Set<String>) {
        val json = gson.toJson(packageNames.filter { it.isNotBlank() }.distinct().sorted())
        editLocal { putString(KEY_AUTO_RELAUNCH_PACKAGES, json) }
    }
    // endregion

    // region Cached update-available tag (local: drawer badge without a network call)
    fun getUpdateAvailableTagFlow(): Flow<String> = localFlow(KEY_UPDATE_AVAILABLE_TAG) {
        it.getString(KEY_UPDATE_AVAILABLE_TAG, "") ?: ""
    }
    fun getUpdateAvailableTag(): String =
        localPrefs.getString(KEY_UPDATE_AVAILABLE_TAG, "") ?: ""
    suspend fun saveUpdateAvailableTag(tag: String) =
        editLocal { putString(KEY_UPDATE_AVAILABLE_TAG, tag) }
    // endregion

    // region Per-app scope profiles (remote: read by the hook side)
    fun getScopeProfilesFlow(): Flow<Map<String, ScopeProfile>> =
        remoteFlow(KEY_PER_APP_PROFILES, emptyMap()) { ScopeProfiles.parse(it.getString(KEY_PER_APP_PROFILES, null)) }

    fun getScopeProfiles(): Map<String, ScopeProfile> =
        ScopeProfiles.parse(effectiveRemote().getString(KEY_PER_APP_PROFILES, null))

    /** Pass `null` to remove the override and fall back to the global setting. */
    suspend fun saveScopeProfile(packageName: String, profile: ScopeProfile?) = editRemote {
        val updated = getScopeProfiles().toMutableMap()
        if (profile == null) updated.remove(packageName) else updated[packageName] = profile
        putString(KEY_PER_APP_PROFILES, ScopeProfiles.encode(updated))
    }
    // endregion

    // region LSPosed injection timing (remote: read by the module entry)
    fun getInjectionModeFlow(): Flow<String> = remoteFlow(KEY_INJECTION_MODE, DEFAULT_INJECTION_MODE) {
        it.getString(KEY_INJECTION_MODE, DEFAULT_INJECTION_MODE) ?: DEFAULT_INJECTION_MODE
    }
    suspend fun saveInjectionMode(mode: String) = editRemote { putString(KEY_INJECTION_MODE, mode) }
    // endregion

}
