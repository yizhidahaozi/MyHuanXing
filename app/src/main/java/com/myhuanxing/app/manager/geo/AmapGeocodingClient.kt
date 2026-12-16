package com.myhuanxing.app.manager.geo

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.data.SEARCH_TIMEOUT_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** AMap's public web regeo endpoint for a GCJ-02 coordinate (no API key required). */
fun buildAmapRegeoUrl(at: LatLon): String =
    "https://www.amap.com/service/regeo?longitude=${at.longitude}&latitude=${at.latitude}"

/**
 * Turns AMap's regeo JSON into the nearest *named* place.
 *
 * AMap returns a `pos` such as:
 *   "在向阳家园附近, 在德惠路旁边, 靠近向阳南大街--德惠路路口"
 * The first "在<name>附近" clause is the community / landmark the user actually sees on the map,
 * unlike Photon (OSM), which barely covers Chinese residential communities and falls back to a
 * street name or an English POI. Returns `null` for any unusable response so callers can fall back.
 */
object AmapReverseParser {
    private val NEARBY = Regex("^在(.+?)(附近|旁边|里|内)$")

    fun parse(json: String): Place? {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: JsonParseException) {
            return null
        }
        if (!root.isJsonObject) return null
        val obj = root.asJsonObject
        if (obj.text("status") != "1") return null
        val data = obj.obj("data") ?: return null

        val name = data.text("pos")
            ?.split(",")
            ?.map { it.trim() }
            ?.mapNotNull { NEARBY.matchEntire(it)?.groupValues?.get(1)?.takeIf(String::isNotBlank) }
            ?.firstOrNull()
            ?: return null

        // "河北省,保定市,竞秀区" -> "保定市" (the city, for a compact subtitle).
        // Fall back to the first part when the description has fewer segments.
        val descParts = data.text("desc")
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val city = descParts.getOrNull(1) ?: descParts.firstOrNull().orEmpty()

        return Place(name, city, 0.0, 0.0)
    }

    private fun JsonObject.obj(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.text(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString?.trim()?.ifEmpty { null }
}

/**
 * Reverse geocoding backed by AMap's public web endpoint. Enabled only under a Chinese locale,
 * where it returns far more accurate community names than OSM/Photon. The incoming coordinate is
 * in the current tile datum; it is converted to GCJ-02 (what AMap regeo expects) when the tiles
 * are WGS-84 (OpenFreeMap). Any failure returns `null` so a composite client can fall back.
 */
class AmapGeocodingClient(
    private val userAgent: String,
    private val chineseLocale: () -> Boolean,
    private val tileDatum: () -> CoordinateSystem,
) : GeocodingClient {
    // Text search stays on Photon; this client only improves reverse lookups.
    override suspend fun search(query: String, near: LatLon?): List<Place> = emptyList()

    override suspend fun reverse(at: LatLon): Place? {
        if (!chineseLocale()) return null
        val (lat, lon) = CoordinateTransform.convert(
            at.latitude, at.longitude, tileDatum(), CoordinateSystem.GCJ02,
        )
        return fetch(buildAmapRegeoUrl(LatLon(lat, lon)))?.copy(latitude = at.latitude, longitude = at.longitude)
    }

    private suspend fun fetch(url: String): Place? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as? HttpURLConnection ?: return@withContext null
            connection.requestMethod = "GET"
            connection.connectTimeout = SEARCH_TIMEOUT_MS
            connection.readTimeout = SEARCH_TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return@withContext null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            AmapReverseParser.parse(body)
        } catch (e: IOException) {
            null
        } catch (e: JsonParseException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: SecurityException) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}

/**
 * Delegates text search to [fallback] and tries [primary] first for reverse lookups, falling back
 * to [fallback] when the primary has no answer (non-Chinese locale, network error, no POI nearby).
 */
class CompositeGeocodingClient(
    private val primary: GeocodingClient,
    private val fallback: GeocodingClient,
) : GeocodingClient {
    override suspend fun search(query: String, near: LatLon?): List<Place> = fallback.search(query, near)

    override suspend fun reverse(at: LatLon): Place? = primary.reverse(at) ?: fallback.reverse(at)
}
