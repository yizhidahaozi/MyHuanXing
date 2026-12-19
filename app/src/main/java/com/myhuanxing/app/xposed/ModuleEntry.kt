package com.myhuanxing.app.xposed

import android.app.Application
import android.util.Log
import android.widget.Toast
import com.myhuanxing.app.data.INJECTION_CLASSIC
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
     * - All other scoped apps get the [initHooks] set,
     *   plus an optional toast indicating that spoofing is active.
     *
     * Only the first package in the process is processed ([PackageReadyParam.isFirstPackage]).
     */
    override fun onPackageReady(param: PackageReadyParam) {
        log(Log.INFO, TAG, "onPackageReady: ${param.packageName}")

        if (!param.isFirstPackage) return // Run per-package setup only once.

        // Scope profiles are resolved from the package name of this process.
        LocationUtil.currentPackageName = param.packageName

        if (param.packageName == "com.android.phone") {
            initPhoneServiceHooks(param.classLoader)
        } else {
            if (shouldInstallLate()) installHooks(param.classLoader, param.packageName)

            // Only an explicit opt-in shows the toast. An unset preference (upgrades, fresh
            // installs) stays quiet, so target apps no longer nag with "Fake Location Is Active!".
            if (PreferencesUtil.getHideFakeLocationToast() == false) {
                showActiveToast(param)
            }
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
    private fun shouldInstallEarly(): Boolean =
        PreferencesUtil.getInjectionMode().let { it == INJECTION_FAST || it == INJECTION_TWO_STAGE }

    private fun shouldInstallLate(): Boolean =
        PreferencesUtil.getInjectionMode().let { it == INJECTION_CLASSIC || it == INJECTION_TWO_STAGE }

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

    /**
     * Hooks [android.app.Instrumentation.callApplicationOnCreate] to show a short toast
     * in the target app once its [Application] context is available.
     */
    private fun showActiveToast(param: PackageReadyParam) {
        val clazz = Class.forName("android.app.Instrumentation", false, param.classLoader)
        val method = clazz.getDeclaredMethod("callApplicationOnCreate", Application::class.java)
        hook(method).intercept { chain ->
            val result = chain.proceed()
            runCatching {
                val context = (chain.getArg(0) as Application).applicationContext
                log(Log.INFO, TAG, "Target App's context has been acquired (${param.packageName}).")
                Toast.makeText(context, "Fake Location Is Active!", Toast.LENGTH_SHORT).show()
            }.onFailure { log(Log.ERROR, TAG, "Toast/context failed - ${it.message}") }
            result
        }
    }
}
