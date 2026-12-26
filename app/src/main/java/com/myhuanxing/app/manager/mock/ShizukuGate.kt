package com.myhuanxing.app.manager.mock

import android.content.Context
import android.content.pm.PackageManager
import com.myhuanxing.app.manager.log.RunLog
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.FileInputStream

/**
 * Root-free privileged shell bridge for apps that need to relax their location sources.
 *
 * Shizuku (or Sui) runs a server with shell/root identity without unlocking root on the device:
 * on non-rooted Android 11+ it is started from Wireless debugging. For Tencent/WeChat SDKs that
 * fuse Wi-Fi/cell triangulation over GPS, we use the shell app-op commands to restrict the target
 * app to GPS only (our test provider) and force-stop it so cached real fixes are discarded.
 *
 * No root, no Xposed, no modification of system_server. ADB shell has limited privileges, so
 * failure is reported verbatim to the user instead of pretending success.
 */
object ShizukuGate {
    const val REQUEST_CODE = 0x5A1

    /** WeChat, whose Tencent Location SDK fuses Wi-Fi/cell and is a main compatibility target. */
    const val WECHAT_PACKAGE = "com.tencent.mm"

    /** AMap, whose location SDK fuses Wi-Fi/cell over GPS after ~10 s without source restriction. */
    const val AMAP_PACKAGE = "com.autonavi.minimap"

    /** QQ, whose Tencent Location SDK fuses Wi-Fi/cell like WeChat's. */
    const val QQ_PACKAGE = "com.tencent.mobileqq"

    /** DingTalk, whose Alibaba location SDK fuses Wi-Fi/cell over GPS. */
    const val DINGTALK_PACKAGE = "com.alibaba.android.rimet"

    /** Presets offered by the root-free location-source compatibility card. */
    val COMPAT_TARGETS: List<String> =
        listOf(AMAP_PACKAGE, WECHAT_PACKAGE, QQ_PACKAGE, DINGTALK_PACKAGE)

    enum class Status { NOT_INSTALLED, UNSUPPORTED, NEED_PERMISSION, READY }

    data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String) {
        val ok: Boolean get() = exitCode == 0
        val output: String get() = (stdout + stderr).trim()
    }

    fun status(): Status = runCatching {
        if (Shizuku.isPreV11()) return Status.UNSUPPORTED
        if (!Shizuku.pingBinder()) return Status.NOT_INSTALLED
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return Status.NEED_PERMISSION
        }
        Status.READY
    }.getOrDefault(Status.NOT_INSTALLED)

    fun requestPermission() {
        runCatching {
            if (!Shizuku.isPreV11() && Shizuku.pingBinder()) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        }
    }

    /** Commands that force [pkg] to use GPS (fine location) only and clear its cached fix. */
    fun gpsOnlyCommands(pkg: String, forceStop: Boolean = true): List<String> = buildList {
        add("cmd appops set $pkg android:coarse_location ignore")
        add("cmd appops set $pkg android:wifi_scan ignore")
        add("cmd appops set $pkg android:fine_location allow")
        if (forceStop) add("am force-stop $pkg")
    }

    /** Commands that restore the default network/Wi-Fi location sources for [pkg]. */
    fun restoreCommands(pkg: String): List<String> = listOf(
        "cmd appops set $pkg android:coarse_location allow",
        "cmd appops set $pkg android:wifi_scan allow",
    )

    /** Copyable adb script for users who prefer running the commands from a computer. */
    fun adbScript(pkg: String): String = gpsOnlyCommands(pkg).joinToString("\n") { "adb shell $it" }

    /** Guards against reporting success for a target app that is not installed. */
    fun isPackageInstalled(context: Context, pkg: String): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getApplicationInfo(pkg, 0).enabled
    }.getOrDefault(false)

    fun applyGpsOnly(pkg: String, forceStop: Boolean = true): ShellResult =
        runAll(gpsOnlyCommands(pkg, forceStop), "gps-only $pkg")

    fun restore(pkg: String): ShellResult = runAll(restoreCommands(pkg), "restore $pkg")

    /**
     * Automatically restricts every installed compat target to GPS-only when Developer-mode
     * spoofing starts. This is the root-free fix for SDKs (AMap/Tencent/Alibaba) that fuse
     * Wi-Fi/cell triangulation over our injected GPS test provider ~10 s after launch.
     *
     * Returns the packages that were successfully restricted, so [restoreGpsOnly] can undo
     * exactly those app-op changes when the spoofing session stops.
     */
    fun applyGpsOnlyToInstalled(context: Context, forceStop: Boolean = true): List<String> {
        if (status() != Status.READY) return emptyList()
        return COMPAT_TARGETS.filter { isPackageInstalled(context, it) }.filter { pkg ->
            val result = applyGpsOnly(pkg, forceStop)
            if (!result.ok) {
                RunLog.w("Shizuku", "auto gps-only failed for $pkg: ${result.output}")
            }
            result.ok
        }
    }

    /** Restores the app-op changes made by [applyGpsOnlyToInstalled]. */
    fun restoreGpsOnly(packages: Collection<String>) {
        if (status() != Status.READY) return
        packages.forEach { pkg ->
            val result = restore(pkg)
            if (!result.ok) {
                RunLog.w("Shizuku", "auto gps-only restore failed for $pkg: ${result.output}")
            }
        }
    }

    private fun runAll(commands: List<String>, label: String): ShellResult {
        val outputs = mutableListOf<String>()
        commands.forEach { command ->
            val result = runShell(command)
            if (!result.ok) {
                RunLog.w("Shizuku", "$label failed on `$command`: ${result.output}")
                return result.copy(stdout = (outputs + result.output).joinToString("\n"))
            }
            outputs += result.output
        }
        RunLog.i("Shizuku", "$label ok")
        return ShellResult(0, outputs.filter { it.isNotBlank() }.joinToString("\n"), "")
    }

    fun runShell(command: String): ShellResult = runCatching {
        val binder = Shizuku.getBinder()
            ?: return ShellResult(-1, "", "Shizuku service unavailable")
        val service = IShizukuService.Stub.asInterface(binder)
        val process = service.newProcess(arrayOf("sh", "-c", command), null, null)
        val stdout = FileInputStream(process.inputStream.fileDescriptor).bufferedReader().use { it.readText() }
        val stderr = FileInputStream(process.errorStream.fileDescriptor).bufferedReader().use { it.readText() }
        val code = process.waitFor()
        runCatching { process.destroy() }
        ShellResult(code, stdout, stderr)
    }.getOrElse { ShellResult(-1, "", it.message ?: it.javaClass.simpleName) }
}
