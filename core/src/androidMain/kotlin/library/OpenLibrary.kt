package io.gitlab.marcosfariasdev.tyba.core.library

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.core.sync.MdnsDiscovery

public fun openLibrary(context: Context): Library {
    val app = context.applicationContext
    return Library(Room.databaseBuilder<TybaDatabase>(app, app.getDatabasePath("tyba.db").absolutePath).tyba(), cacheDir = app.cacheDir).withNetwork().also {
        trackMetered(app, it)
        it.syncDiscovery = androidDiscovery(app)
        it.platformDeviceName = Settings.Global.getString(app.contentResolver, "device_name")?.takeIf { n -> n.isNotBlank() } ?: Build.MODEL
        it.platformDescription = "Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER.replaceFirstChar { c -> c.uppercase() }} ${Build.MODEL}"
        it.appVersion = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
    }
}

// why: Android drops multicast packets unless an app holds a multicast lock, and mDNS is multicast
private fun androidDiscovery(app: Context): MdnsDiscovery {
    val wifi = app.getSystemService(WifiManager::class.java)
    val lock = wifi?.createMulticastLock("tyba-sync")?.apply { setReferenceCounted(false) }
    return MdnsDiscovery(beforeStart = { lock?.acquire() }, afterStop = { lock?.release() })
}

private fun trackMetered(app: Context, library: Library) {
    app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            library.metered.value = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
        override fun onLost(network: Network) { library.metered.value = false }
    })
}
