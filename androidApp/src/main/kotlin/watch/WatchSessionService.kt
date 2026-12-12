package io.gitlab.marcosfariasdev.tyba.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps an active watch session connected when the activity goes off screen. */
class WatchSessionService : Service() {
    private val scope = MainScope()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val watch = AndroidDownloads.library(applicationContext).watchTogether
        if (intent?.action == ACTION_LEAVE) {
            scope.launch {
                watch.end()
                stopSelf(startId)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            // why: even a join that fails immediately must let this service enter the foreground before stopping
            scope.launch {
                watch.active.first { it == null }
                stopSelf(startId)
            }
        }
        // why: an invitation and its session identity belong only to the current process
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.watch_session_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val leave = PendingIntent.getService(this, 0, Intent(this, WatchSessionService::class.java).setAction(ACTION_LEAVE), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(getString(R.string.watch_session_title))
            .setContentText(getString(R.string.watch_session_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, getString(R.string.watch_session_leave), leave)
            .build()
    }

    companion object {
        private const val CHANNEL = "watch-session"
        private const val NOTIFICATION_ID = 3
        private const val ACTION_LEAVE = "tyba.watch.leave"

        /** Attaches the foreground service to the process library's session lifetime. */
        fun attach(context: Context, watch: WatchTogether) {
            val app = context.applicationContext
            MainScope().launch {
                watch.active.map { it != null }.distinctUntilChanged().collect { active ->
                    val intent = Intent(app, WatchSessionService::class.java)
                    if (active) {
                        // why: Android can refuse a foreground start if the app goes to the background during a join
                        runCatching { ContextCompat.startForegroundService(app, intent) }
                    }
                }
            }
        }
    }
}
