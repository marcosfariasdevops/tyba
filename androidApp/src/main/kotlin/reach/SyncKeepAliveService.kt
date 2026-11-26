package io.gitlab.marcosfariasdev.tyba.reach

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.notify.AndroidUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncNetworkVerdict
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps device sync (and relaying, ADR 0037) alive with the app off screen while "Keep this device reachable" is on (ADR 0038).
 * A foreground service of type connectedDevice, holding the multicast lock for a minute after start and after each network change, and a Wi-Fi lock only before Android 10; the sync service itself runs in the process as before.
 */
class SyncKeepAliveService : Service() {
    private var multicast: WifiManager.MulticastLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var multicastRelease: Job? = null
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = holdMulticast()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = holdMulticast()
    }
    private var watching = false
    private var verdictJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        watching = runCatching { getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(networkCallback) }.isSuccess
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val lib = AndroidDownloads.library(applicationContext)
        if (intent?.action == ACTION_STOP) {
            MainScope().launch { lib.set(SyncReachablePref, false) }
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = notification(paused = false)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(ID, notification)
        }
        verdictJob?.cancel()
        // why: the service stays while paused, since Android may refuse to start it again from the background
        verdictJob = MainScope().launch {
            lib.syncNetworkVerdict().collect { v ->
                if (v == NetworkVerdict.NONE) {
                    runCatching { lib.deviceSync.stop() }
                    releaseLocks()
                    getSystemService(NotificationManager::class.java)?.notify(ID, notification(paused = true))
                } else {
                    lib.deviceSync.dialManualOnly(v == NetworkVerdict.MANUAL_ONLY)
                    // why: after a reboot nothing else has started the library's sync, as no activity exists
                    runCatching { lib.deviceSync.start() }
                    acquireWifiLock()
                    holdMulticast()
                    getSystemService(NotificationManager::class.java)?.notify(ID, notification(paused = false))
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        verdictJob?.cancel()
        if (watching) runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(networkCallback) }
        releaseLocks()
        // why: with the activity on screen its own lifecycle owns sync; otherwise nothing else would stop it
        if (!AndroidUploads.inForeground) {
            val lib = AndroidDownloads.library(applicationContext)
            MainScope().launch { runCatching { lib.deviceSync.stop() } }
        }
        super.onDestroy()
    }

    private fun releaseLocks() {
        multicastRelease?.cancel()
        multicast?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
    }

    // why: since Android 10 a Wi-Fi lock does nothing for an app in the background, and low latency kept the radio awake while it did
    private fun acquireWifiLock() {
        if (Build.VERSION.SDK_INT >= 29) return
        val manager = applicationContext.getSystemService(WifiManager::class.java) ?: return

        @Suppress("DEPRECATION")
        val mode = WifiManager.WIFI_MODE_FULL
        if (wifi == null) wifi = manager.createWifiLock(mode, "tyba-reachable").apply { setReferenceCounted(false) }
        wifi?.acquire()
    }

    private fun holdMulticast() {
        val manager = applicationContext.getSystemService(WifiManager::class.java) ?: return
        if (multicast == null) multicast = manager.createMulticastLock("tyba-reachable").apply { setReferenceCounted(false) }
        multicast?.acquire()
        multicastRelease?.cancel()
        // why: mDNS finds and announces in the first seconds; afterwards the last and manual addresses keep dialing working
        multicastRelease = MainScope().launch {
            delay(MULTICAST_WINDOW_MILLIS)
            multicast?.takeIf { it.isHeld }?.release()
        }
    }

    private fun notification(paused: Boolean): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.reachable_channel), NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 0, Intent(this, SyncKeepAliveService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(getString(R.string.reachable_title))
            .setContentText(getString(if (paused) R.string.reachable_paused else R.string.reachable_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, getString(R.string.reachable_stop), stop)
            .build()
    }

    companion object {
        private const val CHANNEL = "reachable"
        private const val ID = 2
        private const val MULTICAST_WINDOW_MILLIS = 60_000L
        private const val ACTION_STOP = "tyba.reachable.stop"

        /** Starts the service; Android refuses from the background (outside a boot broadcast), so a refusal is ignored. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, SyncKeepAliveService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SyncKeepAliveService::class.java))
        }
    }
}
