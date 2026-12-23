package com.myhuanxing.app.xposed.hooks

import android.net.wifi.WifiInfo
import android.os.Build

/**
 * Builds the fake [WifiInfo] used by both the app-side and system-server Wi-Fi hooks.
 *
 * [WifiInfo.Builder] only exists from API 30, while the module supports API 29 (Android 10).
 * On API 29 the instance is created reflectively instead; if a ROM blocks that, the caller
 * receives `null` and falls back to the original value rather than throwing inside a hook.
 */
internal object WifiInfoFactory {

    fun create(ssid: String, bssid: String, rssi: Int, networkId: Int = 0): WifiInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return runCatching {
                WifiInfo.Builder()
                    .setBssid(bssid)
                    .setSsid(ssid.toByteArray())
                    .setRssi(rssi)
                    .setNetworkId(networkId)
                    .build()
            }.getOrNull()
        }
        return createLegacy(ssid, bssid, rssi, networkId)
    }

    private fun createLegacy(ssid: String, bssid: String, rssi: Int, networkId: Int): WifiInfo? =
        runCatching {
            val clazz = WifiInfo::class.java
            val info = clazz.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            setValue(info, ssid, "setSSID", String::class.java, listOf("mSSID"))
            setValue(info, bssid, "setBSSID", String::class.java, listOf("mBSSID"))
            setValue(info, rssi, "setRssi", Int::class.javaPrimitiveType!!, listOf("mRssi", "mRssiValue"))
            setValue(info, networkId, "setNetworkId", Int::class.javaPrimitiveType!!, listOf("mNetworkId"))
            info
        }.getOrNull()

    private fun setValue(
        target: Any,
        value: Any,
        setterName: String,
        paramType: Class<*>,
        fieldNames: List<String>,
    ) {
        val byMethod = runCatching {
            val setter = target.javaClass.getMethod(setterName, paramType)
            setter.invoke(target, value)
        }.isSuccess
        if (byMethod) return
        for (name in fieldNames) {
            val ok = runCatching {
                val field = target.javaClass.getDeclaredField(name)
                field.isAccessible = true
                field.set(target, value)
            }.isSuccess
            if (ok) return
        }
    }
}
