package com.myhuanxing.app.manager.mock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuGateTest {

    @Test
    fun compatTargetsCoverMajorFusedLocationSdks() {
        assertTrue(ShizukuGate.AMAP_PACKAGE in ShizukuGate.COMPAT_TARGETS)
        assertTrue(ShizukuGate.WECHAT_PACKAGE in ShizukuGate.COMPAT_TARGETS)
        assertTrue(ShizukuGate.QQ_PACKAGE in ShizukuGate.COMPAT_TARGETS)
        assertTrue(ShizukuGate.DINGTALK_PACKAGE in ShizukuGate.COMPAT_TARGETS)
    }

    @Test
    fun adbScriptPrefixesEveryCommandAndTargetsSelectedPackage() {
        val script = ShizukuGate.adbScript(ShizukuGate.QQ_PACKAGE)
        val lines = script.lines()
        assertEquals(ShizukuGate.gpsOnlyCommands(ShizukuGate.QQ_PACKAGE).size, lines.size)
        lines.forEach { line ->
            assertTrue(line.startsWith("adb shell "))
            assertTrue(line.contains(ShizukuGate.QQ_PACKAGE))
        }
        assertTrue(lines.any { it.contains("android:wifi_scan ignore") })
        assertTrue(lines.any { it.contains("am force-stop") })
    }
}
