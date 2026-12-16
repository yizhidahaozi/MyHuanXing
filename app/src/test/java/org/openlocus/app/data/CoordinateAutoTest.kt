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
    fun amapPickToGcj02TargetDoesNotDoubleOffset() {
        // A point picked on AMap is already GCJ-02. Feeding it to a GCJ-02 target must be a no-op.
        // This is the core fix: the old code assumed WGS-84 and applied a second ~500 m offset.
        val pickedLat = 39.9087 + 0.0019 // approximate GCJ-02 of Beijing WGS-84
        val pickedLon = 116.3975 + 0.0034
        val (lat, lon) = CoordinateTransform.convert(
            pickedLat, pickedLon, CoordinateSystem.GCJ02, CoordinateSystem.GCJ02
        )
        assertEquals(pickedLat, lat, 1e-9)
        assertEquals(pickedLon, lon, 1e-9)
    }

    @Test
    fun openfreeMapPickToGcj02TargetAppliesSingleOffset() {
        // A point picked on OpenFreeMap is WGS-84; a GCJ-02 target needs exactly one conversion.
        val (lat, lon) = CoordinateTransform.convert(
            39.9087, 116.3975, CoordinateSystem.WGS84, CoordinateSystem.GCJ02
        )
        assertEquals(lat, CoordinateTransform.wgs84ToGcj02(39.9087, 116.3975).first, 1e-9)
        assertEquals(lon, CoordinateTransform.wgs84ToGcj02(39.9087, 116.3975).second, 1e-9)
    }
}
