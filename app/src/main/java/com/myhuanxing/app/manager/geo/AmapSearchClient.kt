package com.myhuanxing.app.manager.geo

import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.data.SEARCH_RESULT_LIMIT
import com.myhuanxing.app.data.SEARCH_TIMEOUT_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Builds the AMap input-tips (place suggestion) URL. The key is a user-supplied AMap Web-service
 * key; results are GCJ-02 and get converted to the current tile datum by the caller.
 */
fun buildAmapSearchUrl(key: String, query: String, near: LatLon?): String = buildString {
    append("https://restapi.amap.com/v3/assistant/inputtips?")
    append("key=").append(URLEncoder.encode(key, Charsets.UTF_8.name()))
    append("&keywords=").append(URLEncoder.encode(query, Charsets.UTF_8.name()))
    append("&offset=").append(SEARCH_RESULT_LIMIT)
    append("&output=json")
    // Bias toward the map centre when available: AMap accepts "lon,lat".
    near?.let { append("&location=").append(it.longitude).append(',').append(it.latitude) }
}

/** Parses AMap input-tips JSON into places. Coordinates are returned as-is (GCJ-02). */
object AmapSearchParser {
    fun parse(json: String): List<Place> {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: JsonParseException) {
            throw GeocodingException(GeocodingException.Kind.PARSE, e)
        }
        if (!root.isJsonObject) throw GeocodingException(GeocodingException.Kind.PARSE)
        val obj = root.asJsonObject
        if (obj.text("status") != "1") throw GeocodingException(GeocodingException.Kind.SERVER)
        val tips = obj.get("tips")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: throw GeocodingException(GeocodingException.Kind.PARSE)

        return tips.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val tip = el.asJsonObject
            val name = tip.text("name") ?: return@mapNotNull null
            val location = tip.text("location") ?: return@mapNotNull null
            val parts = location.split(',')
            if (parts.size != 2) return@mapNotNull null
            val lon = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            if (lon == 0.0 && lat == 0.0) return@mapNotNull null
            val subtitle = listOfNotNull(
                tip.text("province"), tip.text("city"), tip.text("district"), tip.text("adname")
            ).distinct().joinToString(" ").trim()
            Place(name, subtitle, lat, lon)
        }
    }

    private fun com.google.gson.JsonObject.text(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString?.trim()?.ifEmpty { null }
}

/**
 * Forward address search backed by AMap's input-tips Web service. Only active when a non-empty
 * user key is provided AND the locale is Chinese; all other cases return an empty list so a
 * composite client falls back to Photon. AMap returns GCJ-02, which is converted to the current
 * tile datum so the picked point lines up with whichever basemap is displayed.
 */
class AmapSearchClient(
    private val apiKey: () -> String,
    private val userAgent: String,
    private val chineseLocale: () -> Boolean,
    private val tileDatum: () -> CoordinateSystem,
) : GeocodingClient {
    override suspend fun search(query: String, near: LatLon?): List<Place> {
        val key = apiKey().trim()
        if (key.isEmpty() || !chineseLocale()) return emptyList()
        val places = fetch(buildAmapSearchUrl(key, query, near))
        val datum = tileDatum()
        if (datum == CoordinateSystem.GCJ02) return places
        // AMap returns GCJ-02; convert each result to the basemap's datum.
        return places.map { place ->
            val (lat, lon) = CoordinateTransform.convert(
                place.latitude, place.longitude, CoordinateSystem.GCJ02, datum,
            )
            place.copy(latitude = lat, longitude = lon)
        }
    }

    private suspend fun fetch(url: String): List<Place> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as? HttpURLConnection
                ?: throw GeocodingException(GeocodingException.Kind.NETWORK)
            connection.requestMethod = "GET"
            connection.connectTimeout = SEARCH_TIMEOUT_MS
            connection.readTimeout = SEARCH_TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) throw GeocodingException(GeocodingException.Kind.SERVER)
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            AmapSearchParser.parse(body)
        } catch (e: IOException) {
            throw GeocodingException(GeocodingException.Kind.NETWORK, e)
        } catch (e: IllegalArgumentException) {
            throw GeocodingException(GeocodingException.Kind.NETWORK, e)
        } catch (e: SecurityException) {
            throw GeocodingException(GeocodingException.Kind.NETWORK, e)
        } finally {
            connection?.disconnect()
        }
    }
}

/**
 * Search client that tries AMap first (when configured and in Chinese locale), then falls back
 * to Photon. Empty AMap results or an AMap error both fall through to the fallback.
 */
class AmapFirstSearchClient(
    private val amap: GeocodingClient,
    private val fallback: GeocodingClient,
    private val reverseClient: GeocodingClient = fallback,
) : GeocodingClient {
    override suspend fun search(query: String, near: LatLon?): List<Place> = try {
        amap.search(query, near).ifEmpty { fallback.search(query, near) }
    } catch (e: GeocodingException) {
        fallback.search(query, near)
    }

    override suspend fun reverse(at: LatLon): Place? = reverseClient.reverse(at)
}
