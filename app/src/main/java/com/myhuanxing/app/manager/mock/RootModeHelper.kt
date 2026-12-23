package com.myhuanxing.app.manager.mock

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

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
     * Wall-clock budget for probing every candidate `su` binary on a device. Without this a ROM
     * where several candidate binaries exist but hang would block start for minutes
     * (candidates x per-command timeout).
     */
    private const val SU_PROBE_BUDGET_SECONDS = 15L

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

    /**
     * APatch can relocate its su binary via `/data/adb/ap/su_path`. Include that path so
     * hardened APatch setups are still detected without hardcoding a custom filename.
     */
    private fun extraSuCandidates(): List<String> = runCatching {
        val path = File("/data/adb/ap/su_path").readText().trim()
        if (path.startsWith("/")) listOf(path) else emptyList()
    }.getOrDefault(emptyList())

    private fun execSu(
        binary: String,
        command: String,
        timeoutSeconds: Long = SU_TIMEOUT_SECONDS,
    ): ShellResult = runCatching {
        // Merge stderr into stdout: root managers (especially APatch's BusyBox ash shell) report
        // `appops: not found` and SELinux denials on stderr. Reading only stdout can also fill the
        // stderr pipe buffer and deadlock waitFor().
        val process = ProcessBuilder(binary, "-c", command)
            .redirectErrorStream(true)
            .start()
        val outputRef = AtomicReference("")
        val reader = Thread {
            outputRef.set(
                runCatching {
                    BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
                }.getOrDefault("")
            )
        }.apply { isDaemon = true; start() }

        // A prompt the user never answers (or a stuck shell) must not block forever.
        val finished = process.waitFor(timeoutSeconds.coerceAtLeast(1L), TimeUnit.SECONDS)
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
        val deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(SU_PROBE_BUDGET_SECONDS)
        for (binary in SU_CANDIDATES + extraSuCandidates()) {
            val remainingSeconds = TimeUnit.NANOSECONDS.toSeconds(deadlineNanos - System.nanoTime())
            if (remainingSeconds <= 0) {
                lastError = if (lastError.isBlank()) "su probe timed out" else "$lastError (probe timed out)"
                break
            }
            // Probe with a real root-only command: `id -u` prints 0 only when su succeeded.
            // Take the last line so su implementations that print a banner still pass.
            val probe = execSu(binary, "id -u", remainingSeconds.coerceAtMost(SU_TIMEOUT_SECONDS))
            if (probe.code == 0 && probe.output.lineSequence().lastOrNull()?.trim() == "0") {
                suBinary = binary
                return execSu(binary, command, remainingSeconds.coerceAtMost(SU_TIMEOUT_SECONDS))
            }
            if (probe.output.isNotBlank()) lastError = probe.output
        }
        return ShellResult(-1, lastError)
    }

    /** True when `su` is present and reports uid 0. */
    suspend fun hasRoot(): Boolean = withContext(Dispatchers.IO) {
        su("id -u").let { it.code == 0 && it.output.lineSequence().lastOrNull()?.trim() == "0" }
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
        when (val result = prepareRootMode(packageName)) {
            PrepareResult.Ok -> null
            PrepareResult.NoRoot -> "su unavailable"
            is PrepareResult.Failed -> result.detail
        }
    }

    /**
     * Verifies root and grants the mock-location app-op in one `su` session, so a first-time start
     * triggers only one authorisation prompt instead of two.
     *
     * APatch compatibility notes:
     * - Its su shell may run in BusyBox standalone ash where non-applets like `appops` are not on
     *   PATH, so every command uses absolute `/system/bin/...` paths and stderr is preserved.
     * - AppOps UID mode overrides package mode; if a ROM/security app has set UID mode to
     *   `ignore`, a plain `appops set <pkg> ... allow` is silently ineffective. We try `--uid`
     *   first and verify the effective mode with `appops get` before reporting success.
     */
    suspend fun prepareRootMode(packageName: String): PrepareResult = withContext(Dispatchers.IO) {
        // su() probes each candidate with `id -u` and only runs this command through a binary
        // that returned uid 0, so a non-zero result here means no usable root at all.
        val marker = "__MHX_APPOP__"
        val commands = listOf(
            "/system/bin/cmd appops set --uid $packageName android:mock_location allow",
            "/system/bin/cmd appops set $packageName android:mock_location allow",
            "/system/bin/appops set --uid $packageName android:mock_location allow",
            "/system/bin/appops set $packageName android:mock_location allow",
        )
        var lastError = ""
        for (cmd in commands) {
            val result = su("$cmd 2>&1; echo $marker$?")
            if (result.code != 0) return@withContext PrepareResult.NoRoot
            val rc = result.output.substringAfterLast(marker).takeWhile { it.isDigit() }.toIntOrNull()
            val detail = result.output.substringBeforeLast(marker).trim()
            if (rc == 0) {
                val check = su("/system/bin/cmd appops get $packageName android:mock_location 2>&1")
                if (isMockLocationAllowed(check.output)) return@withContext PrepareResult.Ok
                lastError = check.output.take(200).ifBlank { "appops get did not report allow" }
            } else {
                val suffix = if (detail.isBlank()) "" else ": ${detail.take(200)}"
                lastError = "$cmd -> exit $rc$suffix"
            }
        }
        PrepareResult.Failed(lastError.ifBlank { "appops failed" })
    }

    /**
     * `cmd appops get` prints the UID mode first (prefixed "Uid mode: ") and then the package
     * mode. Since UID mode takes precedence over package mode, an `ignore`/`errored` UID mode
     * means mock location is not actually allowed even if the package mode says `allow`.
     *
     * Matching is case-insensitive and prefix-tolerant because ROMs print the op name as
     * `MOCK_LOCATION` (upper-case) rather than `mock_location`, and some print a command token
     * before "Uid mode:" (e.g. `appops Uid mode: MOCK_LOCATION: allow`). A strict lower-case /
     * `startsWith` check made an already-granted app-op report as "not allowed".
     */
    internal fun isMockLocationAllowed(output: String): Boolean {
        val lines = output.lines().filter { it.contains("mock_location", ignoreCase = true) }
        if (lines.isEmpty()) return false
        var packageAllowed = false
        for (line in lines) {
            val normalized = line.lowercase(Locale.US)
            val isUidMode = normalized.contains("uid mode:")
            val mode = when {
                "allow" in normalized -> "allow"
                "ignore" in normalized -> "ignore"
                "errored" in normalized -> "errored"
                else -> "other"
            }
            if (isUidMode) {
                if (mode == "allow") return true
                if (mode == "ignore" || mode == "errored") return false
            } else if (mode == "allow") {
                packageAllowed = true
            }
        }
        return packageAllowed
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
