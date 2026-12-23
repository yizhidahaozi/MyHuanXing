package com.myhuanxing.app.manager.geo

import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmapSearchClientTest {
    private fun tips(vararg entries: String) =
        """{"status":"1","tips":[${entries.joinToString(",")}]}"""

    @Test
    fun parsesInputTipsWithCoordinatesAndSubtitle() {
        val json = tips(
            """{"name":"竞秀公园","district":"竞秀区","city":"保定市","province":"河北省","adname":"竞秀区","location":"115.466067,38.880196"}""",
            """{"name":"乐凯中学(北校区)","district":"竞秀区","city":"保定市","province":"河北省","adname":"","location":"115.459732,38.884500"}"""
        )
        val places = AmapSearchParser.parse(json)
        assertEquals(2, places.size)
        assertEquals("竞秀公园", places[0].title)
        assertEquals(115.466067, places[0].longitude, 1e-6)
        assertEquals(38.880196, places[0].latitude, 1e-6)
        assertTrue(places[0].subtitle.contains("保定市"))
        assertTrue(places[1].title.contains("北校区"))
    }

    @Test
    fun skipsTipsWithoutUsableLocation() {
        val json = tips(
            """{"name":"无坐标","location":""}""",
            """{"name":"零坐标","location":"0,0"}""",
            """{"name":"正常","city":"保定市","location":"115.4,38.8"}"""
        )
        val places = AmapSearchParser.parse(json)
        assertEquals(1, places.size)
        assertEquals("正常", places[0].title)
    }

    @Test(expected = GeocodingException::class)
    fun nonSuccessStatusThrowsServerError() {
        AmapSearchParser.parse("""{"status":"0","info":"INVALID_USER_KEY","tips":[]}""")
    }

    @Test(expected = GeocodingException::class)
    fun malformedJsonThrowsParseError() {
        AmapSearchParser.parse("not json")
    }

    @Test
    fun urlEncodesKeyQueryAndCarriesBias() {
        val url = buildAmapSearchUrl("my key", "竞秀 公园", LatLon(38.88, 115.46))
        assertTrue(url.contains("key=my+key"))
        assertTrue(url.contains("location=115.46%2C38.88") || url.contains("location=115.46,38.88"))
        assertTrue(url.startsWith("https://restapi.amap.com/v3/assistant/inputtips?"))
    }

    @Test
    fun gcj02ResultConvertsToWgs84WhenTilesAreWgs84() {
        // AMap gives GCJ-02; OpenFreeMap tiles are WGS-84; the picked point must be WGS-84.
        val gcjLat = 38.880196
        val gcjLon = 115.466067
        val (wgsLat, wgsLon) = CoordinateTransform.convert(
            gcjLat, gcjLon, CoordinateSystem.GCJ02, CoordinateSystem.WGS84,
        )
        assertTrue(wgsLat < gcjLat)
        assertTrue(wgsLon < gcjLon)
        // Converting back reproduces the original GCJ-02 within centimetres.
        val (backLat, backLon) = CoordinateTransform.convert(
            wgsLat, wgsLon, CoordinateSystem.WGS84, CoordinateSystem.GCJ02,
        )
        assertEquals(gcjLat, backLat, 1e-6)
        assertEquals(gcjLon, backLon, 1e-6)
    }
}
