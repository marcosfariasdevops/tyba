package io.gitlab.marcosfariasdev.tyba.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** The download queue's Android side: started once per process, kept alive by a worker, and nudged when the network changes. */
object AndroidDownloads {
    private var started = false

    /** Starts [manager] once per process, shared by the activity and (004.5) the download worker; [scope] lives as long as the process. */
    @Synchronized fun start(context: Context, manager: DownloadManager, scope: CoroutineScope): DownloadManager = manager.also {
        if (started) return@also
        started = true
        it.start()
        // why: a foreground worker keeps downloads alive in the background and resumes them after process death
        scope.launch {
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
