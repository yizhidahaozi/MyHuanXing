package com.myhuanxing.app.manager.ui.map

import com.myhuanxing.app.data.AMAP_RASTER_TILE_URL
import com.myhuanxing.app.data.DEFAULT_MAP_SOURCE
import com.myhuanxing.app.data.MAP_SOURCE_AMAP
import com.myhuanxing.app.data.MAP_SOURCE_AUTO
import com.myhuanxing.app.data.MAP_SOURCE_OPENFREEMAP
import com.myhuanxing.app.data.OPENFREEMAP_DARK_STYLE_URL
import com.myhuanxing.app.data.OPENFREEMAP_LIGHT_STYLE_URL

/**
 * Resolves the MapLibre style to load.
 *
 * - A non-blank [customUrl] always wins (advanced users pointing at their own style).
 * - [MAP_SOURCE_OPENFREEMAP] → the global OpenFreeMap vector styles.
 * - [MAP_SOURCE_AMAP] → a key-free AMap (高德) raster source, so labels render in Chinese
 *   without needing a developer key or "science internet".
 * - [MAP_SOURCE_AUTO] → AMap when the device locale is Chinese, OpenFreeMap otherwise.
 *
 * The AMap endpoint returns raw raster tiles rather than a style.json, so it is exposed as a
 * tile source the host substitutes in place of a vector style (see MapLibreHost's AMap path).
 */
fun resolveStyleUrl(customUrl: String, dark: Boolean, mapSource: String = DEFAULT_MAP_SOURCE): String {
    if (customUrl.isNotBlank()) return customUrl
    val source = effectiveSource(mapSource)
    return if (source == MAP_SOURCE_AMAP) AMAP_RASTER_TILE_URL
    else if (dark) OPENFREEMAP_DARK_STYLE_URL
    else OPENFREEMAP_LIGHT_STYLE_URL
}

/** Auto-resolves AUTO: Chinese locale uses the Chinese AMap tiles (with 中文小区/POI), others OpenFreeMap. */
fun effectiveSource(source: String, localeIsChinese: Boolean): String = when (source) {
    MAP_SOURCE_AMAP -> MAP_SOURCE_AMAP
    MAP_SOURCE_OPENFREEMAP -> MAP_SOURCE_OPENFREEMAP
    MAP_SOURCE_AUTO -> if (localeIsChinese) MAP_SOURCE_AMAP else MAP_SOURCE_OPENFREEMAP
    else -> MAP_SOURCE_OPENFREEMAP
}

private fun effectiveSource(source: String): String =
    effectiveSource(source, java.util.Locale.getDefault().language.startsWith("zh"))
