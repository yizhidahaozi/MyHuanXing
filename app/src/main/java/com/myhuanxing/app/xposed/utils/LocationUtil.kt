package com.myhuanxing.app.xposed.utils

import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.myhuanxing.app.data.DEFAULT_ACCURACY
import com.myhuanxing.app.data.DEFAULT_ALTITUDE
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_SPEED
import com.myhuanxing.app.data.DEFAULT_SPEED_ACCURACY
import com.myhuanxing.app.data.DEFAULT_VERTICAL_ACCURACY
import com.myhuanxing.app.data.CoordinateAuto
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.GpsNoise
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.data.GeoMath
import com.myhuanxing.app.xposed.hooks.JoystickHookPolicy
import com.myhuanxing.app.xposed.utils.LocationUtil.attemptHideMockProvider
import com.myhuanxing.app.xposed.utils.LocationUtil.createFakeLocation
import com.myhuanxing.app.xposed.utils.LocationUtil.log
import com.myhuanxing.app.xposed.utils.LocationUtil.updateLocation
import org.lsposed.hiddenapibypass.HiddenApiBypass
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Singleton holding the current spoofed location state and utilities for building
 * fake [Location] objects.
 *
 * All values are computed in [updateLocation] into one immutable [Snapshot] and published
 * through a single volatile reference, so readers never observe a half-updated location
 * (e.g. a latitude from one random jitter and a longitude from another).
 *
 * [updateLocation] is throttled: preference changes invalidate the snapshot immediately
 * (through [PreferencesUtil.version]) and a short time-to-live bounds staleness when the
 * platform does not deliver preference-change callbacks. This keeps the very hot
 * `Location.getXxx()` hook path from re-reading and re-parsing every preference on each call.
 */
object LocationUtil {
    private const val TAG = "[LocationUtil]"

    /**
     * Maximum age of a computed snapshot. Reading several getters of the same Location
     * almost always happens well within this window, so fields stay mutually consistent.
     */
    private const val SNAPSHOT_TTL_MS = 100L

    /**
     * Optional logger wired in by [com.myhuanxing.app.xposed.ModuleEntry].
     * When set, all [log] calls are routed through the libxposed logging channel.
     * Must be `@Volatile` because it is written from one thread and read from many.
     */
    @Volatile
    var logger: ((priority: Int, tag: String, message: String) -> Unit)? = null

    /**
     * Package name of the process this hook set was installed into. Set by
     * [com.myhuanxing.app.xposed.ModuleEntry] before hooks fire, so per-app scope
     * profiles can be resolved without threading a parameter through every hook.
     */
    @Volatile
    var currentPackageName: String? = null
    private fun log(message: String, priority: Int = Log.INFO) = logger?.invoke(priority, TAG, message)

    /**
     * Immutable view of every spoofed field. Optional fields are 0 / false when their
     * "use" option is disabled, so turning an option off clears the value on the next fix
     * instead of leaving a stale override behind.
     */
    data class Snapshot(
        val latitude: Double = 0.0,
        val longitude: Double = 0.0,
        val accuracy: Float = 0F,
        val altitude: Double = 0.0,
        val verticalAccuracy: Float = 0F,
        val meanSeaLevel: Double = 0.0,
        val meanSeaLevelAccuracy: Float = 0F,
        val speed: Float = 0F,
        val speedAccuracy: Float = 0F,
        val bearing: Float = 0F,
        val motionOverride: Boolean = false,
    )

    @Volatile
    private var snapshot = Snapshot()
    private var snapshotAtElapsedMs = 0L
    private var snapshotPrefVersion = -1L

    /** Current spoofed latitude in decimal degrees. */
    val latitude: Double get() = snapshot.latitude

    /** Current spoofed longitude in decimal degrees. */
    val longitude: Double get() = snapshot.longitude

    /** Current spoofed horizontal accuracy in metres. Zero means "not overridden". */
    val accuracy: Float get() = snapshot.accuracy

    /** Current spoofed altitude in metres above WGS-84. Zero means "not overridden". */
    val altitude: Double get() = snapshot.altitude

    /** Current spoofed vertical accuracy in metres. Zero means "not overridden". */
    val verticalAccuracy: Float get() = snapshot.verticalAccuracy

    /** Current spoofed MSL altitude in metres (API 34+). Zero means "not overridden". */
    val meanSeaLevel: Double get() = snapshot.meanSeaLevel

    /** Current spoofed MSL altitude accuracy in metres (API 34+). Zero means "not overridden". */
    val meanSeaLevelAccuracy: Float get() = snapshot.meanSeaLevelAccuracy

    /** Current spoofed ground speed in m/s. Zero means "not overridden". */
    val speed: Float get() = snapshot.speed

    /** Current spoofed speed accuracy in m/s. Zero means "not overridden". */
    val speedAccuracy: Float get() = snapshot.speedAccuracy

    /** Current spoofed bearing in degrees. Only reported while [motionOverride] is `true`. */
    val bearing: Float get() = snapshot.bearing

    /**
     * `true` while a live joystick session drives speed and bearing. Speed and bearing are then
     * reported even when zero, because a stationary joystick must report 0 m/s, not the real speed.
     */
    val motionOverride: Boolean get() = snapshot.motionOverride

    /**
     * Builds a [Location] object populated with the current spoofed field values.
     *
     * A single [Snapshot] is captured at the start, so every field comes from the same fix.
     *
     * If [originalLocation] is provided its metadata (time, bearing, elapsed realtime, etc.)
     * is preserved; otherwise a fresh [Location] is created with a slightly backdated timestamp
     * to satisfy recency checks in some apps.
     *
     * Only non-zero spoofed fields are applied, so unset optional fields fall back to whatever
     * the [originalLocation] carried. The mock-provider flag is cleared via [attemptHideMockProvider].
     *
     * @param originalLocation Optional real location whose metadata is copied into the result.
     * @param provider Location provider string written into the returned [Location].
     */
    fun createFakeLocation(originalLocation: Location? = null, provider: String = LocationManager.GPS_PROVIDER): Location {
        val current = snapshot
        val fakeLocation = if (originalLocation == null) {
            Location(provider).apply {
                time = System.currentTimeMillis() - 300
            }
        } else {
            Location(originalLocation.provider).apply {
                time = originalLocation.time
                accuracy = originalLocation.accuracy
                bearing = originalLocation.bearing
                bearingAccuracyDegrees = originalLocation.bearingAccuracyDegrees
                elapsedRealtimeNanos = originalLocation.elapsedRealtimeNanos
                verticalAccuracyMeters = originalLocation.verticalAccuracyMeters
            }
        }

        fakeLocation.latitude = current.latitude
        fakeLocation.longitude = current.longitude

        if (current.accuracy != 0F) {
            fakeLocation.accuracy = current.accuracy
        }

        if (current.altitude != 0.0) {
            fakeLocation.altitude = current.altitude
        }

        if (current.verticalAccuracy != 0F) {
            fakeLocation.verticalAccuracyMeters = current.verticalAccuracy
        }

        if (current.motionOverride) {
            fakeLocation.speed = current.speed
            fakeLocation.speedAccuracyMetersPerSecond = current.speedAccuracy
            fakeLocation.bearing = current.bearing
        } else {
            if (current.speed != 0F) {
                fakeLocation.speed = current.speed
            }

            if (current.speedAccuracy != 0F) {
                fakeLocation.speedAccuracyMetersPerSecond = current.speedAccuracy
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (current.meanSeaLevel != 0.0) {
                fakeLocation.mslAltitudeMeters = current.meanSeaLevel
            }

            if (current.meanSeaLevelAccuracy != 0F) {
                fakeLocation.mslAltitudeAccuracyMeters = current.meanSeaLevelAccuracy
            }
        }

        attemptHideMockProvider(fakeLocation)

        return fakeLocation
    }

    /**
     * Recomputes the spoofed snapshot when preferences changed or the current snapshot is older
     * than [SNAPSHOT_TTL_MS]. Cheap enough to call from every hooked getter.
     */
    fun updateLocation() {
        val prefVersion = PreferencesUtil.version
        if (prefVersion == snapshotPrefVersion &&
            SystemClock.elapsedRealtime() - snapshotAtElapsedMs < SNAPSHOT_TTL_MS
        ) {
            return
        }
        synchronized(this) {
            val version = PreferencesUtil.version
            val now = SystemClock.elapsedRealtime()
            if (version == snapshotPrefVersion && now - snapshotAtElapsedMs < SNAPSHOT_TTL_MS) {
                return
            }
            val next = buildSnapshot()
            if (next != null) {
                snapshot = next
            }
            snapshotPrefVersion = version
            snapshotAtElapsedMs = now
        }
    }

    /**
     * Reads the latest spoofed location settings from [PreferencesUtil] and derives one
     * consistent snapshot. Returns `null` when no target point is selected or an error
     * occurs, in which case the previous snapshot is kept.
     */
    private fun buildSnapshot(): Snapshot? = runCatching {
        val location = PreferencesUtil.getLastClickedLocation()
        if (location == null) {
            log("Last clicked location is null")
            return@runCatching null
        }

        val scopePackage = currentPackageName
        val motion = JoystickHookPolicy.resolveMotion(
            joystick = JoystickHookPolicy.activeState(
                PreferencesUtil.getJoystickState(),
                System.currentTimeMillis()
            ),
            useRandomize = PreferencesUtil.getUseRandomizeFor(scopePackage),
            useSpeed = PreferencesUtil.getUseSpeed() == true,
            speed = PreferencesUtil.getSpeed() ?: DEFAULT_SPEED,
            useSpeedAccuracy = PreferencesUtil.getUseSpeedAccuracy() == true,
            speedAccuracy = PreferencesUtil.getSpeedAccuracy() ?: DEFAULT_SPEED_ACCURACY,
        )

        var latitude: Double
        var longitude: Double
        if (motion.randomize) {
            val randomizationRadius = PreferencesUtil.getRandomizeRadiusFor(scopePackage)
            val (randomLat, randomLon) = getRandomLocation(location.latitude, location.longitude, randomizationRadius)
            latitude = randomLat
            longitude = randomLon
        } else {
            latitude = location.latitude
            longitude = location.longitude
        }

        // Optional GNSS measurement noise. Deliberately separate from the random offset above:
        // it adds a tiny fresh jitter on every fix, staying off by default so the selected
        // coordinate remains exact unless the user opts in.
        val noise = GpsNoise.fromTag(PreferencesUtil.getGpsNoiseFor(scopePackage))
        if (noise.radiusMeters > 0.0) {
            val (noisyLat, noisyLon) = getRandomLocation(latitude, longitude, noise.radiusMeters)
            latitude = noisyLat
            longitude = noisyLon
        }

        // MyHuanXing auto calibration: the picked coordinate is in the datum of the tiles it was
        // picked on (OpenFreeMap = WGS-84, AMap = GCJ-02). Android's system Location API is
        // WGS-84 by contract, so AUTO always injects WGS-84; an explicit manual coordinate system
        // is still honoured for apps that bypass the system contract and consume raw coordinates.
        val datum = CoordinateSystem.fromTag(PreferencesUtil.getMapDatum())
        val configured = PreferencesUtil.getCoordinateSystemFor(scopePackage)
        val targetSystem = CoordinateAuto.injectionTarget(configured)
        if (targetSystem != datum) {
            val (convertedLat, convertedLon) = CoordinateTransform.convert(
                latitude, longitude, from = datum, to = targetSystem
            )
            latitude = convertedLat
            longitude = convertedLon
        }

        Snapshot(
            latitude = latitude,
            longitude = longitude,
            // Optional fields are derived fresh on every snapshot: when a toggle is switched
            // off the value becomes 0 instead of retaining the previously applied override.
            accuracy = if (PreferencesUtil.getUseAccuracy() == true) {
                (PreferencesUtil.getAccuracy() ?: DEFAULT_ACCURACY).toFloat()
            } else {
                0F
            },
            altitude = if (PreferencesUtil.getUseAltitude() == true) {
                PreferencesUtil.getAltitude() ?: DEFAULT_ALTITUDE
            } else {
                0.0
            },
            verticalAccuracy = if (PreferencesUtil.getUseVerticalAccuracy() == true) {
                PreferencesUtil.getVerticalAccuracy() ?: DEFAULT_VERTICAL_ACCURACY
            } else {
                0F
            },
            meanSeaLevel = if (PreferencesUtil.getUseMeanSeaLevel() == true) {
                PreferencesUtil.getMeanSeaLevel() ?: DEFAULT_MEAN_SEA_LEVEL
            } else {
                0.0
            },
            meanSeaLevelAccuracy = if (PreferencesUtil.getUseMeanSeaLevelAccuracy() == true) {
                PreferencesUtil.getMeanSeaLevelAccuracy() ?: DEFAULT_MEAN_SEA_LEVEL_ACCURACY
            } else {
                0F
            },
            speed = motion.speed,
            speedAccuracy = motion.speedAccuracy,
            bearing = motion.bearing,
            motionOverride = motion.override,
        )
    }.onFailure { log("Error - ${it.message}", priority = Log.ERROR) }.getOrNull()

    /**
     * Calculates a uniformly distributed random point within a circle of [radiusInMeters]
     * centred at ([lat], [lon]) using the Haversine formula.
     *
     * @return A [Pair] of (latitude, longitude) in decimal degrees, clamped/normalised
     *         to valid WGS-84 ranges.
     */
    private fun getRandomLocation(lat: Double, lon: Double, radiusInMeters: Double): Pair<Double, Double> {
        val distance = radiusInMeters * sqrt(Random.nextDouble())
        val bearing = 360.0 * Random.nextDouble()
        return GeoMath.destination(lat, lon, bearing, distance)
    }

    /**
     * Attempts to clear the mock-provider flag on [fakeLocation] via the hidden API
     * `Location.setIsFromMockProvider(false)`, bypassed using [HiddenApiBypass].
     *
     * Failure is logged but silently swallowed — some ROM variants or future API levels
     * may block this call, in which case spoofing still works but the mock flag remains set.
     */
    private fun attemptHideMockProvider(fakeLocation: Location) {
        runCatching {
            HiddenApiBypass.invoke(fakeLocation.javaClass, fakeLocation, "setIsFromMockProvider", false)
            log("invoked hidden API - setIsFromMockProvider: false)")
        }.onFailure { log("Not possible to mock - ${it.message}", priority = Log.ERROR) }
    }

    /**
     * Logs the current snapshot values. Not called in production, but useful for debugging.
     */
    @Suppress("unused")
    private fun logCurrentValues() {
        val current = snapshot
        log("Updated fake location values to:")
        log("\tCoordinates: (latitude = ${current.latitude}, longitude = ${current.longitude})")
        log("\tAccuracy: ${current.accuracy}")
        log("\tAltitude: ${current.altitude}")
        log("\tVertical Accuracy: ${current.verticalAccuracy}")
        log("\tMean Sea Level: ${current.meanSeaLevel}")
        log("\tMean Sea Level Accuracy: ${current.meanSeaLevelAccuracy}")
        log("\tSpeed: ${current.speed}")
        log("\tSpeed Accuracy: ${current.speedAccuracy}")
    }
}
