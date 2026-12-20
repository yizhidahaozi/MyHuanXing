package com.myhuanxing.app.manager.mock

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Root-only helpers for ROOT mode.
 *
 * ROOT mode does not inject into `system_server`; it uses root to grant the
 * `android:mock_location` app-op on the device itself, so [MockProviderEngine] can run
 * without LSPosed and without a computer/adb. The [MockProviderEngine] still uses only
 * Android's public test-provider API.
 */
object RootModeHelper {
    private data class ShellResult(val code: Int, val output: String)

    private const val SU_TIMEOUT_SECONDS = 8L

    private fun su(command: String): ShellResult = runCatching {
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
        // Drain stdout on a separate thread so a chatty command cannot fill the pipe buffer and
        // deadlock waitFor(). All current commands emit little, but this keeps it safe.
        val outputRef = java.util.concurrent.atomic.AtomicReference("")
        val reader = Thread {
            outputRef.set(
                runCatching {
                    BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
                }.getOrDefault("")
            )
        }.apply { isDaemon = true; start() }

        // A prompt the user never answers (or a stuck shell) must not block forever.
        val finished = process.waitFor(SU_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        reader.join(1000)
        val code = if (finished) process.exitValue() else -2
        ShellResult(code, outputRef.get().trim())
    }.getOrElse { ShellResult(-1, it.message ?: "su unavailable") }

    /** True when `su` is present and reports uid 0. */
    suspend fun hasRoot(): Boolean = withContext(Dispatchers.IO) {
        su("id -u").let { it.code == 0 && it.output == "0" }
    }

    /**
     * Opens the installed root manager so the user can grant su to My幻行. Falls back to this
     * app's details page when no known manager is installed — that page is at least the place
     * where the user is prompted by most root solutions on first `su` request.
     */
    fun rootManagerIntent(context: Context): Intent {
        val managers = listOf(
            "com.topjohnwu.magisk",      // Magisk
            "me.weishu.kernelsu",        // KernelSU
            "me.bmax.apatch",            // APatch
            "com.noshufou.android.su",   // legacy SuperSU
            "eu.chainfire.supersu",
        )
        managers.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
            ?.let { return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** @return `null` on success, otherwise a short error description. */
    suspend fun grantMockLocationAppOp(packageName: String): String? = withContext(Dispatchers.IO) {
        val result = su("appops set $packageName android:mock_location allow")
        if (result.code == 0) null else result.output.ifBlank { "exit ${result.code}" }
    }

    /**
     * Force-stops an app so the Xposed module is reloaded on its next launch.
     * Used both by the explicit relaunch action and by the one-shot force-stop after
     * an app is first added to the LSPosed scope.
     *
     * @return `null` on success, otherwise a short error description.
     */
    suspend fun forceStop(packageName: String): String? = withContext(Dispatchers.IO) {
        val result = su("am force-stop $packageName")
        if (result.code == 0) null else result.output.ifBlank { "exit ${result.code}" }
    }
}
