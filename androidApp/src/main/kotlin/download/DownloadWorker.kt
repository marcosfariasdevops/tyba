package io.gitlab.marcosfariasdev.tyba.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import io.gitlab.marcosfariasdev.tyba.AndroidStart
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.takeWhile
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

@OptIn(FlowPreview::class)
class DownloadWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params),
    KoinComponent {
    override suspend fun doWork(): Result {
        get<AndroidStart>()
        // after a process death this recreates the manager, whose start() resumes queued rows
        val m = AndroidDownloads.start(applicationContext, get())
        setForeground(info(emptyList()))
        // why: sample throttles to one notification update per second
        combine(m.downloads(), m.pending()) { d, p -> d to p }.takeWhile { it.second }.sample(1000).collect { setForeground(info(it.first)) }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(emptyList())

    private fun info(all: List<DownloadEntry>): ForegroundInfo {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW))
        val running = all.filter { it.status == DownloadStatus.RUNNING }
        val title = when (running.size) {
            0 -> ctx.resources.getQuantityString(R.plurals.download_notification_title, 0, 0)
            1 -> ctx.getString(R.string.download_notification_one, running[0].title)
            else -> ctx.resources.getQuantityString(R.plurals.download_notification_title, running.size, running.size)
        }
        // why: a chapter has no byte total up front, so each row gives a fraction (pages or bytes) and the bar shows their mean
        val fractions = running.map {
            val pages = it.pageCount
            when {
                pages != null && pages > 0 -> it.pagesDone.toDouble() / pages
                else -> it.totalBytes?.takeIf { total -> total > 0 }?.let { total -> it.downloadedBytes.toDouble() / total }
            }
        }
        val known = running.isNotEmpty() && fractions.all { it != null }
        val fraction = if (known) fractions.filterNotNull().average() else 0.0
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setProgress(if (known) 1000 else 0, if (known) (fraction * 1000).toInt().coerceIn(0, 1000) else 0, !known)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private companion object {
        const val CHANNEL = "downloads"
        const val NOTIFICATION_ID = 4101
    }
}
