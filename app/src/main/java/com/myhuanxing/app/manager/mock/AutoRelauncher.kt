package com.myhuanxing.app.manager.mock

import android.app.Application
import android.content.Intent
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.log.RunLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Best-effort auto-relaunch of starred target apps after spoofing starts in a test-provider mode
 * (ROOT / developer). The point is to defeat apps that cache the location once at launch: a
 * force-stop + cold-start makes them re-read the freshly injected coordinate without any manual
 * intervention from the user.
 *
 * Safety rules:
 * - Requires the user-enabled [KEY_AUTO_RELAUNCH_TARGETS] switch and a non-empty starred list.
 * - Only touches apps that were actually running (`pidof`), so it never launches a closed app.
 * - Requires root; on any failure it logs and continues with the next app rather than aborting
 *   the spoofing start, because spoofing itself is already working at this point.
 *
 * This never requests an LSPosed scope and never writes remote preferences — the starred list is
 * a local, manager-only concept.
 */
object AutoRelauncher {

    data class Summary(val attempted: Int, val relaunched: Int)

    suspend fun relaunchStarredRunning(
        application: Application,
        repo: PreferencesRepository,
    ): Summary = withContext(Dispatchers.IO) {
        if (!repo.getAutoRelaunchTargets()) {
            RunLog.i("AutoRelaunch", "skipped: switch off")
            return@withContext Summary(0, 0)
        }
        val starred = repo.getAutoRelaunchPackages()
        if (starred.isEmpty()) {
            RunLog.i("AutoRelaunch", "skipped: no starred apps")
            return@withContext Summary(0, 0)
        }
        if (!RootModeHelper.hasRoot()) {
            RunLog.w("AutoRelaunch", "skipped: no root")
            return@withContext Summary(0, 0)
        }

        val pm = application.packageManager
        var attempted = 0
        var relaunched = 0
        for (pkg in starred) {
            // Only restart apps the user had open; never launch a closed app out of nowhere.
            if (!RootModeHelper.isRunning(pkg)) {
                RunLog.i("AutoRelaunch", "$pkg not running, skip")
                continue
            }
            attempted++
            val stopError = RootModeHelper.forceStop(pkg)
            if (stopError != null) {
                RunLog.w("AutoRelaunch", "$pkg force-stop failed: $stopError")
                continue
            }
            val intent = pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent == null) {
                RunLog.w("AutoRelaunch", "$pkg has no launch intent")
                continue
            }
            runCatching {
                application.startActivity(intent)
                relaunched++
                RunLog.i("AutoRelaunch", "$pkg relaunched")
            }.onFailure { RunLog.w("AutoRelaunch", "$pkg start failed: ${it.message}") }
        }
        Summary(attempted, relaunched)
    }
}
