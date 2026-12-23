package com.myhuanxing.app.manager.ui.map

import com.myhuanxing.app.data.DEFAULT_MAP_ZOOM
import com.myhuanxing.app.manager.geo.LatLon
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InitialCameraTest {
    private val marker = LatLon(1.0, 2.0)
    private val device = LatLon(3.0, 4.0)

    @Test
    fun savedMarkerWins() = runTest {
        var asked = false
        val camera = resolveInitialCamera(marker, savedZoom = 19.0, lastKnown = { asked = true; device }, liveFix = { device })
        assertEquals(InitialCamera(marker, 19.0, InitialCameraSource.MARKER), camera)
        assertEquals(false, asked)
    }

    @Test
    fun zoomedOutSavedZoomIsRaisedToStreetLevel() = runTest {
        val fromMarker = resolveInitialCamera(marker, savedZoom = 11.0, lastKnown = { device }, liveFix = { device })
        assertEquals(InitialCamera(marker, DEFAULT_MAP_ZOOM, InitialCameraSource.MARKER), fromMarker)

        val fromDevice = resolveInitialCamera(null, savedZoom = 12.0, lastKnown = { device }, liveFix = { device })
        assertEquals(InitialCamera(device, DEFAULT_MAP_ZOOM, InitialCameraSource.LAST_KNOWN), fromDevice)
    }

    @Test
    fun lastKnownLocationComesNext() = runTest {
        val camera = resolveInitialCamera(null, savedZoom = null, lastKnown = { device }, liveFix = { null })
        assertEquals(InitialCamera(device, DEFAULT_MAP_ZOOM, InitialCameraSource.LAST_KNOWN), camera)
    }

    @Test
    fun liveFixIsPolled() = runTest {
        var polls = 0
        val camera = resolveInitialCamera(
            null, savedZoom = 19.0, lastKnown = { null },
            liveFix = { polls++; if (polls == 3) device else null },
            attempts = 5, delayMs = 100,
        )
        assertEquals(InitialCamera(device, 19.0, InitialCameraSource.LIVE_FIX), camera)
        assertEquals(200L, currentTime)
    }

    @Test
    fun worldViewWhenNothingIsFound() = runTest {
        val camera = resolveInitialCamera(null, savedZoom = 12.0, lastKnown = { null }, liveFix = { null }, attempts = 5, delayMs = 100)
        // The fallback is region-aware (China city view vs world view), so only assert the source
        // and that it is a zoomed-out fallback, not the exact target.
        assertEquals(InitialCameraSource.WORLD, camera.source)
        assertTrue(camera.zoom < 12.0)
        assertEquals(500L, currentTime)
    }

    @Test
    fun sourcesKnowHowTheyAreApplied() {
        assertEquals(listOf(false, true, true, false), InitialCameraSource.entries.map { it.isDeviceLocation })
        assertEquals(listOf(true, false, true, false), InitialCameraSource.entries.map { it.animates })
    }
}
