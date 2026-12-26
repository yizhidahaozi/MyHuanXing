package com.myhuanxing.app.manager.mock

import android.content.Context
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_SYSTEM_HOOK
import com.myhuanxing.app.data.MODE_XPOSED_HOOK
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.log.RunLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Single entry point for starting/stopping location spoofing across all three runtime modes.
 *
 * There are two injection paths:
 * - Hook modes ([MODE_XPOSED_HOOK], [MODE_SYSTEM_HOOK]) run inside LSPosed. The manager only
 *   flips the shared `isPlaying` preference that the module reads in the target process.
 * - Test-provider mode ([MODE_MOCK_PROVIDER]) runs in the manager process through
 *   [MockProviderEngine].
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

    /** Compat-target packages whose app-ops were changed by the automatic GPS-only fix. */
    @Volatile
    private var autoGpsOnlyPackages: List<String> = emptyList()

    private val isTestProviderMode: (String) -> Boolean =
        { mode -> mode == MODE_MOCK_PROVIDER }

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

        // Developer mode is root-free: no root-powered auto-relaunch of target apps happens
        // here. Apps that cache their first fix should be opened after the simulation starts,
        // or force-stopped manually from system settings before reopening.
        //
        // Root-free fix for location SDKs that fuse Wi-Fi/cell over our injected GPS (~10 s
        // after launch on AMap): when Shizuku is ready, automatically restrict installed compat
        // targets to GPS-only and force-stop them so cached real fixes are discarded. Restored
        // automatically in stop(). Never touches anything if Shizuku is not available.
        if (error == null && autoGpsOnlyPackages.isEmpty()) {
            val shizukuStatus = ShizukuGate.status()
            if (shizukuStatus == ShizukuGate.Status.READY) {
                val restricted = ShizukuGate.applyGpsOnlyToInstalled(context)
                autoGpsOnlyPackages = restricted
                if (restricted.isNotEmpty()) {
                    RunLog.i("Spoof", "auto gps-only applied: ${restricted.joinToString(",")}")
                }
            } else {
                RunLog.i(
                    "Spoof",
                    "auto gps-only skipped: Shizuku status=$shizukuStatus; " +
                        "use the Location Source Compatibility card or adb commands for AMap/WeChat",
                )
            }
        }
        Result(error)
    }

    /** Stops any running test-provider engine. Safe to call in all modes. */
    fun stop(context: Context) {
        RunLog.i("Spoof", "stop")
        synchronized(stateLock) {
            generation++
            val applied = autoGpsOnlyPackages
            autoGpsOnlyPackages = emptyList()
            if (applied.isNotEmpty()) {
                ShizukuGate.restoreGpsOnly(applied)
                RunLog.i("Spoof", "auto gps-only restored: ${applied.joinToString(",")}")
            }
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
