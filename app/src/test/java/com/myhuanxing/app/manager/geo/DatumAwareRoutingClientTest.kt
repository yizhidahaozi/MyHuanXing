package com.myhuanxing.app.manager.geo

import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.data.EncodedPolyline
import com.myhuanxing.app.data.model.RoadProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatumAwareRoutingClientTest {
    private fun request(lat: Double, lon: Double) = RoadRequest(
        key = "k", profile = RoadProfile.CAR,
        fromLatitude = lat, fromLongitude = lon, toLatitude = lat + 0.01, toLongitude = lon + 0.01,
    )

    @Test
    fun wgs84TilesPassThroughUnchanged() = runBlocking {
        var seen: RoadRequest? = null
        val delegate = object : RoutingClient {
            override suspend fun route(request: RoadRequest): RoadGeometry {
                seen = request
                return RoadGeometry(EncodedPolyline.encode(listOf(39.9 to 116.4)), 100.0)
            }
        }
        val client = DatumAwareRoutingClient(delegate) { CoordinateSystem.WGS84 }
        val req = request(39.9, 116.4)
        val result = client.route(req)
        assertEquals(req, seen)
        assertEquals(39.9 to 116.4, EncodedPolyline.decode(result.polyline)!!.single())
    }

    @Test
    fun gcj02TilesConvertRequestToWgs84AndPolylineBack() = runBlocking {
        var seen: RoadRequest? = null
        val delegate = object : RoutingClient {
            override suspend fun route(request: RoadRequest): RoadGeometry {
                seen = request
                // OSRM returns a polyline in WGS-84.
                return RoadGeometry(EncodedPolyline.encode(listOf(39.9 to 116.4)), 100.0)
            }
        }
        val client = DatumAwareRoutingClient(delegate) { CoordinateSystem.GCJ02 }
        val req = request(39.9, 116.4) // picked on AMap tiles -> GCJ-02
        val result = client.route(req)

        // The request sent to OSRM must be WGS-84, not the GCJ-02 we received.
        val expectedWgs = CoordinateTransform.convert(39.9, 116.4, CoordinateSystem.GCJ02, CoordinateSystem.WGS84)
        assertEquals(expectedWgs.first, seen!!.fromLatitude, 1e-9)
        assertEquals(expectedWgs.second, seen!!.fromLongitude, 1e-9)

        // The returned WGS-84 polyline must be converted back to GCJ-02 for drawing on AMap.
        val expectedTile = CoordinateTransform.convert(39.9, 116.4, CoordinateSystem.WGS84, CoordinateSystem.GCJ02)
        val drawn = EncodedPolyline.decode(result.polyline)!!.single()
        assertEquals(expectedTile.first, drawn.first, 1e-6)
        assertEquals(expectedTile.second, drawn.second, 1e-6)
        assertTrue(drawn.first != 39.9)
    }
}
