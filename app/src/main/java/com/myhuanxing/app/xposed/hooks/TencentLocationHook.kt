package com.myhuanxing.app.xposed.hooks

import android.util.Log
import com.myhuanxing.app.data.CoordinateAuto
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.xposed.utils.LocationUtil
import com.myhuanxing.app.xposed.utils.PreferencesUtil
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

/**
 * WeChat (and other Tencent-SDK based apps) compatibility hook.
 *
 * WeChat does NOT read `android.location.Location` directly for Moments check-in,
 * location sharing, or "nearby people". Those features go through Tencent's
 * proprietary location SDK, which hands the app a
 * `com.tencent.map.geolocation.sapp.TencentLocation` object via an
 * `onLocationChanged(TencentLocation, int, String)` callback. Spoofing only the
 * system Location API (what the rest of MyHuanXing does) therefore has no effect
 * on those features — this is the missing piece.
 *
 * Strategy (mirrors the proven approach used by Hchat's fake-location feature,
 * adapted to libxposed and to MyHuanXing's coordinate calibration):
 *  1. Hook every `TencentLocationManager.requestLocationUpdates` overload and grab
 *     the location listener passed in.
 *  2. On that listener, hook `onLocationChanged`; its first argument is the
 *     live TencentLocation instance.
 *  3. On that instance's concrete class, hook `getLatitude` / `getLongitude` and
 *     return the spoofed coordinate (converted to GCJ-02, which the Tencent SDK
 *     expects) whenever spoofing is active.
 *
 * Installed into every scoped app; it is a no-op where the SDK classes are absent,
 * so there is no runtime cost for non-Tencent apps and no configuration required.
 */
internal class TencentLocationHook(
    private val module: XposedInterface,
    private val classLoader: ClassLoader,
    private val tag: String,
) {
    private val hookedCallbacks = ConcurrentHashMap.newKeySet<Method>()
    private val hookedGetters = ConcurrentHashMap.newKeySet<Method>()
    private val rejectedClasses = ConcurrentHashMap.newKeySet<Class<*>>()

    /** Locates the SDK and installs the hook chain. Safe to call once per process. */
    fun init() {
        val managerClass = runCatching {
            Class.forName(TENCENT_LOCATION_MANAGER, false, classLoader)
        }.onFailure {
            module.log(Log.INFO, tag, "Tencent Location SDK not present; WeChat compat skipped")
        }.getOrNull() ?: return

        val registrationMethods = runCatching {
            managerClass.declaredMethods.filter { it.name == "requestLocationUpdates" }
        }.getOrNull().orEmpty()

        if (registrationMethods.isEmpty()) {
            module.log(Log.WARN, tag, "No requestLocationUpdates overload found in TencentLocationManager")
            return
        }

        var hooked = 0
        registrationMethods.forEach { method ->
            val listenerIndex = method.parameterTypes.indexOfFirst(::isListenerType)
            if (listenerIndex < 0) return@forEach
            runCatching {
                module.hook(method).intercept { chain ->
                    val listener = chain.args[listenerIndex]
                    if (listener != null) hookListener(listener.javaClass)
                    chain.proceed()
                }
                hooked++
            }.onFailure {
                module.log(Log.ERROR, tag, "Hook requestLocationUpdates failed: ${it.message}")
            }
        }
        module.log(Log.INFO, tag, "WeChat compat: hooked $hooked requestLocationUpdates overload(s)")
    }

    private fun isListenerType(type: Class<*>): Boolean {
        val name = type.name
        return name.contains("TencentLocationListener") || name.contains("LocationListener")
    }

    /** Hooks `onLocationChanged` on the listener class and its superclasses. */
    private fun hookListener(listenerClass: Class<*>) {
        var current: Class<*>? = listenerClass
        while (current != null) {
            current.declaredMethods.forEach { method ->
                if (method.name != "onLocationChanged" || method.parameterTypes.isEmpty()) return@forEach
                if (!isTencentLocationType(method.parameterTypes[0].name)) return@forEach
                hookCallback(method)
            }
            current = current.superclass
        }
    }

    private fun isTencentLocationType(name: String): Boolean =
        name.contains("TencentLocation") && !name.contains("Listener")

    private fun hookCallback(method: Method) {
        if (!hookedCallbacks.add(method)) return
        runCatching {
            module.hook(method).intercept { chain ->
                val location = chain.args.firstOrNull()
                if (location != null) hookGetters(location.javaClass)
                chain.proceed()
            }
        }.onFailure {
            hookedCallbacks.remove(method)
            module.log(Log.ERROR, tag, "Hook onLocationChanged failed: ${it.message}")
        }
    }

    /** Hooks the concrete getter methods on the TencentLocation instance's class. */
    private fun hookGetters(locationClass: Class<*>) {
        if (rejectedClasses.contains(locationClass)) return
        val lat = findMethodRecursive(locationClass, "getLatitude")
        val lon = findMethodRecursive(locationClass, "getLongitude")
        if (!isConcreteDoubleGetter(lat) || !isConcreteDoubleGetter(lon)) {
            rejectedClasses.add(locationClass)
            module.log(Log.WARN, tag, "TencentLocation getters mismatch: ${locationClass.name}")
            return
        }
        hookGetter(lat!!, isLatitude = true)
        hookGetter(lon!!, isLatitude = false)
    }

    private fun hookGetter(method: Method, isLatitude: Boolean) {
        if (!hookedGetters.add(method)) return
        runCatching {
            module.hook(method).intercept { chain ->
                LocationUtil.updateLocation()
                if (PreferencesUtil.getIsPlaying() != true) {
                    chain.proceed()
                } else {
                    val (lat, lon) = spoofedGcj02()
                    if (isLatitude) lat else lon
                }
            }
        }.onFailure {
            hookedGetters.remove(method)
            module.log(Log.ERROR, tag, "Hook TencentLocation getter failed: ${it.message}")
        }
    }

    /**
     * Returns the spoofed coordinate in GCJ-02, which is what the Tencent SDK
     * reports to the app. [LocationUtil] holds the value injected into the system
     * Location API (WGS-84 in AUTO mode), so it must be converted to GCJ-02 here.
     */
    private fun spoofedGcj02(): Pair<Double, Double> {
        val configuredTag = PreferencesUtil.getCoordinateSystemFor(LocationUtil.currentPackageName)
        val from = CoordinateAuto.injectionTarget(configuredTag)
        return CoordinateTransform.convert(
            LocationUtil.latitude,
            LocationUtil.longitude,
            from = from,
            to = CoordinateSystem.GCJ02,
        )
    }

    private fun findMethodRecursive(clazz: Class<*>, name: String): Method? {
        var current: Class<*>? = clazz
        while (current != null) {
            runCatching {
                return current.getDeclaredMethod(name).apply { isAccessible = true }
            }
            current = current.superclass
        }
        return clazz.methods.firstOrNull { it.name == name && it.parameterTypes.isEmpty() }
    }

    private fun isConcreteDoubleGetter(method: Method?): Boolean =
        method != null &&
            !Modifier.isAbstract(method.modifiers) &&
            !Modifier.isStatic(method.modifiers) &&
            method.parameterTypes.isEmpty() &&
            (method.returnType == java.lang.Double.TYPE || method.returnType == java.lang.Double::class.java)

    private companion object {
        const val TENCENT_LOCATION_MANAGER = "com.tencent.map.geolocation.sapp.TencentLocationManager"
    }
}
