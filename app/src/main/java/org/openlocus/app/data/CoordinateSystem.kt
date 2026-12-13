package org.openlocus.app.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Coordinate systems supported by OpenLocus.
 *
 * MapLibre / osmdroid tiles are WGS-84. Many Chinese map SDKs consume GCJ-02 ("Mars")
 * or BD-09 coordinates. When a hook target renders locations on such a map, feeding it
 * raw WGS-84 produces a visible offset. Convert before building the spoofed Location.
 */
enum class CoordinateSystem(val tag: String) {
    WGS84("WGS84"),
    GCJ02("GCJ02"),
    BD09("BD09");

    companion object {
        fun fromTag(tag: String?): CoordinateSystem =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: WGS84
    }
}

/**
 * Pure-Kotlin coordinate conversion, no Android dependencies so it can be unit tested on the JVM.
 *
 * GCJ-02 uses the standard obfuscation parameters (a = 6378245.0, ee = 0.00669342162296594323).
 * The inverse is solved by fixed-point iteration, which converges to centimetre-level accuracy
 * within 6 iterations for in-China coordinates.
 */
object CoordinateTransform {
    private const val A = 6378245.0
    private const val EE = 0.00669342162296594323
    private const val X_PI = 3.14159265358979324 * 3000.0 / 180.0

    /** True for coordinates inside the region where the GCJ-02 offset is applied. */
    fun outOfChina(latitude: Double, longitude: Double): Boolean =
        longitude < 72.004 || longitude > 137.8347 || latitude < 0.8293 || latitude > 55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * Math.PI) + 40.0 * sin(y / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * Math.PI) + 320.0 * sin(y * Math.PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * Math.PI) + 40.0 * sin(x / 3.0 * Math.PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * Math.PI) + 300.0 * sin(x / 30.0 * Math.PI)) * 2.0 / 3.0
        return ret
    }

    private fun delta(latitude: Double, longitude: Double): Pair<Double, Double> {
        if (outOfChina(latitude, longitude)) return 0.0 to 0.0
        var dLat = transformLat(longitude - 105.0, latitude - 35.0)
        var dLon = transformLon(longitude - 105.0, latitude - 35.0)
        val radLat = latitude / 180.0 * Math.PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * Math.PI)
        dLon = (dLon * 180.0) / (A / sqrtMagic * cos(radLat) * Math.PI)
        return dLat to dLon
    }

    fun wgs84ToGcj02(latitude: Double, longitude: Double): Pair<Double, Double> {
        val (dLat, dLon) = delta(latitude, longitude)
        return (latitude + dLat) to (longitude + dLon)
    }

    fun gcj02ToWgs84(latitude: Double, longitude: Double): Pair<Double, Double> {
        if (outOfChina(latitude, longitude)) return latitude to longitude
        var wgsLat = latitude
        var wgsLon = longitude
        repeat(6) {
            val (dLat, dLon) = delta(wgsLat, wgsLon)
            wgsLat = latitude - dLat
            wgsLon = longitude - dLon
        }
        return wgsLat to wgsLon
    }

    fun gcj02ToBd09(latitude: Double, longitude: Double): Pair<Double, Double> {
        val z = sqrt(latitude * latitude + longitude * longitude) + 0.00002 * sin(latitude * X_PI)
        val theta = Math.atan2(latitude, longitude) + 0.000003 * cos(longitude * X_PI)
        return (z * sin(theta) + 0.006) to (z * cos(theta) + 0.0065)
    }

    fun bd09ToGcj02(latitude: Double, longitude: Double): Pair<Double, Double> {
        val x = longitude - 0.0065
        val y = latitude - 0.006
        val z = sqrt(x * x + y * y) - 0.00002 * sin(y * X_PI)
        val theta = Math.atan2(y, x) - 0.000003 * cos(x * X_PI)
        return (z * sin(theta)) to (z * cos(theta))
    }

    /** Converts a map-picked WGS-84 coordinate into the coordinate system the target expects. */
    fun fromWgs84(latitude: Double, longitude: Double, target: CoordinateSystem): Pair<Double, Double> =
        when (target) {
            CoordinateSystem.WGS84 -> latitude to longitude
            CoordinateSystem.GCJ02 -> wgs84ToGcj02(latitude, longitude)
            CoordinateSystem.BD09 -> {
                val (gcjLat, gcjLon) = wgs84ToGcj02(latitude, longitude)
                gcj02ToBd09(gcjLat, gcjLon)
            }
        }

    /** Generic conversion between any two supported systems. */
    fun convert(latitude: Double, longitude: Double, from: CoordinateSystem, to: CoordinateSystem): Pair<Double, Double> {
        if (from == to) return latitude to longitude
        val (wgsLat, wgsLon) = when (from) {
            CoordinateSystem.WGS84 -> latitude to longitude
            CoordinateSystem.GCJ02 -> gcj02ToWgs84(latitude, longitude)
            CoordinateSystem.BD09 -> {
                val (gcjLat, gcjLon) = bd09ToGcj02(latitude, longitude)
                gcj02ToWgs84(gcjLat, gcjLon)
            }
        }
        return fromWgs84(wgsLat, wgsLon, to)
    }
}
