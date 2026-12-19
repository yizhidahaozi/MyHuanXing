package com.myhuanxing.app.data

/**
 * A one-tap bundle of the optional "location quality" fields that are written into every
 * spoofed [android.location.Location]. These fields do not change the coordinate itself;
 * they change how plausible the injected fix looks to an app that inspects accuracy,
 * altitude or motion metadata.
 *
 * The three presets trade realism against compatibility:
 * - [ECO] injects latitude/longitude only (all metadata switches off). Maximum compatibility.
 * - [BALANCED] reports a modest horizontal + vertical accuracy, which avoids the classic
 *   "altitude 0 / vertical accuracy -1" mock signature without forcing a fixed altitude.
 * - [REALISTIC] additionally reports mean-sea-level and speed accuracy plus a small natural
 *   jitter around the picked point, closest to a real GNSS fix.
 *
 * [CUSTOM] means the user has tuned individual fields after applying a preset.
 */
enum class QualityPreset(val tag: String) {
    ECO("eco"),
    BALANCED("balanced"),
    REALISTIC("realistic"),
    CUSTOM("custom");

    companion object {
        fun fromTag(tag: String?): QualityPreset = entries.firstOrNull { it.tag == tag } ?: CUSTOM
    }
}

/** Plain snapshot of every field a [QualityPreset] controls. */
data class QualityValues(
    val useAccuracy: Boolean = false,
    val accuracy: Float = 0f,
    val useVerticalAccuracy: Boolean = false,
    val verticalAccuracy: Float = 0f,
    val useMeanSeaLevelAccuracy: Boolean = false,
    val meanSeaLevelAccuracy: Float = 0f,
    val useSpeedAccuracy: Boolean = false,
    val speedAccuracy: Float = 0f,
    val useRandomize: Boolean = false,
    val randomizeRadius: Float = 0f,
)

object QualityPresets {
    val ECO = QualityValues()

    val BALANCED = QualityValues(
        useAccuracy = true, accuracy = 8f,
        useVerticalAccuracy = true, verticalAccuracy = 5f,
    )

    val REALISTIC = QualityValues(
        useAccuracy = true, accuracy = 3f,
        useVerticalAccuracy = true, verticalAccuracy = 4f,
        useMeanSeaLevelAccuracy = true, meanSeaLevelAccuracy = 4f,
        useSpeedAccuracy = true, speedAccuracy = 0.5f,
        useRandomize = true, randomizeRadius = 1.5f,
    )

    fun valuesFor(preset: QualityPreset): QualityValues = when (preset) {
        QualityPreset.ECO -> ECO
        QualityPreset.BALANCED -> BALANCED
        QualityPreset.REALISTIC -> REALISTIC
        QualityPreset.CUSTOM -> ECO
    }

    /** Returns the preset whose values exactly match [v], or [QualityPreset.CUSTOM]. */
    fun detect(v: QualityValues): QualityPreset = when (v) {
        ECO -> QualityPreset.ECO
        BALANCED -> QualityPreset.BALANCED
        REALISTIC -> QualityPreset.REALISTIC
        else -> QualityPreset.CUSTOM
    }
}
