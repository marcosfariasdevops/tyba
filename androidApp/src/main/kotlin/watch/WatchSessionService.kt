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
import io.gitlab.marcosfariasdev.tyba.AndroidStart
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.reportingScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import java.util.UUID

internal class WatchNotificationTarget(val session: ActiveWatch) {
    val token: String = UUID.randomUUID().toString()

    fun match(identifier: String?, current: ActiveWatch?): ActiveWatch? = session.takeIf { token == identifier && it === current }
}

/** Keeps an active watch session connected when the activity goes off screen. */
class WatchSessionService : Service() {
    private val scope = reportingScope(Dispatchers.Main)
    private var stopWhenClosed: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        get<AndroidStart>()
        val watch = get<WatchTogether>()
        val target = notificationTarget?.takeIf { it.session === watch.active.value }
        if (intent?.action == ACTION_LEAVE) {
            val expected = target?.match(intent.identifier, watch.active.value) as? ActiveWatch.Guesting
            if (expected != null) scope.launch { watch.end(expected) }
        } else {
            // why: even a join that fails immediately must let this service enter the foreground before stopping
            startForeground(NOTIFICATION_ID, notification(target), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        }
        stopWhenClosed?.cancel()
        stopWhenClosed = scope.launch {
            watch.active.first { it == null || it !== target?.session }
            stopSelf(startId)
        }
        // why: an invitation and its session identity belong only to the current process
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(target: WatchNotificationTarget?): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.watch_session_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(getString(R.string.watch_session_title))
            .setContentText(getString(R.string.watch_session_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
        if (target != null) builder.addAction(0, getString(R.string.watch_session_leave), leaveAction(target))
        return builder.build()
    }

    private fun leaveAction(target: WatchNotificationTarget): PendingIntent = when (target.session) {
        is ActiveWatch.Hosting -> PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setAction(ACTION_CONFIRM_END).setIdentifier(target.token),
            PendingIntent.FLAG_IMMUTABLE,
        )

        is ActiveWatch.Guesting -> PendingIntent.getService(
            this,
            0,
            Intent(this, WatchSessionService::class.java).setAction(ACTION_LEAVE).setIdentifier(target.token),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val CHANNEL = "watch-session"
        private const val NOTIFICATION_ID = 3
        private const val ACTION_LEAVE = "tyba.watch.leave"
        internal const val ACTION_CONFIRM_END = "tyba.watch.confirmEnd"

        // why: the service, activity and session collector all access this on the Android main thread
        private var notificationTarget: WatchNotificationTarget? = null

        internal fun creatorForEndRequest(identifier: String?, watch: WatchTogether): ActiveWatch.Hosting? = notificationTarget?.match(identifier, watch.active.value) as? ActiveWatch.Hosting

        /** Attaches the foreground service to the process library's session lifetime. */
        fun attach(context: Context, watch: WatchTogether, scope: CoroutineScope) {
            val app = context.applicationContext
            scope.launch {
                watch.active.collect { active ->
                    notificationTarget = active?.let(::WatchNotificationTarget)
                    if (active != null) {
                        // why: Android can refuse a foreground start if the app goes to the background during a join
                        runCatching { ContextCompat.startForegroundService(app, Intent(app, WatchSessionService::class.java)) }
                    }
                }
            }
        }
    }
}
