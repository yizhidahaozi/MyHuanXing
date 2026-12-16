package com.myhuanxing.app.manager.geo

import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.data.EncodedPolyline

/**
 * Adapts a WGS-84 routing service (OSRM, built on OpenStreetMap) to the datum of the map the user
 * picked route points on. AMap tiles are GCJ-02: sending those coordinates to OSRM as if they were
 * WGS-84 snaps the route onto roads ~500 m away, and drawing the WGS-84 polyline back on AMap
 * offsets it again ("the route jumps onto the wrong road"). This wrapper converts the request
 * into WGS-84 and the returned geometry back into the tile datum. For WGS-84 tiles it is a no-op.
 */
class DatumAwareRoutingClient(
    private val delegate: RoutingClient,
    private val tileDatum: () -> CoordinateSystem,
) : RoutingClient {
    override suspend fun route(request: RoadRequest): RoadGeometry {
        val datum = tileDatum()
        if (datum == CoordinateSystem.WGS84) return delegate.route(request)

        val (fromLat, fromLon) = CoordinateTransform.convert(
            request.fromLatitude, request.fromLongitude, datum, CoordinateSystem.WGS84,
        )
        val (toLat, toLon) = CoordinateTransform.convert(
            request.toLatitude, request.toLongitude, datum, CoordinateSystem.WGS84,
        )
        val geometry = delegate.route(
            request.copy(
                fromLatitude = fromLat, fromLongitude = fromLon,
                toLatitude = toLat, toLongitude = toLon,
            ),
        )
        val points = EncodedPolyline.decode(geometry.polyline) ?: return geometry
        val converted = points.map { (lat, lon) ->
            val (cLat, cLon) = CoordinateTransform.convert(lat, lon, CoordinateSystem.WGS84, datum)
            cLat to cLon
        }
        return geometry.copy(polyline = EncodedPolyline.encode(converted))
    }
}
