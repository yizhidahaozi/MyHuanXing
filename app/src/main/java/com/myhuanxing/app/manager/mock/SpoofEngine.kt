package com.myhuanxing.app.manager.mock

import android.content.Context
import com.myhuanxing.app.R
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_ROOT
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.MODE_XPOSED_HOOK
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.log.RunLog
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

    /**
     * Result of a start request. [error] is null on success; [cancelled] means a stop or a
     * newer start superseded this request while it was preparing (e.g. waiting for `su`), so the
     * caller must not persist `isPlaying = true`.
     */
    data class Result(val error: String?, val cancelled: Boolean = false)

    /**
     * Serializes the final switch-on against [stop]. [generation] is bumped by every start
     * attempt and every stop; a start that finishes preparing after a newer start or a stop
     * sees a stale token and aborts instead of leaving the engine running against user intent.
     */
    private val stateLock = Any()
    private var generation = 0L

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
            RunLog.i("Spoof", "start mode=$mode (hook path, no in-process engine)")
            return@withContext Result(null)
        }

        val token = synchronized(stateLock) { ++generation }

        if (mode == MODE_ROOT) {
            // One su call verifies root and grants the app-op, so a first-time start triggers a
            // single authorisation prompt. UI, tile, broadcast and restore paths all go through
            // here, so a non-rooted device can never be made to look like it is spoofing.
            when (val prepared = RootModeHelper.prepareRootMode(context.packageName)) {
                RootModeHelper.PrepareResult.Ok -> RunLog.i("Spoof", "root prepare ok (su+appops)")
                RootModeHelper.PrepareResult.NoRoot -> {
                    RunLog.e("Spoof", "root prepare FAILED: no usable su")
                    return@withContext Result(context.getString(R.string.spoof_root_required))
                }
                is RootModeHelper.PrepareResult.Failed -> {
                    RunLog.e("Spoof", "root prepare FAILED: appops ${prepared.detail}")
                    return@withContext Result(
                        context.getString(R.string.spoof_root_grant_failed, prepared.detail)
                    )
                }
            }
        }

        val config = MockProviderEngine.Config(
            latitude = latitude,
            longitude = longitude,
            accuracy = if (repo.getUseAccuracy()) repo.getAccuracy().toFloat() else 3f,
            altitude = if (repo.getUseAltitude()) repo.getAltitude() else 0.0,
            speed = repo.getSpeed(),
        )
        var started = false
        val error = synchronized(stateLock) {
            if (generation != token) {
                null
            } else {
                started = true
                MockProviderEngine.start(context, config)
            }
        }
        if (!started) {
            RunLog.i("Spoof", "start cancelled: stop or newer start arrived while preparing")
            return@withContext Result(error = null, cancelled = true)
        }
        RunLog.i(
            "Spoof",
            "start mode=$mode point=$latitude,$longitude " +
                if (error == null) "ok" else "FAILED: $error"
        )

        // After the engine is live, restart any starred apps that were open so cache-happy apps
        // immediately re-read the new coordinate. Best-effort: failures here never fail the start.
        val app = context.applicationContext as? android.app.Application
        if (error == null && app != null) {
            val summary = AutoRelauncher.relaunchStarredRunning(app, repo)
            if (summary.relaunched > 0) {
                RunLog.i("Spoof", "auto-relaunched ${summary.relaunched}/${summary.attempted} starred apps")
            }
        }
        Result(error)
    }

    /** Stops any running test-provider engine. Safe to call in all modes. */
    fun stop(context: Context) {
        RunLog.i("Spoof", "stop")
        synchronized(stateLock) {
            generation++
            MockProviderEngine.stop(context)
        }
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
