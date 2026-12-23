package com.myhuanxing.app.data.backup

import com.myhuanxing.app.data.GpsNoise
import com.myhuanxing.app.data.model.MapRenderer
import com.myhuanxing.app.data.model.SettingsBackup
import com.myhuanxing.app.data.repository.PreferencesRepository

/**
 * Maps between [SettingsBackup] and the live [PreferencesRepository]. Serialization/validation is
 * delegated to [SettingsBackupCodec]; this class owns the write-back ("apply") policy, including
 * the remote-vs-local split.
 */
class SettingsBackupManager(
    private val repository: PreferencesRepository,
    private val codec: SettingsBackupCodec = SettingsBackupCodec(),
) {

    /** Serialises an already-built [backup] to JSON. */
    fun toJson(backup: SettingsBackup): String = codec.toJson(backup)

    /** Parses and validates [json]; see [SettingsBackupCodec.fromJson]. */
    fun parse(json: String): Result<SettingsBackup> = codec.fromJson(json)

    /**
     * Writes [backup] into the repository with **replace** semantics.
     *
     * Favorites, appearance, joystick settings, saved routes, the search and routing servers, and the map renderer and style URL
     * (local prefs) are always applied; a missing joystick, routes, search or routing server, map renderer or style URL section
     * leaves those untouched. Spoofing values (remote prefs) are applied only
     * when [canWriteRemote] is `true`; otherwise they are skipped so the caller can tell the user to re-import once the module is active.
     */
    suspend fun apply(backup: SettingsBackup, canWriteRemote: Boolean) {
        // Local parts — always safe to write.
        repository.replaceFavorites(backup.favorites)
        repository.saveThemeOption(backup.appearance.themeOption)
        repository.saveLanguageTag(backup.appearance.languageTag)
        backup.joystick?.let { repository.saveJoystickSettings(it.toSettings()) }
        backup.routes?.let { repository.replaceRoutes(it) }
        backup.geocodingServerUrl?.let { repository.saveGeocodingServerUrl(it) }
        backup.routingServerUrl?.let { repository.saveRoutingServerUrl(it) }
        backup.mapRenderer?.let { repository.saveMapRenderer(MapRenderer.fromTag(it)) }
        backup.mapStyleUrl?.let { repository.saveMapStyleUrl(it) }

        if (!canWriteRemote) return

        // One transaction for every hook-side value; see PreferencesRepository.applySpoofingBackup.
        repository.applySpoofingBackup(backup.spoofing)
    }
}
