package com.myhuanxing.app.xposed.hooks

import com.myhuanxing.app.xposed.utils.PreferencesUtil

internal data class WifiIdentity(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val targetApps: Set<String>
) {
    fun targets(packageName: String): Boolean = packageName in targetApps
}

/**
 * Shared runtime gate for system-server and app-process Wi-Fi identity hooks.
 *
 * Hook installation and module scope only determine where interception is available. Actual
 * replacement remains disabled unless location spoofing and the dedicated Wi-Fi identity option
 * are both enabled.
 *
 * Reads go through [PreferencesUtil], which caches the parsed target-app set and validates
 * every value; this is called on every `getConnectionInfo` / `getScanResults`, including inside
 * `system_server`, so it must stay allocation-light.
 */
internal object WifiIdentityHookPolicy {
    /** Reads the current preference snapshot used by the calling hook process. */
    fun readActiveIdentity(): WifiIdentity? = runCatching {
        if (!shouldSpoof(
                isPlaying = PreferencesUtil.getIsPlaying(),
                wifiIdentityEnabled = PreferencesUtil.getEnableWifiIdentity()
            )
        ) {
            return@runCatching null
        }

        WifiIdentity(
            ssid = PreferencesUtil.getWifiSsid(),
            bssid = PreferencesUtil.getWifiBssid(),
            rssi = PreferencesUtil.getWifiRssi(),
            targetApps = PreferencesUtil.getTargetApps(),
        )
    }.getOrNull()

    internal fun shouldSpoof(
        isPlaying: Boolean?,
        wifiIdentityEnabled: Boolean
    ): Boolean = isPlaying == true && wifiIdentityEnabled

    /**
     * Wi-Fi service calls pass the caller package first and the optional attribution tag second.
     * Only the package identifies target membership.
     */
    internal fun targetsSystemWifiCaller(
        args: List<Any?>?,
        targetApps: Set<String>
    ): Boolean {
        val callingPackage = args?.firstOrNull() as? String ?: return false
        return callingPackage in targetApps
    }
}
