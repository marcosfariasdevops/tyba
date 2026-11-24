package io.gitlab.marcosfariasdev.tyba.reach

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.notify.AndroidUploads
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Keeps device sync (and relaying, ADR 0037) alive with the app off screen while "Keep this device reachable" is on (ADR 0038).
 * A foreground service of type connectedDevice, holding the multicast and Wi-Fi locks; the sync service itself runs in the process as before.
 */
class SyncKeepAliveService : Service() {
    private var multicast: WifiManager.MulticastLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val lib = AndroidDownloads.library(applicationContext)
        if (intent?.action == ACTION_STOP) {
            MainScope().launch { lib.set(SyncReachablePref, false) }
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = notification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(ID, notification)
        acquireLocks()
        // why: after a reboot nothing else has started the library's sync, as no activity exists
        MainScope().launch { runCatching { lib.deviceSync.start() } }
        return START_STICKY
    }

    override fun onDestroy() {
        multicast?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
        // why: with the activity on screen its own lifecycle owns sync; otherwise nothing else would stop it
        if (!AndroidUploads.inForeground) {
            val lib = AndroidDownloads.library(applicationContext)
            MainScope().launch { runCatching { lib.deviceSync.stop() } }
        }
        super.onDestroy()
    }

    private fun acquireLocks() {
        val manager = applicationContext.getSystemService(WifiManager::class.java) ?: return
        if (multicast == null) multicast = manager.createMulticastLock("tyba-reachable").apply { setReferenceCounted(false) }
        if (wifi == null) {
            // why: low latency keeps the radio awake in the cases Android honours it; before API 29 only the high-performance mode exists
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifi = manager.createWifiLock(mode, "tyba-reachable").apply { setReferenceCounted(false) }
        }
        multicast?.acquire()
        wifi?.acquire()
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.reachable_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 0, Intent(this, SyncKeepAliveService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(getString(R.string.reachable_title))
            .setContentText(getString(R.string.reachable_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, getString(R.string.reachable_stop), stop)
            .build()
    }

    companion object {
        private const val CHANNEL = "reachable"
        private const val ID = 2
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
