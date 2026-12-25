package com.myhuanxing.app.data.backup

import com.google.gson.Gson
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.MODE_XPOSED_HOOK
import com.myhuanxing.app.data.model.MapRenderer
import com.myhuanxing.app.data.model.MapSource
import com.myhuanxing.app.data.model.RouteJson
import com.myhuanxing.app.data.model.SETTINGS_BACKUP_VERSION
import com.myhuanxing.app.data.model.SettingsBackup
import com.myhuanxing.app.data.model.SpoofingBackup
import com.myhuanxing.app.data.model.isValid
import com.myhuanxing.app.data.model.sanitizeRoadPaths
import com.myhuanxing.app.data.model.withSanitizedLabels
import com.myhuanxing.app.data.normalizeMapStyleUrl
import com.myhuanxing.app.data.normalizeRoutingServerUrl
import com.myhuanxing.app.data.normalizeServerUrl

/** Thrown (wrapped in [Result]) when a settings file cannot be parsed or is unsupported. */
class SettingsBackupException(message: String) : Exception(message)

/**
 * Pure-Kotlin JSON (de)serialization and validation for [SettingsBackup]. Holds no Android
 * dependencies so it can be unit-tested directly.
 */
class SettingsBackupCodec(
    private val gson: Gson = RouteJson.gson
) {

    private companion object {
        /** Package name shape accepted into the LSPosed target list. */
        val PACKAGE_NAME_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

        // Import caps so a hand-edited or malicious backup cannot create an unbounded state
        // that is then written into remote preferences and walked by hooks.
        const val MAX_TARGET_APPS = 500
        const val MAX_FAVORITES = 1_000
        const val MAX_ROUTES = 500
    }

    private fun sanitizeTargetApps(apps: List<String>?): List<String> =
        apps.orEmpty()
            .asSequence()
            .map { it.trim() }
            .filter { PACKAGE_NAME_REGEX.matches(it) }
            .distinct()
            .take(MAX_TARGET_APPS)
            .toList()

    fun toJson(backup: SettingsBackup): String = gson.toJson(backup)

    /**
     * Parses [json] into a [SettingsBackup]. Returns [Result.failure] with a
     * [SettingsBackupException] for malformed input, a missing root object, or an unsupported
     * [SettingsBackup.version]. Favorites with a blank name or non-finite coordinates are dropped
     * rather than failing the whole import.
     */
    fun fromJson(json: String): Result<SettingsBackup> = runCatching {
        val parsed = gson.fromJson(json, SettingsBackup::class.java)
            ?: throw SettingsBackupException("Empty or non-object settings file")
        if (parsed.version != SETTINGS_BACKUP_VERSION) {
            throw SettingsBackupException("Unsupported settings version: ${parsed.version}")
        }
        // Gson bypasses Kotlin non-null guarantees via Unsafe; these sections may actually be null.
        @Suppress("SENSELESS_COMPARISON")
        val spoofing = parsed.spoofing
        val hasMissingSections = spoofing == null || parsed.appearance == null
        if (hasMissingSections) {
            throw SettingsBackupException("Settings file is missing required sections")
        }
        val favorites = (parsed.favorites ?: emptyList()).filter { fav ->
            // Gson may leave name null even though Kotlin types say non-null (missing JSON field).
            @Suppress("SENSELESS_COMPARISON")
            val nameOk = fav.name != null && fav.name.isNotBlank()
            nameOk &&
                fav.latitude.isFinite() &&
                fav.longitude.isFinite()
        }.take(MAX_FAVORITES)
        @Suppress("SENSELESS_COMPARISON")
        val routes = parsed.routes?.filter { it != null && it.isValid() }
            ?.map { it.withSanitizedLabels().sanitizeRoadPaths() }
            ?.take(MAX_ROUTES)
        val safeSpoofing: SpoofingBackup = spoofing!!.copy(
            targetApps = sanitizeTargetApps(spoofing.targetApps),
        )
        val validRuntimeModes = setOf(MODE_XPOSED_HOOK, MODE_SYSTEM_HOOK, MODE_MOCK_PROVIDER)
        val validCoordinateTags = CoordinateSystem.entries.map { it.tag }.toSet()
        val validMapSources = MapSource.entries.map { it.tag }.toSet()
        parsed.copy(
            spoofing = safeSpoofing,
            favorites = favorites,
            joystick = parsed.joystick?.takeIf { it.isValid() },
            routes = routes,
            geocodingServerUrl = normalizeServerUrl(parsed.geocodingServerUrl),
            routingServerUrl = normalizeRoutingServerUrl(parsed.routingServerUrl),
            mapRenderer = parsed.mapRenderer?.takeIf { tag -> MapRenderer.entries.any { it.tag == tag } },
            mapStyleUrl = normalizeMapStyleUrl(parsed.mapStyleUrl),
            runtimeMode = parsed.runtimeMode?.trim()?.takeIf { it in validRuntimeModes },
            coordinateSystem = parsed.coordinateSystem?.trim()?.takeIf { it in validCoordinateTags },
            mapSource = parsed.mapSource?.trim()?.takeIf { it in validMapSources },
        )
    }
}
