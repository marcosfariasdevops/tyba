package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WireproxyTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MdnsDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import org.koin.core.Koin
import java.io.File

/** Android's [Library] over the core graph, with its sync host and WireGuard tunnel, setting [DeviceState.metered] from the network. */
public fun Koin.openLibrary(context: Context): Library {
    val app = context.applicationContext
    val host = SyncHost(
        androidDiscovery(app),
        Settings.Global.getString(app.contentResolver, "device_name")?.takeIf { n -> n.isNotBlank() } ?: Build.MODEL,
        "Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER.replaceFirstChar { c -> c.uppercase() }} ${Build.MODEL}",
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull(),
    )
    return newLibrary(host, WireproxyTunnel({ File(app.applicationInfo.nativeLibraryDir, "libwireproxy.so").takeIf { it.canExecute() } }, File(app.noBackupFilesDir, "tunnel"))).also { trackMetered(app, get()) }
}

// why: Android drops multicast packets unless an app holds a multicast lock, and mDNS is multicast
private fun androidDiscovery(app: Context): MdnsDiscovery {
    val wifi = app.getSystemService(WifiManager::class.java)
    val lock = wifi?.createMulticastLock("tyba-sync")?.apply { setReferenceCounted(false) }
    return MdnsDiscovery(beforeStart = { lock?.acquire() }, afterStop = { lock?.release() })
}

private fun trackMetered(app: Context, device: DeviceState) {
    app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            device.metered.value = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
        override fun onLost(network: Network) {
            device.metered.value = false
        }
    })
}
