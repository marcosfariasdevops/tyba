@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.HandOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.OffScreenDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.OffScreenTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.downloadDoneTitle
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.core.Koin
import platform.BackgroundTasks.BGProcessingTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** The task that goes on with the downloads iOS stopped, which `Tyba/Info.plist` names too. */
private const val PROCESSING = "io.gitlab.marcosfariasdev.tyba.processing"
private const val MILLIS = 1_000

/** What the downloads hand to iOS now. */
// why: it begins before the app is off the screen, since iOS puts off a background transfer that an app asks for from there
internal val handOver = MutableStateFlow(HandOver.NOTHING)

/** True in the time that [PROCESSING] gives. */
private val atWork = MutableStateFlow(false)

/** Runs the queue off the screen; made with the app's graph. */
private lateinit var offScreen: OffScreenDownloads
private var mayAsk = false

private object SystemTime : OffScreenTime {
    override fun stayAwake(): () -> Unit = stayAwake("downloads")

    // why: with no end it is the largest double there is, which becomes the largest long
    override fun leftMillis(): Long = (UIApplication.sharedApplication.backgroundTimeRemaining * MILLIS).toLong()
}

/** Takes the time that iOS may give the downloads, for the Swift shell, before the app has started. */
public fun registerBackgroundWork() {
    mayAsk = BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(PROCESSING, usingQueue = dispatch_get_main_queue()) { task -> task?.let(::workIn) }
}

private fun workIn(task: BGTask) {
    startOffScreen()
    val work = MainScope().launch {
        atWork.value = true
        try {
            offScreen.work()
        } finally {
            atWork.value = false
            task.setTaskCompletedWithSuccess(true)
        }
    }
    task.expirationHandler = { work.cancel() }
}

/** Runs the queue while the app is [needed] and as long as iOS allows after that, and asks for more time when that was not enough. */
internal fun CoroutineScope.keepDownloading(koin: Koin, needed: Flow<Boolean>) {
    offScreen = OffScreenDownloads(koin.get<DownloadManager>(), SystemTime)
    val leaving = MutableStateFlow(UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateActive)
    onEvery(UIApplicationWillResignActiveNotification) { leaving.value = true }
    onEvery(UIApplicationDidBecomeActiveNotification) { leaving.value = false }
    launch {
        combine(leaving, koin.get<PlayerController>().engine.state, atWork, offScreen.ending) { left, player, working, ending ->
            when {
                ending -> HandOver.ALL
                left && !player.playing && !working -> HandOver.BEGUN
                else -> HandOver.NOTHING
            }
        }.collect { handOver.value = it }
    }
    launch { offScreen.run(needed, ::askForWork) }
}

/** Asks for time later, which iOS gives when it likes, mostly while the phone charges. It refuses where the app is a guest in another one. */
private fun askForWork() {
    if (!mayAsk) return
    BGTaskScheduler.sharedScheduler.submitTaskRequest(BGProcessingTaskRequest(PROCESSING).apply { setRequiresNetworkConnectivity(true) }, null)
}

private var onDelivered: () -> Unit = {}

/** iOS started or woke the app since its transfers ended, and waits for [done], for the Swift shell. */
public fun transfersEnded(done: () -> Unit) {
    onDelivered = done
    startOffScreen()
    offScreen.woken()
}

/** Tells iOS that the app has everything that [transfersEnded] was about. */
internal fun transfersDelivered(): Unit = dispatch_async(dispatch_get_main_queue()) {
    onDelivered()
    onDelivered = {}
}

/** Says that [entry] is there. iOS shows it only where the person allowed notifications. */
internal suspend fun notifyDownloaded(entry: DownloadEntry) {
    val content = UNMutableNotificationContent()
    content.setTitle(downloadDoneTitle())
    content.setBody(entry.title)
    UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(UNNotificationRequest.requestWithIdentifier("downloaded ${entry.source}/${entry.itemId}", content, null), null)
}
