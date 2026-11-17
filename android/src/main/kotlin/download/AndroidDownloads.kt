package io.gitlab.marcosfariasdev.tyba.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.openLibrary

/** Process singletons shared by the activity and (004.5) the download worker. */
object AndroidDownloads {
    private var library: Library? = null
    private var manager: DownloadManager? = null

    @Synchronized fun library(context: Context): Library = library ?: openLibrary(context.applicationContext).also { library = it }

    @Synchronized fun get(context: Context): DownloadManager = manager ?: DownloadManager(library(context), AndroidDownloadHost(context.applicationContext)).also {
        manager = it
        it.start()
        // why: Wi-Fi-only archives wait for an unmetered network; re-check on every change
        context.applicationContext.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = it.kick()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = it.kick()
        })
    }
}
