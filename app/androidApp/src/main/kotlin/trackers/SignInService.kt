package io.gitlab.marcosfariasdev.tyba.trackers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirect
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects

/** [redirects] that keep the app running while the browser is in front (ADR 0005): Android may freeze an app that left the screen, and its socket would answer nobody. */
internal class SignInRedirects(private val context: Context, private val redirects: LoopbackRedirects) : LoopbackRedirects {
    override fun open(port: Int): LoopbackRedirect {
        val receiver = redirects.open(port)
        SignInService.start(context)
        return object : LoopbackRedirect by receiver {
            // why: the service ends with the sign-in and not with the wait, whose answer still has to be traded for the account
            override fun close() {
                receiver.close()
                SignInService.stop(context)
            }
        }
    }
}

/** Shows that a tracker sign-in waits for the browser. Of type shortService: Android ends it after three minutes, and the sign-in goes on without it. */
class SignInService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.sign_in_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(getString(R.string.sign_in_title))
            .setContentText(getString(R.string.sign_in_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .build()
        // why: Android 14 introduced the type; before it a service needs none
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0
        // why: Android refuses once the app is long off screen, and then the sign-in goes on without the service
        if (runCatching { ServiceCompat.startForeground(this, ID, notification, type) }.isFailure) stopSelf()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) = stopSelf()

    companion object {
        private const val CHANNEL = "sign-in"
        private const val ID = 4

        fun start(context: Context) {
            // why: not startForegroundService, which crashes the app when a sign-in that fails at once stops the service before it ran. The person
            // just tapped, so the app is on screen and may start it
            val _ = runCatching { context.startService(Intent(context, SignInService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SignInService::class.java))
        }
    }
}
