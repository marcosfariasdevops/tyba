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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.gitlab.marcosfariasdev.tyba.AndroidStart
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.notify.AndroidUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.reportingScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

/**
 * Keeps device sync (and relaying, ADR 0007) alive with the app off screen while "Keep this device reachable" is on (ADR 0007).
 * A foreground service of type connectedDevice, holding the multicast lock for a minute after start and after each network change (no Wi-Fi lock: it does nothing in the background since Android 10); the sync service itself runs in the process as before.
 */
class SyncKeepAliveService : Service() {
    private val scope = reportingScope(Dispatchers.Main)
    private var multicast: WifiManager.MulticastLock? = null
    private var multicastRelease: Job? = null
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = holdMulticast()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = holdMulticast()
    }
    private var watching = false
    private var verdictJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        // why: holdMulticast and releaseLocks share the lock and its release job; the callback runs on the main thread with the rest, not on the connectivity thread
        val main = Handler(Looper.getMainLooper())
        watching = runCatching { getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(networkCallback, main) }.isSuccess
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        get<AndroidStart>()
        val deviceSync = get<SyncService>()
        if (intent?.action == ACTION_STOP) {
            get<CoroutineScope>(AppScope).launch { get<PrefStore>().set(SyncReachablePref, false) }
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = notification(paused = false)
        startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        verdictJob?.cancel()
        // why: the service stays while paused, since Android may refuse to start it again from the background
        verdictJob = scope.launch {
            get<NetworkPolicy>().syncNetworkVerdict().collect { v ->
                val paused = v == NetworkVerdict.NONE
                // why: loop-bound (the verdict collector); a step that fails must not end it, or sync would stay on a network it may not use; a cancellation is not caught
                runCatchingContained {
                    if (paused) {
                        deviceSync.stop()
                    } else {
                        deviceSync.dialManualOnly(v == NetworkVerdict.MANUAL_ONLY)
                        // why: after a reboot nothing else has started device sync, as no activity exists
                        deviceSync.start()
                    }
                }.onFailure { CrashReports.error("reachable", it) }
                runCatchingContained {
                    if (paused) releaseLocks() else holdMulticast()
                    getSystemService(NotificationManager::class.java)?.notify(ID, notification(paused))
                }.onFailure { CrashReports.error("reachable", it) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (watching) runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(networkCallback) }
        releaseLocks()
        // why: with the activity on screen its own lifecycle owns sync; otherwise nothing else would stop it
        if (!AndroidUploads.inForeground) {
            val deviceSync = get<SyncService>()
            get<CoroutineScope>(AppScope).launch { runCatchingContained { deviceSync.stop() } }
        }
        super.onDestroy()
    }

    private fun releaseLocks() {
        multicastRelease?.cancel()
        multicast?.takeIf { it.isHeld }?.release()
    }

    private fun holdMulticast() {
        val manager = applicationContext.getSystemService(WifiManager::class.java) ?: return
        if (multicast == null) multicast = manager.createMulticastLock("tyba-reachable").apply { setReferenceCounted(false) }
        multicast?.acquire()
        multicastRelease?.cancel()
        // why: mDNS finds and announces in the first seconds; afterwards the last and manual addresses keep dialing working
        multicastRelease = scope.launch {
            delay(MULTICAST_WINDOW_MILLIS)
            multicast?.takeIf { it.isHeld }?.release()
        }
    }

    private fun notification(paused: Boolean): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.reachable_channel), NotificationManager.IMPORTANCE_LOW))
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
