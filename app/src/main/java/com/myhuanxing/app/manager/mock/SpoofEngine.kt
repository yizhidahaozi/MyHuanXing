package com.myhuanxing.app.manager.mock

import android.content.Context
import com.myhuanxing.app.R
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_ROOT
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.MODE_XPOSED_HOOK
import com.myhuanxing.app.data.repository.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Single entry point for starting/stopping location spoofing across all four runtime modes.
 *
 * There are two injection paths:
 * - Hook modes ([MODE_XPOSED_HOOK], [MODE_SYSTEM_HOOK]) run inside LSPosed. The manager only
 *   flips the shared `isPlaying` preference that the module reads in the target process.
 * - Test-provider modes ([MODE_MOCK_PROVIDER], [MODE_ROOT]) run in the manager process through
 *   [MockProviderEngine]. ROOT mode additionally grants the mock-location app-op via su.
 *
 * Every caller (map Start button, quick-settings tile, app restore, mode switch) goes through
 * here so that state cannot drift between `isPlaying` and the in-memory test-provider engine.
 */
object SpoofEngine {

    /** Result of a start request. [error] is null on success. */
    data class Result(val error: String?)

    private val isTestProviderMode: (String) -> Boolean =
        { mode -> mode == MODE_MOCK_PROVIDER || mode == MODE_ROOT }

    /**
     * Starts spoofing for [mode] at [latitude]/[longitude].
     *
     * Returns a human-readable error on failure (e.g. missing root or mock app-op), or null on
     * success. Callers should persist [com.myhuanxing.app.data.KEY_IS_PLAYING] only on success.
     */
    suspend fun start(
        context: Context,
        mode: String,
        latitude: Double,
        longitude: Double,
        repo: PreferencesRepository,
    ): Result = withContext(Dispatchers.IO) {
        if (!isTestProviderMode(mode)) {
            // Hook modes: the module reads isPlaying from remote prefs; nothing to run here.
            return@withContext Result(null)
        }

        if (mode == MODE_ROOT) {
            // Never pretend ROOT mode works on a non-rooted device. The UI also disables the
            // option, but tile / broadcast / restore paths must stay safe on their own.
            if (!RootModeHelper.hasRoot()) {
                return@withContext Result(context.getString(R.string.spoof_root_required))
            }
            val grantError = RootModeHelper.grantMockLocationAppOp(context.packageName)
            if (grantError != null) {
                return@withContext Result(context.getString(R.string.spoof_root_grant_failed, grantError))
            }
        }

        val config = MockProviderEngine.Config(
            latitude = latitude,
            longitude = longitude,
            accuracy = if (repo.getUseAccuracy()) repo.getAccuracy().toFloat() else 3f,
            altitude = if (repo.getUseAltitude()) repo.getAltitude() else 0.0,
            speed = repo.getSpeed(),
        )
        val error = MockProviderEngine.start(context, config)
        Result(error)
    }

    /** Stops any running test-provider engine. Safe to call in all modes. */
    fun stop(context: Context) {
        MockProviderEngine.stop(context)
    }

    /** Updates the injected coordinate while a test-provider engine is running. */
    fun update(context: Context, mode: String, latitude: Double, longitude: Double, repo: PreferencesRepository) {
        if (!isTestProviderMode(mode) || !MockProviderEngine.isRunning()) return
        MockProviderEngine.update(
            MockProviderEngine.Config(
                latitude = latitude,
                longitude = longitude,
                accuracy = if (repo.getUseAccuracy()) repo.getAccuracy().toFloat() else 3f,
                altitude = if (repo.getUseAltitude()) repo.getAltitude() else 0.0,
                speed = repo.getSpeed(),
            )
        )
    }

    /** True when [mode] drives the in-process test-provider engine rather than Xposed hooks. */
    fun usesTestProvider(mode: String): Boolean = isTestProviderMode(mode)
}
