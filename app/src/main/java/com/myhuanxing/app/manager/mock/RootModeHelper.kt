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

    /**
     * Candidate `su` locations across common root solutions. Bare `su` relies on PATH (works for
     * most Magisk/KernelSU/APatch setups); the absolute paths cover environments where PATH does
     * not include the manager's bin directory. The first candidate that actually executes root
     * commands is cached for the lifetime of the process.
     */
    private val SU_CANDIDATES = listOf(
        "su",
        "/system/xbin/su",
        "/system/bin/su",
        "/sbin/su",
        "/data/adb/magisk/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su",
    )

    @Volatile
    private var suBinary: String? = null

    private fun execSu(binary: String, command: String): ShellResult = runCatching {
        val process = Runtime.getRuntime().exec(arrayOf(binary, "-c", command))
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

    /**
     * Runs [command] as root, trying each known `su` location until one actually grants root.
     * A binary that merely exists but returns a non-root prompt is not cached — we keep looking.
     * The first binary that executes a command as uid 0 is remembered for later calls.
     */
    private fun su(command: String): ShellResult {
        suBinary?.let { cached ->
            val result = execSu(cached, command)
            if (result.code == 0) return result
            // Cached binary stopped working (manager updated / permission revoked) — forget it.
            suBinary = null
        }
        var lastError = "su unavailable"
        for (binary in SU_CANDIDATES) {
            // Probe with a real root-only command: `id -u` prints 0 only when su succeeded.
            val probe = execSu(binary, "id -u")
            if (probe.code == 0 && probe.output == "0") {
                suBinary = binary
                return execSu(binary, command)
            }
            if (probe.output.isNotBlank()) lastError = probe.output
        }
        return ShellResult(-1, lastError)
    }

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
     * Single command that verifies root and grants the mock-location app-op in one `su` call, so
     * a first-time start triggers only one authorisation prompt instead of two. Report codes let
     * the caller distinguish "no root" from "appops failed" with a precise message.
     */
    suspend fun prepareRootMode(packageName: String): PrepareResult = withContext(Dispatchers.IO) {
        // su() already probed each candidate with `id -u` and only runs this command through a
        // binary that returned uid 0, so a non-zero result here means no usable root at all.
        val marker = "__MHX_APPOP__"
        val command = "appops set $packageName android:mock_location allow >/dev/null 2>&1; echo $marker$?"
        val result = su(command)
        if (result.code != 0) return@withContext PrepareResult.NoRoot
        val appOpCode = result.output.substringAfterLast(marker).take(1).toIntOrNull()
        when (appOpCode) {
            0 -> PrepareResult.Ok
            else -> PrepareResult.Failed(result.output.substringAfterLast(marker).ifBlank { "appops failed" })
        }
    }

    sealed class PrepareResult {
        data object Ok : PrepareResult()
        data object NoRoot : PrepareResult()
        data class Failed(val detail: String) : PrepareResult()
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

    /**
     * True when [packageName] currently has a live process (checked via `pidof` under su).
     * Used by auto-relaunch to only restart apps the user actually had open, so starting
     * spoofing never launches apps that were closed.
     */
    suspend fun isRunning(packageName: String): Boolean = withContext(Dispatchers.IO) {
        su("pidof $packageName").let { it.code == 0 && it.output.isNotBlank() }
    }
}
