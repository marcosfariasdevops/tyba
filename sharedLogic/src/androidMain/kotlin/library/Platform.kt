package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WireproxyTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MdnsDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import java.io.File

/** Android's facts for device sync: mDNS under a multicast lock, the device's name and model, and the app's version. */
public fun androidSyncHost(context: Context): SyncHost {
    val app = context.applicationContext
    return SyncHost(
        androidDiscovery(app),
        Settings.Global.getString(app.contentResolver, "device_name")?.takeIf { n -> n.isNotBlank() } ?: Build.MODEL,
        "Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER.replaceFirstChar { c -> c.uppercase() }} ${Build.MODEL}",
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull(),
    )
}

/** Android's WireGuard client over the bundled wireproxy (ADR 0009). */
public fun androidTunnel(context: Context): Tunnel {
    val app = context.applicationContext
    return WireproxyTunnel({ File(app.applicationInfo.nativeLibraryDir, "libwireproxy.so").takeIf { it.canExecute() } }, File(app.noBackupFilesDir, "tunnel"))
}

// why: Android drops multicast packets unless an app holds a multicast lock, and mDNS is multicast
private fun androidDiscovery(app: Context): MdnsDiscovery {
    val wifi = app.getSystemService(WifiManager::class.java)
    val lock = wifi?.createMulticastLock("tyba-sync")?.apply { setReferenceCounted(false) }
    return MdnsDiscovery(beforeStart = { lock?.acquire() }, afterStop = { lock?.release() })
}

/** Sets [DeviceState.metered] from the default network as it changes. */
public fun trackMetered(context: Context, device: DeviceState) {
    context.applicationContext.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            device.metered.value = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
        override fun onLost(network: Network) {
            device.metered.value = false
        }
    })
}
