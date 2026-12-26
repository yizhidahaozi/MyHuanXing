package com.myhuanxing.app.xposed

import android.util.Log
import com.myhuanxing.app.data.INJECTION_CLASSIC
import com.myhuanxing.app.data.MODE_MOCK_PROVIDER
import com.myhuanxing.app.data.INJECTION_FAST
import com.myhuanxing.app.data.INJECTION_TWO_STAGE
import com.myhuanxing.app.data.REMOTE_PREFS_GROUP
import com.myhuanxing.app.xposed.hooks.AMapLocationHook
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
 *   - Regular target apps → [LocationApiHooks] + [LocationManagerApiHooks] + [AppWifiHooks] + [GnssApiHooks] + [GnssStatusApiHooks] + [GnssNmeaApiHooks]
 *   - `com.android.phone` → [PhoneServicesHooks] only (telephony cell/Wi-Fi spoofing).
 *   - `system` (system_server, when opted in) → [SystemServicesHooks], skipped in test-provider modes.
 */
class ModuleEntry : XposedModule() {
    /** Guards against installing the same hook set twice in TWO_STAGE injection mode. */
    @Volatile
    private var hooksInstalled = false

    /**
     * Guards the Tencent/WeChat compatibility hook separately from [hooksInstalled].
     *
     * Unlike the Android location hooks, the Tencent SDK hook must also be installed in
     * Developer (test-provider) mode: WeChat reads its location through the private
     * Tencent SDK, which does not necessarily mirror the system test provider. Installing it
     * is harmless there because the hook reads the same shared spoof coordinate and is a no-op
     * when spoofing is not active.
     */
    @Volatile
    private var tencentHookInstalled = false

    /**
     * Guards the AMap SDK compatibility hook separately from [hooksInstalled].
     *
     * AMap's private `AMapLocation` path exists in both Hook/System modes and Developer mode
     * (where the system test provider cannot override AMap's Wi-Fi/cell fusion fix), so this
     * hook is installed in every runtime mode. Idempotent per process, no-op without the SDK.
     */
    @Volatile
    private var amapHookInstalled = false

    /**
     * Guards the mock-location flag mask separately from [hooksInstalled].
     *
     * Flag masking must also run in Developer (test-provider) mode: it injects the
     * coordinate from the manager process, so scoped apps still receive Location objects whose
     * mock flag is set by the system. Clearing that flag inside the target app does not change
     * the coordinate and cannot conflict with the test-provider engine. Idempotent per process.
     */
    @Volatile
    private var mockMaskInstalled = false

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
        // Set the package name before installing: hooks can fire before onPackageReady, and
        // without it the first fix would resolve per-app profiles as "global" (null package).
        if (param.isFirstPackage) {
            LocationUtil.currentPackageName = param.packageName
            if (shouldInstallEarly()) {
                installHooks(param.defaultClassLoader, param.packageName)
            }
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

        // WeChat/Tencent compatibility hook is installed regardless of runtime mode. Developer
        // mode skips the Android location hooks below (it injects via test-provider),
        // but WeChat reads location through the private Tencent SDK, which the test-provider does
        // not reliably override. Fail-safe: the hook is a no-op unless spoofing is active.
        installTencentHook(param.classLoader, param.packageName)
        installAmapHook(param.classLoader, param.packageName)

        // Mock-location flag masking is useful in every mode, including Developer mode where
        // the coordinate comes from the system test-provider but the Location still carries the
        // mock flag. Installed before the mode guard for that reason.
        installMockMaskHook(param.classLoader, param.packageName)

        if (!hooksAllowed()) return // Developer mode injects from the manager process.

        if (param.packageName == "com.android.phone") {
            initPhoneServiceHooks(param.classLoader)
        } else {
            if (shouldInstallLate()) installHooks(param.classLoader, param.packageName)
            // Activation toast removed entirely: it leaked in test-provider mode whenever the target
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
        // Never hook Location inside system_server in the test-provider mode: Developer mode
        // injects via the public test-provider API and hooking the framework there is known to
        // desynchronise LocationProviderManager and trigger soft-reboots.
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
     * Developer (test-provider) mode injects solely through the public test-provider API, so
     * app-process hooks are suppressed there to avoid double spoofing. Hook and System modes
     * install the Android location hooks instead. system_server hooks are skipped in
     * test-provider mode (see onSystemServerStarting).
     */
    private fun hooksAllowed(): Boolean {
        val mode = PreferencesUtil.getRuntimeMode()
        val allowed = mode != MODE_MOCK_PROVIDER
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

        // WeChat/Tencent compatibility and mock-flag masking are installed independently via
        // installTencentHook() / installMockMaskHook() so they also work in Developer mode.
    }

    /**
     * Installs mock-location flag masking per process, driven automatically by the runtime mode.
     * - Developer (test-provider) mode: the coordinate comes from Android's system test
     *   provider, so the Location object still carries the system mock flag. Clearing it inside
     *   the target app process is required.
     * - Hook modes: the fake Location is built in-process and already had its mock flag cleared
     *   at creation time, so no extra mask hook is needed.
     *
     * No user-facing switch. Idempotent via [mockMaskInstalled]; never installed into system_server
     * (see [MockLocationMaskHooks] for the soft-reboot reason).
     */
    private fun installMockMaskHook(classLoader: ClassLoader, packageName: String) {
        if (mockMaskInstalled) return
        if (packageName == "android") return
        val mode = PreferencesUtil.getRuntimeMode()
        if (mode != MODE_MOCK_PROVIDER) return
        synchronized(this) {
            if (mockMaskInstalled) return
            log(Log.INFO, TAG, "Installing mock-location flag mask for $packageName")
            MockLocationMaskHooks(this, classLoader, packageName).init()
            mockMaskInstalled = true
        }
    }

    /**
     * Installs the WeChat/Tencent-SDK compatibility hook once per process, independent of the
     * runtime mode. Called from onPackageReady where the full class loader is available (the
     * Tencent SDK classes are not guaranteed to be visible earlier); [tencentHookInstalled]
     * keeps it idempotent. No-op in processes without the SDK, at any runtime mode.
     */
    private fun installTencentHook(classLoader: ClassLoader, packageName: String) {
        if (tencentHookInstalled) return
        synchronized(this) {
            if (tencentHookInstalled) return
            log(Log.INFO, TAG, "Installing Tencent location compat hook for $packageName")
            TencentLocationHook(this, classLoader, TAG).init()
            tencentHookInstalled = true
        }
    }

    /**
     * Installs the AMap SDK compatibility hook once per process, independent of runtime mode.
     * Called from onPackageReady where the SDK classes are loaded; [amapHookInstalled] keeps it
     * idempotent. No-op when the AMap SDK is absent.
     */
    private fun installAmapHook(classLoader: ClassLoader, packageName: String) {
        if (amapHookInstalled) return
        synchronized(this) {
            if (amapHookInstalled) return
            log(Log.INFO, TAG, "Installing AMap location compat hook for $packageName")
            AMapLocationHook(this, classLoader, TAG).init()
            amapHookInstalled = true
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
