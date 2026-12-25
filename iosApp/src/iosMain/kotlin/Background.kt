@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.HandOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.OffScreenDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.OffScreenTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.Koin
import org.koin.mp.KoinPlatform
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGProcessingTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskRequest
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceBatteryState
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

/** The task that goes on with the downloads iOS stopped, which `Tyba/Info.plist` names too. */
private const val PROCESSING = "io.gitlab.marcosfariasdev.tyba.processing"

/** The task that looks for new uploads, which `Tyba/Info.plist` names too. */
private const val REFRESH = "io.gitlab.marcosfariasdev.tyba.refresh"
private const val MILLIS = 1_000
private const val NETWORK_WAIT_MILLIS = 2_000L
private const val ENDING_MILLIS = 3_000L
private const val SECONDS_PER_MINUTE = 60.0

/** What the downloads hand to iOS now. */
// why: it begins before the app is off the screen, since iOS puts off a background transfer that an app asks for from there
internal val handOver = MutableStateFlow(HandOver.NOTHING)

/** True in the time that [PROCESSING] gives. */
private val atWork = MutableStateFlow(false)

/** Runs the queue off the screen; made with the app's graph. */
private lateinit var offScreen: OffScreenDownloads
private var mayAsk = false
private var mayRefresh = false

private object SystemTime : OffScreenTime {
    override fun stayAwake(): () -> Unit = stayAwake("downloads")

    // why: with no end it is the largest double there is, which becomes the largest long
    override fun leftMillis(): Long = (UIApplication.sharedApplication.backgroundTimeRemaining * MILLIS).toLong()
}

/** Takes the time that iOS may give, and the taps on notifications, for the Swift shell, before the app has started. */
public fun registerBackgroundWork() {
    listenForTaps()
    mayRefresh = BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(REFRESH, usingQueue = dispatch_get_main_queue()) { task -> task?.let(::refreshIn) }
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

/** Keeps a refresh asked for while background refresh is on. One that waits already keeps its time, or each start of the app would put it off. */
internal fun CoroutineScope.keepRefreshing(prefs: PrefStore) = launch {
    var first = true
    combine(prefs.pref(BackgroundRefreshPref), prefs.pref(BackgroundCheckPref)) { on, every -> every.takeIf { on } }.distinctUntilChanged().collect { every ->
        if (every == null) {
            BGTaskScheduler.sharedScheduler.cancelTaskRequestWithIdentifier(REFRESH)
        } else if (!first || !isRefreshAsked()) {
            askForRefresh(every)
        }
        first = false
    }
}

private suspend fun isRefreshAsked(): Boolean = suspendCancellableCoroutine { answer ->
    BGTaskScheduler.sharedScheduler.getPendingTaskRequestsWithCompletionHandler { requests -> answer.resume(requests.orEmpty().any { (it as? BGTaskRequest)?.identifier == REFRESH }) }
}

private fun askForRefresh(every: BackgroundCheck) {
    if (!mayRefresh) return
    BGTaskScheduler.sharedScheduler.submitTaskRequest(
        BGAppRefreshTaskRequest(REFRESH).apply { setEarliestBeginDate(NSDate.dateWithTimeIntervalSinceNow(every.minutes * SECONDS_PER_MINUTE)) },
        null,
    )
}

/** One round in the half minute that iOS gives, which posts what it finds ([notifyUploads]). */
private fun refreshIn(task: BGTask) {
    startOffScreen()
    val koin = KoinPlatform.getKoin()
    val feed = koin.get<FeedRepository>()
    val scope = MainScope()
    var ended = false
    fun end(whole: Boolean) {
        if (!ended) task.setTaskCompletedWithSuccess(whole)
        ended = true
        scope.cancel()
    }
    scope.launch {
        var whole = false
        try {
            val prefs = koin.get<PrefStore>()
            if (prefs.prefValue(BackgroundRefreshPref)) {
                // why: before the round, so that one iOS cuts short is followed by another
                askForRefresh(prefs.prefValue(BackgroundCheckPref))
                koin.get<DeviceState>().onBattery.value = isOnBattery()
                // why: until iOS says what the network is, it counts as mobile data
                withTimeoutOrNull(NETWORK_WAIT_MILLIS) { networkKnown.first { it } }
                val syncs = prefs.prefValue(SyncOnPref) && koin.get<NetworkPolicy>().syncNetworkVerdict().first() != NetworkVerdict.NONE
                val round = suspend { feed.refresh(RefreshMode.SMART, RefreshTrigger.BACKGROUND) }
                if (syncs) offScreenSync.during(round) else round()
            }
            whole = true
        } finally {
            end(whole)
        }
    }
    task.expirationHandler = {
        // why: a stopped round keeps and posts what it found, and iOS ends an app that takes more than a few seconds for that
        feed.stopRefresh()
        scope.launch {
            delay(ENDING_MILLIS)
            end(whole = false)
        }
    }
}

private fun isOnBattery(): Boolean = UIDevice.currentDevice.run {
    setBatteryMonitoringEnabled(true)
    batteryState != UIDeviceBatteryState.UIDeviceBatteryStateCharging && batteryState != UIDeviceBatteryState.UIDeviceBatteryStateFull
}
