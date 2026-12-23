package com.myhuanxing.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordinateTransformTest {

    private fun assertNear(expected: Double, actual: Double, epsilon: Double = 1e-6) {
        assertEquals(expected, actual, epsilon)
    }

    @Test
    fun identityConversionIsExact() {
        val (lat, lon) = CoordinateTransform.convert(39.9087, 116.3975, CoordinateSystem.WGS84, CoordinateSystem.WGS84)
        assertNear(39.9087, lat)
        assertNear(116.3975, lon)
    }

    @Test
    fun gcj02OffsetIsAppliedInsideChina() {
        val (lat, lon) = CoordinateTransform.wgs84ToGcj02(39.9087, 116.3975)
        assertTrue("GCJ-02 latitude must differ from WGS-84", kotlin.math.abs(lat - 39.9087) > 0.001)
        assertTrue("GCJ-02 longitude must differ from WGS-84", kotlin.math.abs(lon - 116.3975) > 0.001)
    }

    @Test
    fun outOfChinaCoordinatesAreUnchanged() {
        val (lat, lon) = CoordinateTransform.wgs84ToGcj02(48.8566, 2.3522)
        assertNear(48.8566, lat)
        assertNear(2.3522, lon)
        assertTrue(CoordinateTransform.outOfChina(48.8566, 2.3522))
        assertFalse(CoordinateTransform.outOfChina(39.9087, 116.3975))
    }

    @Test
    fun gcj02InverseRoundTrips() {
        val (gcjLat, gcjLon) = CoordinateTransform.wgs84ToGcj02(31.2304, 121.4737)
        val (lat, lon) = CoordinateTransform.gcj02ToWgs84(gcjLat, gcjLon)
        assertNear(31.2304, lat)
        assertNear(121.4737, lon)
    }

    @Test
    fun bd09RoundTripsThroughWgs84() {
        val (bdLat, bdLon) = CoordinateTransform.fromWgs84(22.5431, 114.0579, CoordinateSystem.BD09)
        val (gcjLat, gcjLon) = CoordinateTransform.bd09ToGcj02(bdLat, bdLon)
        val (lat, lon) = CoordinateTransform.gcj02ToWgs84(gcjLat, gcjLon)
        assertNear(22.5431, lat)
        assertNear(114.0579, lon)
    }

    @Test
    fun genericConvertIsConsistent() {
        val (gcjLat, gcjLon) = CoordinateTransform.convert(39.9087, 116.3975, CoordinateSystem.WGS84, CoordinateSystem.GCJ02)
        val (lat, lon) = CoordinateTransform.convert(gcjLat, gcjLon, CoordinateSystem.GCJ02, CoordinateSystem.WGS84)
        assertNear(39.9087, lat)
        assertNear(116.3975, lon)
    }

    @Test
    fun unknownTagFallsBackToWgs84() {
        assertEquals(CoordinateSystem.WGS84, CoordinateSystem.fromTag(null))
        assertEquals(CoordinateSystem.GCJ02, CoordinateSystem.fromTag("gcj02"))
    }
}
