package com.myhuanxing.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopeProfilesTest {

    @Test
    fun blankJsonIsAnEmptyMap() {
        assertTrue(ScopeProfiles.parse(null).isEmpty())
        assertTrue(ScopeProfiles.parse("").isEmpty())
        assertTrue(ScopeProfiles.parse("  ").isEmpty())
    }

    @Test
    fun malformedJsonIsSafe() {
        assertTrue(ScopeProfiles.parse("not json").isEmpty())
        assertTrue(ScopeProfiles.parse("[]").isEmpty())
    }

    @Test
    fun encodeThenParsePreservesOverrides() {
        val original = mapOf(
            "com.example.maps" to ScopeProfile(coordinateSystem = "GCJ02", useRandomize = true, gpsNoise = GpsNoise.LOW.tag),
            "com.example.other" to ScopeProfile(coordinateSystem = "BD09", randomizeRadius = 25.0),
        )
        val parsed = ScopeProfiles.parse(ScopeProfiles.encode(original))
        assertEquals(2, parsed.size)
        assertEquals("GCJ02", parsed["com.example.maps"]?.coordinateSystem)
        assertEquals(true, parsed["com.example.maps"]?.useRandomize)
        assertEquals(GpsNoise.LOW.tag, parsed["com.example.maps"]?.gpsNoise)
        assertEquals(25.0, parsed["com.example.other"]?.randomizeRadius ?: 0.0, 0.0)
    }

    @Test
    fun blankPackageKeysAreFilteredOut() {
        val parsed = ScopeProfiles.parse("""{"": {"coordinateSystem": "BD09"}}""")
        assertTrue(parsed.isEmpty())
    }

    @Test
    fun perAppCoordinateOverridesGlobal() {
        val profiles = mapOf("com.example.maps" to ScopeProfile(coordinateSystem = "BD09"))
        assertEquals(
            "BD09",
            ScopeProfiles.coordinateSystemFor(profiles, "com.example.maps", "WGS84"),
        )
        assertEquals(
            "WGS84",
            ScopeProfiles.coordinateSystemFor(profiles, "com.example.other", "WGS84"),
        )
        assertEquals(
            "WGS84",
            ScopeProfiles.coordinateSystemFor(profiles, null, "WGS84"),
        )
    }

    @Test
    fun nullProfileFieldsFollowGlobal() {
        val profiles = mapOf("com.example.maps" to ScopeProfile())
        assertEquals(
            "GCJ02",
            ScopeProfiles.coordinateSystemFor(profiles, "com.example.maps", "GCJ02"),
        )
        assertEquals(
            true,
            ScopeProfiles.useRandomizeFor(profiles, "com.example.maps", true),
        )
        assertEquals(
            50.0,
            ScopeProfiles.randomizeRadiusFor(profiles, "com.example.maps", 50.0),
            0.0,
        )
    }

    @Test
    fun perAppGpsNoiseOverridesGlobal() {
        val profiles = mapOf("com.example.maps" to ScopeProfile(gpsNoise = GpsNoise.HIGH.tag))
        assertEquals(
            GpsNoise.HIGH.tag,
            ScopeProfiles.gpsNoiseFor(profiles, "com.example.maps", GpsNoise.OFF.tag),
        )
        assertEquals(
            GpsNoise.OFF.tag,
            ScopeProfiles.gpsNoiseFor(profiles, "com.example.other", GpsNoise.OFF.tag),
        )
        assertEquals(
            GpsNoise.OFF.tag,
            ScopeProfiles.gpsNoiseFor(profiles, null, GpsNoise.OFF.tag),
        )
    }

    @Test
    fun explicitFalseDoesNotFallBackToGlobalTrue() {
        val profiles = mapOf("com.example.maps" to ScopeProfile(useRandomize = false))
        assertEquals(
            false,
            ScopeProfiles.useRandomizeFor(profiles, "com.example.maps", true),
        )
    }
}
