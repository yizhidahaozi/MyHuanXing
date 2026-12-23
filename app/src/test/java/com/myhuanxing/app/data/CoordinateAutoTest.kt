package com.myhuanxing.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateAutoTest {

    @Test
    fun amapTilesAreGcj02EverythingElseIsWgs84() {
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.datumOfMapSource("AMAP"))
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.datumOfMapSource("amap"))
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.datumOfMapSource("OPENFREEMAP"))
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.datumOfMapSource("AUTO", localeIsChinese = false))
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.datumOfMapSource("AUTO", localeIsChinese = true))
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.datumOfMapSource(null))
    }

    @Test
    fun explicitTargetHonoursManualChoiceButNotAuto() {
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.explicitTarget("GCJ02"))
        assertEquals(CoordinateSystem.BD09, CoordinateAuto.explicitTarget("BD09"))
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.explicitTarget("WGS84"))
        assertNull(CoordinateAuto.explicitTarget("AUTO"))
        assertNull(CoordinateAuto.explicitTarget(null))
        assertNull(CoordinateAuto.explicitTarget(""))
    }

    @Test
    fun baiduPackagesInferBd09() {
        assertEquals(CoordinateSystem.BD09, CoordinateAuto.inferFromPackage("com.baidu.BaiduMap"))
        assertEquals(CoordinateSystem.BD09, CoordinateAuto.inferFromPackage("com.baidu.searchbox"))
    }

    @Test
    fun chineseMapPackagesInferGcj02() {
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.inferFromPackage("com.autonavi.minimap"))
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.inferFromPackage("com.tencent.map"))
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.inferFromPackage("com.sdu.didi.psnger"))
    }

    @Test
    fun unknownPackagesGiveNoHint() {
        assertNull(CoordinateAuto.inferFromPackage("org.telegram.messenger"))
        assertNull(CoordinateAuto.inferFromPackage(null))
    }

    @Test
    fun autoInjectionAlwaysTargetsWgs84() {
        // The system Location API is WGS-84 by contract; map SDKs convert internally.
        // AUTO/unset must never target the app's display datum (that double-offsets by ~500 m).
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.injectionTarget(null))
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.injectionTarget("AUTO"))
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.injectionTarget(""))
    }

    @Test
    fun manualInjectionTargetStillHonoured() {
        assertEquals(CoordinateSystem.GCJ02, CoordinateAuto.injectionTarget("GCJ02"))
        assertEquals(CoordinateSystem.BD09, CoordinateAuto.injectionTarget("BD09"))
        assertEquals(CoordinateSystem.WGS84, CoordinateAuto.injectionTarget("WGS84"))
    }

    @Test
    fun amapPickToSystemLocationConvertsBackToWgs84Once() {
        // A point picked on AMap is GCJ-02; injecting into the system Location API must send
        // WGS-84 so the target map SDK applies the GCJ-02 offset exactly once when drawing.
        val pickedOnAmapLat = 38.862011
        val pickedOnAmapLon = 115.460561
        val (lat, lon) = CoordinateTransform.convert(
            pickedOnAmapLat, pickedOnAmapLon, CoordinateSystem.GCJ02, CoordinateAuto.injectionTarget("AUTO")
        )
        val (expectedLat, expectedLon) = CoordinateTransform.gcj02ToWgs84(pickedOnAmapLat, pickedOnAmapLon)
        assertEquals(expectedLat, lat, 1e-9)
        assertEquals(expectedLon, lon, 1e-9)
        // Round-trip through the SDK's own forward conversion lands back on the picked point.
        val (shownLat, shownLon) = CoordinateTransform.wgs84ToGcj02(lat, lon)
        assertEquals(pickedOnAmapLat, shownLat, 1e-6)
        assertEquals(pickedOnAmapLon, shownLon, 1e-6)
    }

    @Test
    fun openfreeMapPickToSystemLocationIsNoOp() {
        // A point picked on OpenFreeMap is already WGS-84 -- no conversion needed for injection.
        val (lat, lon) = CoordinateTransform.convert(
            39.9087, 116.3975, CoordinateSystem.WGS84, CoordinateAuto.injectionTarget("AUTO")
        )
        assertEquals(39.9087, lat, 1e-9)
        assertEquals(116.3975, lon, 1e-9)
    }
}
