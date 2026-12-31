package io.gitlab.marcosfariasdev.tyba.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import io.gitlab.marcosfariasdev.tyba.AndroidStart
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDownloads
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** What the progress notification says of the running downloads: how many, and the title of a single one it may name. */
internal data class DownloadTitle(val count: Int, val name: String?)

// why: a lock screen shows the notification to anyone, so a hidden row is out of the count and a blurred one is not named (docs/downloads.md)
internal fun downloadTitle(running: List<DownloadEntry>, gate: ContentGate): DownloadTitle {
    val shown = running.filter { gate.visibility(it) != ContentVisibility.HIDE }
    return DownloadTitle(shown.size, shown.singleOrNull()?.takeIf(gate::mayName)?.title)
}

/** What one update of the progress notification is drawn from. */
internal data class DownloadState(val running: List<DownloadEntry>, val pending: Boolean, val sharing: Boolean, val gate: ContentGate)

// why: the gate never completes, so it is combined before takeWhile, which ends the worker once nothing is pending
internal fun downloadStates(running: Flow<List<DownloadEntry>>, pending: Flow<Boolean>, sharing: Flow<Boolean>, gates: Flow<ContentGate>): Flow<DownloadState> = combine(running, pending, sharing, gates, ::DownloadState).takeWhile { it.pending }

/**
 * Runs [work], the worker's own, and calls [stopSharing] when it is cancelled because the system's time limit for its service ran out, which [stopReason] says.
 */
// why: without the service sharing would go on with no notification, and so no way to stop it from there (docs/torrents.md)
internal suspend fun <T> endingSharingAtTimeLimit(stopReason: () -> Int, stopSharing: suspend () -> Unit, work: suspend () -> T): T {
    var done = false
    try {
        return work().also { done = true }
    } finally {
        if (!done && stopReason() == WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT) withContext(NonCancellable) { stopSharing() }
    }
}

@OptIn(FlowPreview::class)
class DownloadWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params),
    KoinComponent {
    override suspend fun doWork(): Result {
        get<AndroidStart>()
        // after a process death this recreates the manager, whose start() resumes queued rows
        val m = AndroidDownloads.start(applicationContext, get(), get(AppScope))
        val torrents = get<TorrentDownloads>()
        val gates = get<ContentGatekeeper>().contentGate()
        setForeground(info(emptyList(), false))
        // why: sample throttles to one notification update per second
        endingSharingAtTimeLimit(::whyStopped, { torrents.stopSharing() }) {
            downloadStates(m.running(), m.pending(), torrents.sharing.map { it.isNotEmpty() }, gates).sample(1000).collect { setForeground(info(it.running, it.sharing, it.gate)) }
        }
        return Result.success()
    }

    // why: Android 11 and older give no reason, and have no such limit
    private fun whyStopped(): Int = if (Build.VERSION.SDK_INT >= 31) stopReason else WorkInfo.STOP_REASON_NOT_STOPPED

    override suspend fun getForegroundInfo(): ForegroundInfo = info(emptyList(), false)

    private fun info(running: List<DownloadEntry>, sharing: Boolean, gate: ContentGate = ContentGate()): ForegroundInfo {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW))
        val shown = downloadTitle(running, gate)
        val title = when {
            running.isEmpty() && sharing -> ctx.getString(R.string.sharing_notification)
            shown.name != null -> ctx.getString(R.string.download_notification_one, shown.name)
            else -> ctx.resources.getQuantityString(R.plurals.download_notification_title, shown.count, shown.count)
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
        val onlySharing = sharing && running.isEmpty()
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(if (onlySharing) android.R.drawable.stat_sys_upload else android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setProgress(if (known) 1000 else 0, if (known) (fraction * 1000).toInt().coerceIn(0, 1000) else 0, !known && !onlySharing)
        if (sharing) n.addAction(0, ctx.getString(R.string.sharing_notification_stop), PendingIntent.getBroadcast(ctx, 0, Intent(ctx, StopSharingReceiver::class.java), PendingIntent.FLAG_IMMUTABLE))
        return ForegroundInfo(NOTIFICATION_ID, n.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private companion object {
        const val CHANNEL = "downloads"
        const val NOTIFICATION_ID = 4101
    }
}
