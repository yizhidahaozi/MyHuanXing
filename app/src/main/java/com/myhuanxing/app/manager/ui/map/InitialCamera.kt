package com.myhuanxing.app.manager.ui.map

import com.myhuanxing.app.data.DEFAULT_MAP_ZOOM
import com.myhuanxing.app.data.LOCATION_DETECTION_DELAY_MS
import com.myhuanxing.app.data.LOCATION_DETECTION_MAX_ATTEMPTS
import com.myhuanxing.app.data.WORLD_MAP_ZOOM
import com.myhuanxing.app.manager.geo.LatLon
import kotlinx.coroutines.delay

/** Where the first camera position came from. */
enum class InitialCameraSource {
    MARKER,
    LAST_KNOWN,
    LIVE_FIX,
    WORLD;

    /** Whether the target is the device's real location. */
    val isDeviceLocation: Boolean get() = this == LAST_KNOWN || this == LIVE_FIX

    /** Whether the map animates to the target instead of jumping. */
    val animates: Boolean get() = this == MARKER || this == LIVE_FIX
}

/** The first camera position; [zoom] is in osmdroid units. */
data class InitialCamera(val target: LatLon, val zoom: Double, val source: InitialCameraSource)

/**
 * Picks the first camera position: the saved [marker], else the device's [lastKnown] location,
 * else a fix from [liveFix] polled [attempts] times [delayMs] apart, else the world view.
 * [savedZoom] (or [DEFAULT_MAP_ZOOM]) applies to all but the world view.
 */
suspend fun resolveInitialCamera(
    marker: LatLon?,
    savedZoom: Double?,
    lastKnown: suspend () -> LatLon?,
    liveFix: () -> LatLon?,
    attempts: Int = LOCATION_DETECTION_MAX_ATTEMPTS,
    delayMs: Long = LOCATION_DETECTION_DELAY_MS,
): InitialCamera {
    // Never open at a zoomed-out (city/province) level: keep the saved zoom only when it is
    // already at least street level, otherwise fall back to the street-level default.
    val zoom = (savedZoom ?: DEFAULT_MAP_ZOOM).coerceAtLeast(DEFAULT_MAP_ZOOM)
    if (marker != null) return InitialCamera(marker, zoom, InitialCameraSource.MARKER)
    lastKnown()?.let { return InitialCamera(it, zoom, InitialCameraSource.LAST_KNOWN) }
    repeat(attempts) {
        liveFix()?.let { return InitialCamera(it, zoom, InitialCameraSource.LIVE_FIX) }
        delay(delayMs)
    }
    // No location available: fall back to a region-appropriate default instead of the whole world.
    return fallbackCamera()
}

/** City-level fallback: Beijing for Chinese locales, else the world view. */
private fun fallbackCamera(): InitialCamera {
    val chinese = java.util.Locale.getDefault().language.startsWith("zh")
    return if (chinese) {
        InitialCamera(LatLon(39.9042, 116.4074), CHINA_FALLBACK_ZOOM, InitialCameraSource.WORLD)
    } else {
        InitialCamera(LatLon(0.0, 0.0), WORLD_MAP_ZOOM, InitialCameraSource.WORLD)
    }
}

private const val CHINA_FALLBACK_ZOOM = 5.0
