package com.myhuanxing.app.xposed.utils

import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import com.myhuanxing.app.data.DEFAULT_ACCURACY
import com.myhuanxing.app.data.DEFAULT_ALTITUDE
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL
import com.myhuanxing.app.data.DEFAULT_MEAN_SEA_LEVEL_ACCURACY
import com.myhuanxing.app.data.DEFAULT_RANDOMIZE_RADIUS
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
 * All mutable fields are updated exclusively by [updateLocation], which pulls the
 * latest values from [PreferencesUtil] on every call. External callers (hooks) read
 * the fields but cannot write them directly.
 */
object LocationUtil {
    private const val TAG = "[LocationUtil]"

    /**
     * Optional logger wired in by [com.myhuanxing.app.xposed.ModuleEntry].
     * When set, all [log] calls are routed through the libxposed logging channel.
     * Must be `@Volatile` because it is written from one thread and read from many.
     */
    @Volatile
    var logger: ((priority: Int, tag: String, message: String) -> Unit)? = null

    /**
     * Package name of the process this hook set was installed into. Set once by
     * [com.myhuanxing.app.xposed.ModuleEntry] before hooks fire, so per-app scope
     * profiles can be resolved without threading a parameter through every hook.
     */
    @Volatile
    var currentPackageName: String? = null
    private fun log(message: String, priority: Int = Log.INFO) = logger?.invoke(priority, TAG, message)

    /** Current spoofed latitude in decimal degrees. Updated by [updateLocation]. */
    var latitude: Double = 0.0
        private set
    /** Current spoofed longitude in decimal degrees. Updated by [updateLocation]. */
    var longitude: Double = 0.0
        private set
    /** Current spoofed horizontal accuracy in metres. Zero means "not overridden". */
    var accuracy: Float = 0F
        private set
    /** Current spoofed altitude in metres above WGS-84. Zero means "not overridden". */
    var altitude: Double = 0.0
        private set
    /** Current spoofed vertical accuracy in metres. Zero means "not overridden". */
    var verticalAccuracy: Float = 0F
        private set
    /** Current spoofed MSL altitude in metres (API 34+). Zero means "not overridden". */
    var meanSeaLevel: Double = 0.0
        private set
    /** Current spoofed MSL altitude accuracy in metres (API 34+). Zero means "not overridden". */
    var meanSeaLevelAccuracy: Float = 0F
        private set
    /** Current spoofed ground speed in m/s. Zero means "not overridden". */
    var speed: Float = 0F
        private set
    /** Current spoofed speed accuracy in m/s. Zero means "not overridden". */
    var speedAccuracy: Float = 0F
        private set
    /** Current spoofed bearing in degrees. Only reported while [motionOverride] is `true`. */
    var bearing: Float = 0F
        private set
    /**
     * `true` while a live joystick session drives speed and bearing. Speed and bearing are then
     * reported even when zero, because a stationary joystick must report 0 m/s, not the real speed.
     */
    var motionOverride: Boolean = false
        private set

    /**
     * Builds a [Location] object populated with the current spoofed field values.
     *
     * If [originalLocation] is provided its metadata (time, bearing, elapsed realtime, etc.)
     * is preserved; otherwise a fresh [Location] is created with a slightly backdated timestamp
     * to satisfy recency checks in some apps.
     *
     * Only non-zero spoofed fields are applied, so unset optional fields fall back to whatever
     * the [originalLocation] carried. The mock-provider flag is cleared via [attemptHideMockProvider].
     *
     * This method is `@Synchronized` to prevent reading partially-updated fields if
     * [updateLocation] is called concurrently.
     *
     * @param originalLocation Optional real location whose metadata is copied into the result.
     * @param provider Location provider string written into the returned [Location].
     */
    @Synchronized
    fun createFakeLocation(originalLocation: Location? = null, provider: String = LocationManager.GPS_PROVIDER): Location {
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

        fakeLocation.latitude = latitude
        fakeLocation.longitude = longitude

        if (accuracy != 0F) {
            fakeLocation.accuracy = accuracy
        }

        if (altitude != 0.0) {
            fakeLocation.altitude = altitude
        }

        if (verticalAccuracy != 0F) {
            fakeLocation.verticalAccuracyMeters = verticalAccuracy
        }

        if (motionOverride) {
            fakeLocation.speed = speed
            fakeLocation.speedAccuracyMetersPerSecond = speedAccuracy
            fakeLocation.bearing = bearing
        } else {
            if (speed != 0F) {
                fakeLocation.speed = speed
            }

            if (speedAccuracy != 0F) {
                fakeLocation.speedAccuracyMetersPerSecond = speedAccuracy
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (meanSeaLevel != 0.0) {
                fakeLocation.mslAltitudeMeters = meanSeaLevel
            }

            if (meanSeaLevelAccuracy != 0F) {
                fakeLocation.mslAltitudeAccuracyMeters = meanSeaLevelAccuracy
            }
        }

        attemptHideMockProvider(fakeLocation)

        return fakeLocation
    }

    /**
     * Reads the latest spoofed location settings from [PreferencesUtil] and updates all
     * mutable fields on this object.
     *
     * Coordinates are either taken directly from the last clicked location or randomized
     * within a user-configured radius using the Haversine formula. Optional fields
     * (accuracy, altitude, speed, etc.) are only updated when their corresponding
     * "use" flag is enabled in preferences.
     *
     * While a fresh joystick state is published (see [JoystickHookPolicy.activeState]), randomize
     * and the custom speed settings are paused and the joystick's speed and bearing are used.
     *
     * This method is `@Synchronized` to guarantee that [createFakeLocation] always sees a
     * consistent snapshot even when called from a different thread.
     */
    @Synchronized
    fun updateLocation() {
        runCatching {
            val location = PreferencesUtil.getLastClickedLocation() ?: run {
                log("Last clicked location is null")
                return
            }

            val scopePackage = currentPackageName
            val motion = JoystickHookPolicy.resolveMotion(
                joystick = JoystickHookPolicy.activeState(PreferencesUtil.getJoystickState(), System.currentTimeMillis()),
                useRandomize = PreferencesUtil.getUseRandomizeFor(scopePackage),
                useSpeed = PreferencesUtil.getUseSpeed() == true,
                speed = PreferencesUtil.getSpeed() ?: DEFAULT_SPEED,
                useSpeedAccuracy = PreferencesUtil.getUseSpeedAccuracy() == true,
                speedAccuracy = PreferencesUtil.getSpeedAccuracy() ?: DEFAULT_SPEED_ACCURACY,
            )

            if (motion.randomize) {
                val randomizationRadius = PreferencesUtil.getRandomizeRadiusFor(scopePackage)
                val (randomLat, randomLon) = getRandomLocation(location.latitude, location.longitude, randomizationRadius)
                latitude = randomLat
                longitude = randomLon
            } else {
                latitude = location.latitude
                longitude = location.longitude
            }

            // Optional GNSS measurement noise. This is deliberately separate from the random
            // offset above: it adds a tiny fresh jitter on every fix, staying off by default so
            // the selected coordinate remains exact unless the user opts in.
            val noise = GpsNoise.fromTag(PreferencesUtil.getGpsNoiseFor(scopePackage))
            if (noise.radiusMeters > 0.0) {
                val (noisyLat, noisyLon) = getRandomLocation(latitude, longitude, noise.radiusMeters)
                latitude = noisyLat
                longitude = noisyLon
            }

            // MyHuanXing auto calibration: the picked coordinate is in the datum of the tiles it was
            // picked on (OpenFreeMap = WGS-84, AMap = GCJ-02). We inject into Android's system
            // Location API, whose lat/lng are contractually WGS-84 -- the map SDK in the target app
            // converts WGS-84 -> its own tile datum (GCJ-02/BD-09) internally when drawing.
            // Therefore, in AUTO mode the correct target is ALWAYS WGS-84, never the target app's
            // display datum: feeding an already-offset GCJ-02 point makes the SDK apply the offset
            // a second time (~500 m). On a moving route, road snapping then drags the marker onto
            // wrong streets/communities, which looks like the route "跑穿小区/大街".
            // An explicit manual coordinate system is still honoured for special apps that bypass
            // the system contract and consume raw coordinates directly.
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
            log("Coordinate calibration: from=${datum.tag} to=${targetSystem.tag} pkg=$scopePackage")

            if (PreferencesUtil.getUseAccuracy() == true) {
                accuracy = (PreferencesUtil.getAccuracy() ?: DEFAULT_ACCURACY).toFloat()
            }

            if (PreferencesUtil.getUseAltitude() == true) {
                altitude = PreferencesUtil.getAltitude() ?: DEFAULT_ALTITUDE
            }

            if (PreferencesUtil.getUseVerticalAccuracy() == true) {
                verticalAccuracy = PreferencesUtil.getVerticalAccuracy() ?: DEFAULT_VERTICAL_ACCURACY
            }

            if (PreferencesUtil.getUseMeanSeaLevel() == true) {
                meanSeaLevel = PreferencesUtil.getMeanSeaLevel() ?: DEFAULT_MEAN_SEA_LEVEL
            }

            if (PreferencesUtil.getUseMeanSeaLevelAccuracy() == true) {
                meanSeaLevelAccuracy = PreferencesUtil.getMeanSeaLevelAccuracy() ?: DEFAULT_MEAN_SEA_LEVEL_ACCURACY
            }

            motionOverride = motion.override
            speed = motion.speed
            speedAccuracy = motion.speedAccuracy
            bearing = motion.bearing
        }.onFailure { log("Error - ${it.message}", priority = Log.ERROR) }
    }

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
     * Logs all current spoofed location values. Not called in production, but useful for debugging.
     */
    @Suppress("unused")
    private fun logCurrentValues() {
        log("Updated fake location values to:")
        log("\tCoordinates: (latitude = $latitude, longitude = $longitude)")
        log("\tAccuracy: $accuracy")
        log("\tAltitude: $altitude")
        log("\tVertical Accuracy: $verticalAccuracy")
        log("\tMean Sea Level: $meanSeaLevel")
        log("\tMean Sea Level Accuracy: $meanSeaLevelAccuracy")
        log("\tSpeed: $speed")
        log("\tSpeed Accuracy: $speedAccuracy")
    }
}
