package com.myhuanxing.app.xposed.hooks

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.os.Bundle
import android.util.Log
import io.github.libxposed.api.XposedInterface

/**
 * Opt-in masking of Android's mock-location indicators in scoped app processes.
 *
 * Written independently for MyHuanXing against public Android framework behaviour
 * (Location's mock flags / extras, provider names, AppOps check methods). The hook
 * list was informed by the archived auag0/HideMockLocation project, which publishes
 * source but ships no licence file — see README "Licensing note".
 *
 * Safety constraints:
 * - Installed only in ordinary scoped app processes, never in system_server. Hooking
 *   Location inside system_server is known to desynchronise LocationProviderManager's
 *   request counters and can trigger repeated soft-reboots (HideMockLocation issue #29).
 * - Disabled by default. The device owner opts in from the Modes screen.
 * - Only check-type AppOps methods are intercepted; noteOp paths stay untouched so the
 *   mock-location provider itself can still record its operations.
 */
class MockLocationMaskHooks(
    private val module: XposedInterface,
    private val classLoader: ClassLoader,
    private val packageName: String,
) {
    private val tag = "[MockLocationMaskHooks]"

    fun init() {
        if (packageName == "android") return
        listOf(::maskLocationClass, ::maskAppOpsChecks).forEach { step ->
            runCatching { step() }
                .onFailure { module.log(Log.WARN, tag, "Step unavailable: ${it.message}") }
        }
        module.log(Log.INFO, tag, "Mock-location masking enabled for $packageName")
    }

    /** Location's own flags, extras and provider name are the primary detection surfaces. */
    @SuppressLint("SoonBlockedPrivateApi", "BlockedPrivateApi")
    private fun maskLocationClass() {
        val type = Class.forName("android.location.Location", false, classLoader)
        val providers = setOf("gps", "network", "passive", "fused")

        install(type, "isFromMockProvider") { false }
        install(type, "isMock") { false }
        install(type, "setIsFromMockProvider") { chain ->
            val args = chain.args.toTypedArray()
            args[0] = false
            chain.proceed(args)
        }
        install(type, "setMock") { chain ->
            val args = chain.args.toTypedArray()
            args[0] = false
            chain.proceed(args)
        }
        install(type, "getExtras") { chain -> sanitizeExtras(chain.proceed() as? Bundle) }
        install(type, "setExtras") { chain ->
            val args = chain.args.toTypedArray()
            args[0] = sanitizeExtras(args[0] as? Bundle)
            chain.proceed(args)
        }
        install(type, "getProvider") { chain ->
            when (val reported = chain.proceed() as? String) {
                null -> null
                in providers -> reported
                else -> LocationManagerGpsProvider
            }
        }

        val maskBit = field(type, "HAS_MOCK_PROVIDER_MASK")
        val fieldsMask = field(type, "mFieldsMask")
        val extras = field(type, "mExtras")
        install(type, "set") { chain ->
            chain.proceed()
            if (maskBit != null && fieldsMask != null) {
                val cleared = fieldsMask.getInt(chain.thisObject) and maskBit.getInt(null).inv()
                fieldsMask.setInt(chain.thisObject, cleared)
            }
            extras?.set(chain.thisObject, sanitizeExtras(extras.get(chain.thisObject) as? Bundle))
        }
    }

    /** Apps can also query the mock-location app-op; report "not allowed" for that op only. */
    private fun maskAppOpsChecks() {
        val type = runCatching {
            Class.forName("android.app.AppOpsManager", false, classLoader)
        }.getOrNull() ?: return
        for (name in arrayOf("checkOp", "checkOpNoThrow", "unsafeCheckOp", "unsafeCheckOpNoThrow")) {
            install(type, name) { chain ->
                val op = chain.args.firstOrNull()
                val isMockOp = op == AppOpsManager.OPSTR_MOCK_LOCATION || op == 58
                if (isMockOp) AppOpsManager.MODE_ERRORED else chain.proceed()
            }
        }
    }

    private fun field(type: Class<*>, name: String) = runCatching {
        type.getDeclaredField(name).apply { isAccessible = true }
    }.getOrNull()

    private fun sanitizeExtras(source: Bundle?): Bundle? =
        source?.takeIf { it.containsKey("mockLocation") }?.let { original ->
            Bundle(original).apply { putBoolean("mockLocation", false) }
        } ?: source

    private fun install(type: Class<*>, name: String, hooker: XposedInterface.Hooker) {
        type.declaredMethods.filter { it.name == name }.forEach { method ->
            runCatching { module.hook(method).intercept(hooker) }
                .onFailure { module.log(Log.WARN, tag, "Cannot hook $name: ${it.message}") }
        }
    }

    private companion object {
        const val LocationManagerGpsProvider = "gps"
    }
}
