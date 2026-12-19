package com.myhuanxing.app.xposed

import android.util.Log
import com.myhuanxing.app.data.INJECTION_CLASSIC
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.MODE_ROOT
import com.myhuanxing.app.data.INJECTION_FAST
import com.myhuanxing.app.data.INJECTION_TWO_STAGE
import com.myhuanxing.app.data.REMOTE_PREFS_GROUP
import com.myhuanxing.app.xposed.hooks.AppWifiHooks
import com.myhuanxing.app.xposed.hooks.GnssApiHooks
import com.myhuanxing.app.xposed.hooks.GnssNmeaApiHooks
import com.myhuanxing.app.xposed.hooks.GnssStatusApiHooks
import com.myhuanxing.app.xposed.hooks.LocationApiHooks
import com.myhuanxing.app.xposed.hooks.LocationManagerApiHooks
import com.myhuanxing.app.xposed.hooks.MockLocationMaskHooks
import com.myhuanxing.app.xposed.hooks.PhoneServicesHooks
import com.myhuanxing.app.xposed.hooks.SystemServicesHooks
import com.myhuanxing.app.xposed.hooks.TencentLocationHook
import com.myhuanxing.app.xposed.utils.LocationUtil
import com.myhuanxing.app.xposed.utils.PreferencesUtil
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam

private const val TAG = "[ModuleEntry]"

/**
 * Entry point for the Xposed module, loaded by LSPosed into every process in scope.
 *
 * Responsibilities:
 * - Wire loggers into [LocationUtil] and [PreferencesUtil] on module load.
 * - Initialize remote preferences and install the appropriate hook set for each process:
 *   - Regular target apps → [LocationApiHooks] + [LocationManagerApiHooks] + [AppWifiHooks] + [GnssApiHooks] + [GnssStatusApiHooks] + [GnssNmeaApiHooks].
 *   - `com.android.phone` → [PhoneServicesHooks] only (telephony cell/Wi-Fi spoofing).
 *   - `system` (system_server, when opted in) → [SystemServicesHooks].
 */
class ModuleEntry : XposedModule() {
    /** Guards against installing the same hook set twice in TWO_STAGE injection mode. */
    @Volatile
    private var hooksInstalled = false

    /**
     * Called once when the module is first loaded into a process.
     * Wires the module logger into [LocationUtil] and [PreferencesUtil] so hook-side
     * log calls are routed through the libxposed logging channel.
     */
    override fun onModuleLoaded(param: ModuleLoadedParam) {
        log(Log.INFO, TAG, "onModuleLoaded: ${param.processName}")
        initLoggers()
    }

    /**
     * Called when a package's dex is loaded but before [Application.onCreate].
     * Used to initialize remote preferences early so they are available by the time
     * hooks fire.
     */
    override fun onPackageLoaded(param: PackageLoadedParam) {
        log(Log.INFO, TAG, "onPackageLoaded: ${param.packageName}")
        initRemotePreferences()
        // FAST / TWO_STAGE install as soon as the process class loader is available,
        // before Application.onCreate, which avoids leaking the real location on first frame.
        if (param.isFirstPackage && shouldInstallEarly()) {
            installHooks(param.defaultClassLoader, param.packageName)
        }
    }

    /**
     * Called when a package's [Application] is ready.
     * Installs the correct hook set for the process:
     * - `com.android.phone` gets [PhoneServicesHooks] only.
     * - All other scoped apps get the [initHooks] set. No activation toast is shown.
     *
     * Only the first package in the process is processed ([PackageReadyParam.isFirstPackage]).
     */
    override fun onPackageReady(param: PackageReadyParam) {
        log(Log.INFO, TAG, "onPackageReady: ${param.packageName}")

        if (!param.isFirstPackage) return // Run per-package setup only once.

        // Scope profiles are resolved from the package name of this process.
        LocationUtil.currentPackageName = param.packageName

        if (!hooksAllowed()) return // Developer / ROOT modes inject from the manager process.

        if (param.packageName == "com.android.phone") {
            initPhoneServiceHooks(param.classLoader)
        } else {
            if (shouldInstallLate()) installHooks(param.classLoader, param.packageName)
            // Activation toast removed entirely: it leaked in ROOT mode whenever the target
            // stayed in the LSPosed scope and an old `hide=false` preference survived. Spoofing
            // never needs this toast, so it is no longer shown under any runtime mode.
        }
    }

    /**
     * Called when system_server is starting.
     * Only fires when the user has added `system` to the module scope to enable
     * deep system-level location interception. Installs [SystemServicesHooks].
     */
    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        log(Log.INFO, TAG, "onSystemServerStarting: ${param.classLoader}")
        initRemotePreferences()
        if (!hooksAllowed()) {
            log(Log.INFO, TAG, "Test-provider mode selected; skipping system_server hooks.")
            return
        }
        if (!PreferencesUtil.getEnableSystemHooks()) {
            log(Log.INFO, TAG, "System hooks are disabled in preferences; skipping system_server hooks.")
            return
        }
        initSystemHooks(param.classLoader)
    }

    /** Routes [LocationUtil] and [PreferencesUtil] log calls through the libxposed logger. */
    private fun initLoggers() {
        val logger: (Int, String, String) -> Unit = { priority, tag, message -> log(priority, tag, message) }
        LocationUtil.logger = logger
        PreferencesUtil.logger = logger
    }

    /** Fetches and initializes the LSPosed remote [SharedPreferences] used by hook-side utils. */
    private fun initRemotePreferences() {
        PreferencesUtil.init(getRemotePreferences(REMOTE_PREFS_GROUP))
    }

    /**
     * Installs [LocationApiHooks], [LocationManagerApiHooks], [AppWifiHooks], [GnssApiHooks],
     * [GnssStatusApiHooks] and [GnssNmeaApiHooks] into the target app process.
     */
    /**
     * Developer and ROOT modes inject through Android's test-provider API from the manager
     * process. If the app happens to remain in the LSPosed scope, installing hooks as well would
     * spoof twice and could produce inconsistent coordinates, so hooks are disabled in those modes.
     */
    private fun hooksAllowed(): Boolean {
        val mode = PreferencesUtil.getRuntimeMode()
        val allowed = mode != MODE_MOCK_PROVIDER && mode != MODE_ROOT
        if (!allowed) log(Log.INFO, TAG, "Runtime mode is $mode; Xposed hooks not installed")
        return allowed
    }

    private fun shouldInstallEarly(): Boolean =
        hooksAllowed() && PreferencesUtil.getInjectionMode()
            .let { it == INJECTION_FAST || it == INJECTION_TWO_STAGE }

    private fun shouldInstallLate(): Boolean =
        hooksAllowed() && PreferencesUtil.getInjectionMode()
            .let { it == INJECTION_CLASSIC || it == INJECTION_TWO_STAGE }

    /** Idempotent hook installation shared by the process-ready and Application-ready stages. */
    private fun installHooks(classLoader: ClassLoader, packageName: String) {
        if (hooksInstalled) return
        synchronized(this) {
            if (hooksInstalled) return
            log(Log.INFO, TAG, "Installing hooks for $packageName (${PreferencesUtil.getInjectionMode()})")
            initHooks(classLoader, packageName)
            hooksInstalled = true
        }
    }

    private fun initHooks(classLoader: ClassLoader, packageName: String) {
        LocationApiHooks(this, classLoader).init()
        LocationManagerApiHooks(this, classLoader).init()
        AppWifiHooks(this, classLoader, packageName).init()
        GnssApiHooks(this, classLoader).init()
        GnssStatusApiHooks(this, classLoader).init()
        GnssNmeaApiHooks(this, classLoader).init()

        // WeChat / Tencent-SDK compatibility: hook the TencentLocation object that
        // WeChat uses for Moments / location sharing / nearby. No-op in apps without
        // the SDK, no configuration required.
        TencentLocationHook(this, classLoader, TAG).init()

        // MyHuanXing: opt-in mock-location flag masking, adapted from auag0/HideMockLocation.
        // Never installed into system_server (see MockLocationMaskHooks for the reason).
        if (PreferencesUtil.getEnableMockLocationMask()) {
            MockLocationMaskHooks(this, classLoader, packageName).init()
        }
    }

    /** Installs [PhoneServicesHooks] into the `com.android.phone` process. */
    private fun initPhoneServiceHooks(classLoader: ClassLoader) {
        PhoneServicesHooks(this, classLoader).init()
    }

    /** Installs [SystemServicesHooks] into the system_server process. */
    private fun initSystemHooks(classLoader: ClassLoader) {
        SystemServicesHooks(this, classLoader).init()
    }
}
