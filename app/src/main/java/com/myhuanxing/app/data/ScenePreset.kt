package com.myhuanxing.app.data

import com.myhuanxing.app.data.model.JoystickMode
import com.myhuanxing.app.data.model.JoystickPreset

/**
 * A scene preset is a one-tap bundle of the settings that most often change together for a
 * particular use case: the working mode, coordinate policy, location-realism preset and the
 * joystick's feel. It never moves the marker or starts spoofing — it only prepares the app so
 * switching scenarios does not require visiting four separate settings pages.
 *
 * Every value written here is local/on-device. Applying a scene is equivalent to changing each
 * setting by hand, and subsequent manual edits simply make the active scene read as [CUSTOM].
 */
enum class Scene(val tag: String) {
    COMMUTE("commute"),
    OUTDOOR("outdoor"),
    DRIVING("driving"),
    COMPATIBILITY("compatibility"),
    CUSTOM("custom");

    companion object {
        fun fromTag(tag: String?): Scene = entries.firstOrNull { it.tag == tag } ?: CUSTOM
    }
}

/** Concrete values a [Scene] applies. Kept as plain data so it is trivially unit-testable. */
data class SceneValues(
    val runtimeMode: String,
    val coordinateTag: String,
    val quality: QualityPreset,
    val joystickMode: JoystickMode,
    val joystickPreset: JoystickPreset,
    val hideFakeToast: Boolean,
    val gpsNoise: GpsNoise = GpsNoise.OFF,
)

object Scenes {
    /** Maximum-compatibility daily setup: hook mode, balanced metadata, gentle walking motion. */
    val COMMUTE = SceneValues(
        runtimeMode = MODE_XPOSED_HOOK,
        coordinateTag = COORDINATE_SYSTEM_AUTO,
        quality = QualityPreset.BALANCED,
        joystickMode = JoystickMode.DYNAMIC,
        joystickPreset = JoystickPreset.WALK,
        hideFakeToast = true,
    )

    /** Fitness / route walking: realistic metadata with a steady running cadence. */
    val OUTDOOR = SceneValues(
        runtimeMode = MODE_XPOSED_HOOK,
        coordinateTag = COORDINATE_SYSTEM_AUTO,
        quality = QualityPreset.REALISTIC,
        joystickMode = JoystickMode.CONSTANT,
        joystickPreset = JoystickPreset.RUN,
        hideFakeToast = true,
        gpsNoise = GpsNoise.LOW,
    )

    /** Map navigation: realistic metadata with a driving-speed constant motion. */
    val DRIVING = SceneValues(
        runtimeMode = MODE_XPOSED_HOOK,
        coordinateTag = COORDINATE_SYSTEM_AUTO,
        quality = QualityPreset.REALISTIC,
        joystickMode = JoystickMode.CONSTANT,
        joystickPreset = JoystickPreset.DRIVE,
        hideFakeToast = true,
        gpsNoise = GpsNoise.LOW,
    )

    /** No LSPosed needed: developer/ROOT test provider, minimal metadata, widest app support. */
    val COMPATIBILITY = SceneValues(
        runtimeMode = MODE_MOCK_PROVIDER,
        coordinateTag = COORDINATE_SYSTEM_AUTO,
        quality = QualityPreset.ECO,
        joystickMode = JoystickMode.DYNAMIC,
        joystickPreset = JoystickPreset.WALK,
        hideFakeToast = false,
    )

    val ALL: List<Pair<Scene, SceneValues>> = listOf(
        Scene.COMMUTE to COMMUTE,
        Scene.OUTDOOR to OUTDOOR,
        Scene.DRIVING to DRIVING,
        Scene.COMPATIBILITY to COMPATIBILITY,
    )

    fun valuesFor(scene: Scene): SceneValues = when (scene) {
        Scene.COMMUTE -> COMMUTE
        Scene.OUTDOOR -> OUTDOOR
        Scene.DRIVING -> DRIVING
        Scene.COMPATIBILITY -> COMPATIBILITY
        Scene.CUSTOM -> COMMUTE
    }

    /**
     * Returns the scene whose complete value set matches [current], or [Scene.CUSTOM] when the
     * user has tuned anything individually.
     */
    fun detect(current: SceneValues): Scene = ALL.firstOrNull { (_, v) -> v == current }?.first ?: Scene.CUSTOM
}
