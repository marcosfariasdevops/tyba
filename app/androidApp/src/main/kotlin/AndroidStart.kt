package io.gitlab.marcosfariasdev.tyba

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.gitlab.marcosfariasdev.tyba.notify.AndroidUploads
import io.gitlab.marcosfariasdev.tyba.notify.isCharging
import io.gitlab.marcosfariasdev.tyba.reach.Reachable
import io.gitlab.marcosfariasdev.tyba.reach.SyncNetworkMonitor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.trackMetered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.startAppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.watch.WatchSessionService
import io.gitlab.marcosfariasdev.tyba.webview.AndroidWebViewBackend
import kotlinx.coroutines.CoroutineScope

/**
 * The process's Android start: the stored proxy, resolver and tunnel applied before the first request, then the platform's hooks on the
 * graph (the metered network, the WebView, new-upload notifications, the keep-alive and watch session services, the sync host's network).
 * Koin builds it once ([androidModule]); every entry point (the activity, the workers, the services, the boot receiver) gets it before
 * the rest of the graph, so whichever one starts the process runs it.
 */
class AndroidStart internal constructor(
    context: Context,
    appNetwork: AppNetwork,
    tunnelControl: TunnelControl,
    network: NetworkPreferences,
    device: DeviceState,
    prefs: PrefStore,
    syncHost: SyncHost,
    watchTogether: WatchTogether,
    scope: CoroutineScope,
) {
    init {
        val app = context.applicationContext
        startAppNetwork(appNetwork, tunnelControl, network)
        trackMetered(app, device)
        device.webView = AndroidWebViewBackend(app)
        AndroidUploads.attach(app, prefs, device, scope)
        Reachable.attach(app, prefs, scope)
        WatchSessionService.attach(app, watchTogether, scope)
        relayOnlyUnmetered(app, syncHost)
        SyncNetworkMonitor.attach(app, syncHost)
        device.onBattery.value = !isCharging(app)
    }
}

// why: relaying spends this device's data for another one, so a phone relays only on an unmetered network (ADR 0007)
private fun relayOnlyUnmetered(context: Context, syncHost: SyncHost) {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    fun check() {
        syncHost.relayAllowed.value = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }
    check()
    cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = check()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = check()
        override fun onLost(network: Network) = check()
    })
}
