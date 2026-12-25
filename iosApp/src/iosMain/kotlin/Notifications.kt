@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NEW_UPLOADS_SHOWN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UploadWork
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.downloadDoneTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsText
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsTitle
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.Koin
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val SOURCE = "source"
private const val ITEM = "item"
private const val UPLOADS = "uploads"
private val QUIET = 5.minutes

private data class ItemId(val source: String, val itemId: String)

/** The item whose notification was tapped, until the app can open it. */
private val tapped = MutableStateFlow<ItemId?>(null)

// why: the centre keeps no reference of its own
private val taps = object : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(center: UNUserNotificationCenter, didReceiveNotificationResponse: UNNotificationResponse, withCompletionHandler: () -> Unit) {
        val info = didReceiveNotificationResponse.notification.request.content.userInfo
        val source = info[SOURCE] as? String
        val item = info[ITEM] as? String
        if (source != null && item != null) tapped.value = ItemId(source, item)
        withCompletionHandler()
    }
}

/** Hears of a tap on a notification, also of the one that starts the app, which iOS tells only who listens before the app has started. */
internal fun listenForTaps() {
    UNUserNotificationCenter.currentNotificationCenter().delegate = taps
}

/** Opens each tapped item once the app is unlocked (ADR 0012). */
internal fun CoroutineScope.openTapped(koin: Koin, host: SyncHost, lock: AppLock) = launch {
    tapped.filterNotNull().collect { id ->
        tapped.value = null
        // why: the lock closes as the app comes back, and iOS does not say that the tap arrives after that
        host.onScreen.first { it }
        lock.whenOpen { launch { itemOf(koin, id)?.let(koin.get<PlayerUi>()::open) } }
    }
}

private suspend fun itemOf(koin: Koin, id: ItemId) = (koin.get<FeedRepository>().item(id.source, id.itemId) ?: koin.get<DownloadManager>().downloads().first().firstOrNull { it.source == id.source && it.itemId == id.itemId })?.toPlayItem()

/** Asks once, as Android does: at the first download, and when the person turns on the notifications of new uploads. [onAnswer] hears on the main thread that they answered. */
internal fun CoroutineScope.askToNotify(koin: Koin, onAnswer: () -> Unit) {
    fun ask() = UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> dispatch_async(dispatch_get_main_queue(), onAnswer) }
    launch {
        koin.get<DownloadManager>().busy.first { it }
        ask()
    }
    launch {
        koin.get<PrefStore>().pref(NewUploadsPref).first { it }
        ask()
    }
}

/** Says that [entry] is there, by its name when [gatekeeper] shows it. iOS shows it only where the person allowed notifications. */
internal suspend fun notifyDownloaded(entry: DownloadEntry, gatekeeper: ContentGatekeeper) = post("downloaded ${entry.source}/${entry.itemId}", downloadDoneTitle(), entry.title.takeIf { gatekeeper.contentGate().first().mayName(entry) }, ItemId(entry.source, entry.itemId))

private var sounded: TimeMark? = null

/** Whether new uploads may make a sound now: a round finds them bit by bit, and only its first ones do. */
private fun maySound(): Boolean {
    if (sounded?.let { it.elapsedNow() < QUIET } == true) return false
    sounded = TimeSource.Monotonic.markNow()
    return true
}

/** The notifications of [works], as on Android; iOS puts them in one group. */
internal suspend fun notifyUploads(works: List<UploadWork>) {
    works.take(NEW_UPLOADS_SHOWN).forEachIndexed { i, work ->
        val item = work.firstUnseen
        val id = work.key?.let { "${it.source}/${it.seriesId}" } ?: "${item.source}/${item.itemId}"
        post(id, newUploadsTitle(work), newUploadsText(work), ItemId(item.source, item.itemId), UPLOADS, sounds = i == 0 && maySound())
    }
    if (works.size > NEW_UPLOADS_SHOWN) post(UPLOADS, newUploadsSummary(works.size), null, null, UPLOADS, sounds = false)
}

private fun post(id: String, title: String, text: String?, opens: ItemId?, group: String? = null, sounds: Boolean = true) {
    val content = UNMutableNotificationContent()
    content.setTitle(title)
    text?.let(content::setBody)
    group?.let(content::setThreadIdentifier)
    if (sounds) content.setSound(UNNotificationSound.defaultSound)
    opens?.let { content.setUserInfo(mapOf(SOURCE to it.source, ITEM to it.itemId)) }
    UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, null), null)
}
