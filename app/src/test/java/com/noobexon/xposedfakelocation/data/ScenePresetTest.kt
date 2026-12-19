package com.noobexon.xposedfakelocation.data

import com.myhuanxing.app.data.GpsNoise
import com.myhuanxing.app.data.Scene
import com.myhuanxing.app.data.Scenes
import com.myhuanxing.app.data.model.JoystickMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies scene value detection and that manual edits degrade the active scene to Custom. */
class ScenePresetTest {

    @Test
    fun detects_eachScene() {
        Scenes.ALL.forEach { (scene, values) ->
            assertEquals(scene, Scenes.detect(values))
        }
    }

    @Test
    fun detects_customAfterManualTweak() {
        val tweaked = Scenes.COMMUTE.copy(joystickMode = JoystickMode.CONSTANT)
        assertEquals(Scene.CUSTOM, Scenes.detect(tweaked))
    }

    @Test
    fun scenes_areDistinct() {
        val seen = Scenes.ALL.map { it.second }.toSet()
        assertEquals(Scenes.ALL.size, seen.size)
    }

    @Test
    fun fromTag_fallsBackToCustom() {
        assertEquals(Scene.COMMUTE, Scene.fromTag("commute"))
        assertEquals(Scene.CUSTOM, Scene.fromTag("garbage"))
        assertEquals(Scene.CUSTOM, Scene.fromTag(null))
    }

    @Test
    fun noiseLevels_haveDistinctRadiiAndSafeFallback() {
        assertEquals(0.0, GpsNoise.OFF.radiusMeters, 0.0)
        assertTrue(GpsNoise.LOW.radiusMeters < GpsNoise.NORMAL.radiusMeters)
        assertTrue(GpsNoise.NORMAL.radiusMeters < GpsNoise.HIGH.radiusMeters)
        assertEquals(GpsNoise.OFF, GpsNoise.fromTag("garbage"))
        assertEquals(GpsNoise.OFF, GpsNoise.fromTag(null))
    }

    @Test
    fun customValues_mapToCommuteAsBaseline() {
        assertNotEquals(Scene.CUSTOM, Scenes.detect(Scenes.valuesFor(Scene.CUSTOM)))
    }
}
