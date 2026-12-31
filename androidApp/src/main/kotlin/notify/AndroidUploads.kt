package io.gitlab.marcosfariasdev.tyba.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.gitlab.marcosfariasdev.tyba.AndroidStart
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NEW_UPLOADS_SHOWN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UploadWork
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsText
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import java.util.concurrent.TimeUnit

/** What the periodic uploads schedule should do on its next preference change. */
internal sealed interface UploadsSchedule {
    data object Cancel : UploadsSchedule

    data class Periodic(val minutes: Long) : UploadsSchedule
}

internal fun uploadsSchedule(backgroundRefresh: Boolean, interval: BackgroundCheck): UploadsSchedule = if (backgroundRefresh) UploadsSchedule.Periodic(interval.minutes) else UploadsSchedule.Cancel

/** New-upload notifications, and a periodic background refresh while background refresh is on. */
object AndroidUploads {
    const val CHANNEL = "uploads"
    const val EXTRA_SOURCE = "tyba.source"
    const val EXTRA_ITEM = "tyba.itemId"
    private const val WORK = "uploads"
    private const val GROUP = "tyba.uploads"
    private const val SUMMARY_ID = 1

    /** The activity is on screen: the feed shows the new items, so nothing is posted. */
    @Volatile var inForeground: Boolean = false

    fun attach(context: Context, prefs: PrefStore, device: DeviceState, scope: CoroutineScope) {
        val app = context.applicationContext
        device.onNewUploads = { works -> if (!inForeground) post(app, works) }
        scope.launch {
            combine(prefs.pref(BackgroundRefreshPref), prefs.pref(BackgroundCheckPref)) { on, every -> on to every }.distinctUntilChanged().collect { (on, every) ->
                val wm = WorkManager.getInstance(app)
                when (val schedule = uploadsSchedule(on, every)) {
                    UploadsSchedule.Cancel -> wm.cancelUniqueWork(WORK).let {}

                    is UploadsSchedule.Periodic -> {
                        val request = PeriodicWorkRequestBuilder<UploadsWorker>(schedule.minutes, TimeUnit.MINUTES)
                            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
                        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
                    }
                }
            }
        }
    }

    private suspend fun post(context: Context, works: List<UploadWork>) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = NotificationManagerCompat.from(context)
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.uploads_channel), NotificationManager.IMPORTANCE_DEFAULT))
        for (work in works.take(NEW_UPLOADS_SHOWN)) {
            val item = work.firstUnseen
            val text = newUploadsText(work)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setContentTitle(newUploadsTitle(work))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setGroup(GROUP)
                .setAutoCancel(true)
                .setContentIntent(open(context, item))
                .build()
            val id = work.key?.let { "${it.source}/${it.seriesId}" } ?: "${item.source}/${item.itemId}"
            nm.notify(id.hashCode(), n)
        }
        val summary = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(newUploadsSummary(works.size))
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
        nm.notify(SUMMARY_ID, summary)
    }

    private fun open(context: Context, item: FeedItem): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction("tyba.open/${item.source}/${item.itemId}")
            .putExtra(EXTRA_SOURCE, item.source).putExtra(EXTRA_ITEM, item.itemId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** Whether the phone is charging; unknown counts as not charging. */
fun isCharging(context: Context): Boolean = context.getSystemService(BatteryManager::class.java)?.isCharging == true

/** One smart refresh round; the round's new uploads reach [AndroidUploads] through [DeviceState.onNewUploads]. */
class UploadsWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params),
    KoinComponent {
    override suspend fun doWork(): Result {
        get<AndroidStart>()
        val prefs = get<PrefStore>()
        val deviceSync = get<SyncService>()
        // why: the refresh waits for the other devices' feed only while sync runs, and in the background nothing else starts it
        // why: scheduled; a sync that cannot start only means no catch-up before the round; a cancellation (the worker stopped) is not caught
        if (prefs.prefValue(SyncOnPref) && get<NetworkPolicy>().syncNetworkVerdict().first() != NetworkVerdict.NONE) runCatchingContained { deviceSync.start() }
        get<DeviceState>().onBattery.value = !isCharging(applicationContext)
        get<FeedRepository>().refresh(RefreshMode.SMART, RefreshTrigger.BACKGROUND)
        // why: the system may freeze the process once this returns, with Telegram's library still connected
        if (!AndroidUploads.inForeground) get<Telegram>().rest()
        if ((!get<SyncHost>().deviceSyncAllowed.value || !AndroidUploads.inForeground) && !prefs.prefValue(SyncReachablePref)) runCatchingContained { deviceSync.stop() }
        return Result.success()
    }
}
