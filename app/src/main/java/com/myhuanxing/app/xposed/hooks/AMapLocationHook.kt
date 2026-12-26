package com.myhuanxing.app.xposed.hooks

import android.util.Log
import com.myhuanxing.app.data.CoordinateAuto
import com.myhuanxing.app.data.CoordinateSystem
import com.myhuanxing.app.data.CoordinateTransform
import com.myhuanxing.app.xposed.utils.LocationUtil
import com.myhuanxing.app.xposed.utils.PreferencesUtil
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

/**
 * AMap (高德) location SDK compatibility hook.
 *
 * AMap's own app and third-party AMap-SDK apps do not consume `android.location.Location`
 * directly for their blue dot / search / navigation: they use `com.amap.api.location.AMapLocation`,
 * delivered by `AMapLocationListener.onLocationChanged(AMapLocation)`. In high-accuracy mode the
 * SDK fuses GPS with Wi-Fi/cell network fixes, so hooking only the Android Location API leaves a
 * second, unspoofed coordinate path that oscillates: fake (system hook) -> real (AMap network fix)
 * -> fake (next system hook).
 *
 * Strategy (mirrors [TencentLocationHook], plus field-level rewriting so SDK internals that read
 * cached fields rather than getters see the same coordinate):
 *  1. Hook `AMapLocation.getLatitude` / `getLongitude` on the public SDK class and on any concrete
 *     implementation discovered through callbacks or `getLastKnownLocation()`.
 *  2. Hook `AMapLocationClient#setLocationListener` to wrap the listener's `onLocationChanged`,
 *     rewriting the `AMapLocation` argument's cached lat/lon fields before delivery.
 *  3. Hook `AMapLocationClient#getLastKnownLocation` to rewrite the cached fix as well.
 *
 * AMap's SDK reports GCJ-02, while [LocationUtil] holds the WGS-84 coordinate injected into the
 * Android Location API (AUTO mode), so the coordinate is converted to GCJ-02 here.
 *
 * Installed into every scoped app, independent of runtime mode; a no-op when no AMap SDK classes
 * are present and inactive whenever spoofing is stopped.
 */
internal class AMapLocationHook(
    private val module: XposedInterface,
    private val classLoader: ClassLoader,
    private val tag: String,
) {
    private val hookedGetters = ConcurrentHashMap.newKeySet<Method>()
    private val hookedCallbacks = ConcurrentHashMap.newKeySet<Method>()
    private val rejectedClasses = ConcurrentHashMap.newKeySet<Class<*>>()
    private val hookedClientMethods = ConcurrentHashMap.newKeySet<Method>()

    fun init() {
        var hooked = 0

        for (className in LOCATION_CLASSES) {
            val locationClass = runCatching {
                Class.forName(className, false, classLoader)
            }.getOrNull() ?: continue
            if (hookGetters(locationClass)) hooked++
        }

        val clientClass = runCatching {
            Class.forName(AMAP_LOCATION_CLIENT, false, classLoader)
        }.getOrNull()
        if (clientClass != null) {
            clientClass.declaredMethods
                .filter { it.name == "setLocationListener" || it.name == "getLastKnownLocation" }
                .forEach { method ->
                    if (!hookedClientMethods.add(method)) return@forEach
                    runCatching {
                        module.hook(method).intercept { chain ->
                            val listenerIndex = method.parameterTypes.indexOfFirst { isListenerType(it) }
                            if (listenerIndex >= 0) {
                                chain.args.getOrNull(listenerIndex)?.let { hookListener(it.javaClass) }
                            }
                            val result = chain.proceed()
                            if (result != null) {
                                rewriteLocationObject(result)
                            }
                            result
                        }
                        hooked++
                    }.onFailure {
                        hookedClientMethods.remove(method)
                        module.log(Log.ERROR, tag, "Hook AMapLocationClient#${method.name} failed: ${it.message}")
                    }
                }
        }

        module.log(Log.INFO, tag, "AMap compat: hooked $hooked entry point(s)")
    }

    private fun isListenerType(type: Class<*>): Boolean =
        type.name.contains("AMapLocationListener") || type.name.contains("LocationListener")

    private fun isAMapLocationType(type: Class<*>): Boolean =
        type.name.contains("AMapLocation") && !type.name.contains("Listener")

    /** Hooks `onLocationChanged` on the listener class hierarchy and rewrites its argument. */
    private fun hookListener(listenerClass: Class<*>) {
        var current: Class<*>? = listenerClass
        while (current != null) {
            current.declaredMethods.forEach { method ->
                if (method.name != "onLocationChanged" || method.parameterTypes.isEmpty()) return@forEach
                if (!isAMapLocationType(method.parameterTypes[0])) return@forEach
                hookCallback(method)
            }
            current = current.superclass
        }
    }

    private fun hookCallback(method: Method) {
        if (!hookedCallbacks.add(method)) return
        runCatching {
            module.hook(method).intercept { chain ->
                if (chain.args.isNotEmpty()) {
                    rewriteLocationObject(chain.args[0])
                }
                chain.proceed()
            }
        }.onFailure {
            hookedCallbacks.remove(method)
            module.log(Log.ERROR, tag, "Hook AMapLocationListener#onLocationChanged failed: ${it.message}")
        }
    }

    /** Rewrites cached coordinate fields and installs getter hooks on the concrete class. */
    private fun rewriteLocationObject(location: Any) {
        if (PreferencesUtil.getIsPlaying() != true) return
        LocationUtil.updateLocation()
        val (lat, lon) = spoofedGcj02()
        writeCoordinateFields(location, lat, lon)
        hookGetters(location.javaClass)
    }

    private fun hookGetters(locationClass: Class<*>): Boolean {
        if (rejectedClasses.contains(locationClass)) return false
        val lat = findMethodRecursive(locationClass, "getLatitude")
        val lon = findMethodRecursive(locationClass, "getLongitude")
        if (!isConcreteDoubleGetter(lat) || !isConcreteDoubleGetter(lon)) {
            rejectedClasses.add(locationClass)
            module.log(Log.WARN, tag, "AMapLocation getters mismatch: ${locationClass.name}")
            return false
        }
        hookGetter(lat!!, isLatitude = true)
        hookGetter(lon!!, isLatitude = false)
        return true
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
            module.log(Log.ERROR, tag, "Hook AMapLocation getter failed: ${it.message}")
        }
    }

    /**
     * Updates cached lat/lon fields on an `AMapLocation` instance so SDK internals that read
     * fields directly (e.g. Parcelable copy, reverse-geocoding cache) don't leak the real fix.
     */
    private fun writeCoordinateFields(location: Any, latitude: Double, longitude: Double) {
        var current: Class<*>? = location.javaClass
        var wroteLat = false
        var wroteLon = false
        while (current != null && !(wroteLat && wroteLon)) {
            current.declaredFields.forEach { field ->
                if (Modifier.isStatic(field.modifiers) || Modifier.isFinal(field.modifiers)) return@forEach
                if (field.type != java.lang.Double.TYPE && field.type != java.lang.Double::class.java) return@forEach
                when (field.name.lowercase()) {
                    "mlatitude", "latitude" -> if (!wroteLat) wroteLat = setDoubleField(location, field, latitude)
                    "mlongitude", "longitude" -> if (!wroteLon) wroteLon = setDoubleField(location, field, longitude)
                }
            }
            current = current.superclass
        }
    }

    private fun setDoubleField(target: Any, field: Field, value: Double): Boolean = runCatching {
        field.isAccessible = true
        field.set(target, value)
        true
    }.getOrDefault(false)

    /** Returns the spoofed coordinate in GCJ-02, which is what the AMap SDK reports. */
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
        const val AMAP_LOCATION_CLIENT = "com.amap.api.location.AMapLocationClient"
        val LOCATION_CLASSES = listOf(
            "com.amap.api.location.AMapLocation",
            "com.autonavi.amap.location.AMapLocation",
        )
    }
}
