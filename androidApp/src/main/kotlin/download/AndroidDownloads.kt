package io.gitlab.marcosfariasdev.tyba.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import io.gitlab.marcosfariasdev.tyba.notify.AndroidUploads
import io.gitlab.marcosfariasdev.tyba.notify.isCharging
import io.gitlab.marcosfariasdev.tyba.reach.Reachable
import io.gitlab.marcosfariasdev.tyba.reach.SyncNetworkMonitor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.watch.WatchSessionService
import io.gitlab.marcosfariasdev.tyba.webview.AndroidWebViewBackend
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import org.koin.core.Koin

/** The Android hooks of the process's library and download queue, which Koin builds once per process (ADR 0002). */
object AndroidDownloads {
    private var started = false

    /** Opens the library over [koin]'s core graph with its Android hooks attached; Koin's definition of `Library` (`androidModule`). */
    fun newLibrary(koin: Koin, context: Context): Library = koin.openLibrary(context.applicationContext).also {
        val device = koin.get<DeviceState>()
        device.webView = AndroidWebViewBackend(context.applicationContext)
        AndroidUploads.attach(context, it, device)
        Reachable.attach(context, it)
        WatchSessionService.attach(context, it.watchTogether)
        relayOnlyUnmetered(context.applicationContext, it)
        SyncNetworkMonitor.attach(context.applicationContext, it)
        device.onBattery.value = !isCharging(context.applicationContext)
    }

    // why: relaying spends this device's data for another one, so a phone relays only on an unmetered network (ADR 0007)
    private fun relayOnlyUnmetered(context: Context, library: Library) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        fun check() {
            library.syncHost.relayAllowed.value = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        }
        check()
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = check()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = check()
            override fun onLost(network: Network) = check()
        })
    }

    /** Starts [manager] once per process, shared by the activity and (004.5) the download worker. */
    @Synchronized fun start(context: Context, manager: DownloadManager): DownloadManager = manager.also {
        if (started) return@also
        started = true
        it.start()
        // why: a foreground worker keeps downloads alive in the background and resumes them after process death
        MainScope().launch {
            merge(it.pending(), it.busy).collect { pending ->
                if (pending) WorkManager.getInstance(context.applicationContext).enqueueUniqueWork("downloads", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<DownloadWorker>().build())
            }
        }
        // why: Wi-Fi-only archives wait for an unmetered network; re-check on every change
        context.applicationContext.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = it.kick()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = it.kick()
        })
    }
}
