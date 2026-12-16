package com.myhuanxing.app.manager.ui.map

import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.manager.geo.LatLon

/**
 * Device GPS fixes are WGS-84, but the displayed tiles may not be:
 * AMap (高德) raster tiles are GCJ-02. Feeding a raw WGS-84 fix to a GCJ-02 map
 * shifts the blue dot and the initial camera by roughly 500 m. Convert the fix
 * into the tile's datum before drawing or panning.
 */
internal fun LatLon.toTileDatum(isAmap: Boolean): LatLon {
    if (!isAmap) return this
    val (lat, lon) = CoordinateTransform.convert(
        latitude, longitude, CoordinateSystem.WGS84, CoordinateSystem.GCJ02
    )
    return LatLon(lat, lon)
}
