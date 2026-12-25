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
     * Favorites, appearance, joystick settings, saved routes, the search and routing servers, the
     * map renderer, style URL, map source and runtime mode (local prefs) are always applied; a
     * missing joystick, routes, search or routing server, map renderer, style URL, map source or
     * runtime mode section leaves that field untouched. Spoofing values and the coordinate system
     * (remote prefs) are applied only when [canWriteRemote] is `true`; in Developer mode the
     * repository writes to its local remote-mirror, so the caller passes `true` there too.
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
        backup.mapSource?.let { repository.saveMapSource(it) }
        backup.runtimeMode?.let { repository.saveRuntimeMode(it) }

        if (!canWriteRemote) return

        // One transaction for every hook-side value; see PreferencesRepository.applySpoofingBackup.
        repository.applySpoofingBackup(backup.spoofing)
        backup.coordinateSystem?.let { repository.saveCoordinateSystem(it) }
    }
}
