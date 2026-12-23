package com.myhuanxing.app.manager.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmapReverseParserTest {
    private fun regeo(pos: String, desc: String = "河北省,保定市,竞秀区") =
        """{"status":"1","data":{"code":"1","pos":"$pos","desc":"$desc"}}"""

    @Test
    fun extractsCommunityFromPos() {
        val json = regeo("在向阳家园附近, 在德惠路旁边, 靠近向阳南大街--德惠路路口")
        val place = AmapReverseParser.parse(json)!!
        assertEquals("向阳家园", place.title)
        assertEquals("保定市", place.subtitle)
    }

    @Test
    fun extractsLandmarkWhenNotResidential() {
        val json = regeo("在北京瑞安宾馆附近, 在东交民巷旁边, 靠近东交民巷--正义路路口", "北京市,北京市,东城区")
        val place = AmapReverseParser.parse(json)!!
        assertEquals("北京瑞安宾馆", place.title)
        assertEquals("北京市", place.subtitle)
    }

    @Test
    fun handlesPangAndLiSuffixes() {
        assertEquals("丝绸厂宿舍", AmapReverseParser.parse(regeo("在丝绸厂宿舍旁边, 在富阳街旁边"))!!.title)
        assertEquals("乐凯生活区", AmapReverseParser.parse(regeo("在乐凯生活区里, 在德惠路旁边"))!!.title)
    }

    @Test
    fun singleSegmentDescUsesFirstPart() {
        val place = AmapReverseParser.parse(regeo("在向阳家园附近", "北京市"))!!
        assertEquals("北京市", place.subtitle)
    }

    @Test
    fun nonSuccessStatusReturnsNull() {
        assertNull(AmapReverseParser.parse("""{"status":"0","data":{}}"""))
    }

    @Test
    fun missingPosReturnsNull() {
        assertNull(AmapReverseParser.parse("""{"status":"1","data":{"desc":"河北省,保定市,竞秀区"}}"""))
    }

    @Test
    fun malformedJsonReturnsNull() {
        assertNull(AmapReverseParser.parse("not json"))
    }
}
