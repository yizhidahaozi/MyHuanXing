package com.noobexon.xposedfakelocation.data

import com.myhuanxing.app.data.QualityPreset
import com.myhuanxing.app.data.QualityPresets
import com.myhuanxing.app.data.QualityValues
import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifies that preset detection correctly identifies each preset and custom tweaks. */
class QualityPresetTest {

    @Test
    fun detects_eachPreset() {
        assertEquals(QualityPreset.ECO, QualityPresets.detect(QualityPresets.ECO))
        assertEquals(QualityPreset.BALANCED, QualityPresets.detect(QualityPresets.BALANCED))
        assertEquals(QualityPreset.REALISTIC, QualityPresets.detect(QualityPresets.REALISTIC))
    }

    @Test
    fun detects_customAfterManualTweak() {
        val tweaked = QualityPresets.BALANCED.copy(accuracy = 12f)
        assertEquals(QualityPreset.CUSTOM, QualityPresets.detect(tweaked))
    }

    @Test
    fun realistic_hasMoreSignalsThanBalanced() {
        val eco = QualityPresets.ECO
        val balanced = QualityPresets.BALANCED
        val realistic = QualityPresets.REALISTIC
        fun enabled(v: QualityValues) = listOf(
            v.useAccuracy, v.useVerticalAccuracy, v.useMeanSeaLevelAccuracy,
            v.useSpeedAccuracy, v.useRandomize
        ).count { it }
        assert(enabled(eco) == 0)
        assert(enabled(balanced) == 2)
        assert(enabled(realistic) > enabled(balanced))
    }

    @Test
    fun fromTag_fallsBackToCustom() {
        assertEquals(QualityPreset.REALISTIC, QualityPreset.fromTag("realistic"))
        assertEquals(QualityPreset.CUSTOM, QualityPreset.fromTag("garbage"))
        assertEquals(QualityPreset.CUSTOM, QualityPreset.fromTag(null))
    }
}
