package io.gitlab.marcosfariasdev.tyba.reach

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetwork

/** Feeds the system's network and battery saver state to device sync (docs/sync.md), as the [SyncHost]'s `network`. */
object SyncNetworkMonitor {
    private var attached: Pair<Context, SyncHost>? = null

    fun attach(context: Context, syncHost: SyncHost) {
        if (attached != null) return
        val app = context.applicationContext
        attached = app to syncHost
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        val _ = runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = recheck()
                override fun onLost(network: Network) = recheck()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = recheck()
            })
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        val wifiCallback = if (Build.VERSION.SDK_INT >= 31) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onAvailable(network: Network) = recheck()
                override fun onLost(network: Network) = recheck()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = recheck()
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = recheck()
                override fun onLost(network: Network) = recheck()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = recheck()
            }
        }
        val _ = runCatching { cm.registerNetworkCallback(request, wifiCallback) }
        val _ = runCatching {
            ContextCompat.registerReceiver(
                app,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) = recheck()
                },
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        recheck()
    }

    /** Reads everything again; for after the location permission is granted, which is what unlocks the Wi-Fi name. */
    fun recheck() {
        val (context, syncHost) = attached ?: return
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        val default = cm.getNetworkCapabilities(cm.activeNetwork)
        var unmetered = default?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        var wifi: String? = null

        // why: allNetworks is deprecated, but a network callback has no one-shot read of every network, which is what this snapshot needs
        @Suppress("DEPRECATION")
        val wifiNetworks = runCatching { cm.allNetworks.filter { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true } }.getOrDefault(emptyList())
        for (n in wifiNetworks) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            // why: under a VPN the default network is the VPN, so its metering says nothing about the Wi-Fi under it
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) unmetered = true
            wifi = wifi ?: ssidOf(context, caps)
        }
        val power = context.getSystemService(PowerManager::class.java)
        syncHost.network.value = SyncNetwork(
            connected = default != null,
            unmetered = unmetered,
            vpn = default?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            wifi = wifi,
            powerSave = power?.isPowerSaveMode == true,
        )
    }

    private fun ssidOf(context: Context, caps: NetworkCapabilities): String? {
        val raw = if (Build.VERSION.SDK_INT >= 31) {
            (caps.transportInfo as? WifiInfo)?.ssid
        } else {
            // why: before API 31 NetworkCapabilities carries no WifiInfo, so the deprecated WifiManager.connectionInfo is the one way to the SSID
            @Suppress("DEPRECATION")
            runCatching { context.getSystemService(WifiManager::class.java)?.connectionInfo?.ssid }.getOrNull()
        }
        val name = raw?.trim()?.removeSurrounding("\"")?.trim()
        return name?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }
    }
}
