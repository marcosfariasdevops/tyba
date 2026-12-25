@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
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
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

private const val SOURCE = "source"
private const val ITEM = "item"
private const val UPLOADS = "uploads"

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
internal fun CoroutineScope.openTapped(koin: Koin, lock: AppLock) = launch {
    tapped.filterNotNull().collect { id ->
        tapped.value = null
        lock.whenOpen { launch { itemOf(koin, id)?.let(koin.get<PlayerUi>()::open) } }
    }
}

private suspend fun itemOf(koin: Koin, id: ItemId) = (koin.get<FeedRepository>().item(id.source, id.itemId) ?: koin.get<DownloadManager>().downloads().first().firstOrNull { it.source == id.source && it.itemId == id.itemId })?.toPlayItem()

/** Asks once, as Android does: at the first download, and when the person turns on the notifications of new uploads. [onAnswer] hears that they answered. */
internal fun CoroutineScope.askToNotify(koin: Koin, onAnswer: () -> Unit) {
    fun ask() = UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> onAnswer() }
    launch {
        koin.get<DownloadManager>().busy.first { it }
        ask()
    }
    launch {
        koin.get<PrefStore>().pref(NewUploadsPref).first { it }
        ask()
    }
}

/** Says that [entry] is there. iOS shows it only where the person allowed notifications. */
internal suspend fun notifyDownloaded(entry: DownloadEntry) = post("downloaded ${entry.source}/${entry.itemId}", downloadDoneTitle(), entry.title, ItemId(entry.source, entry.itemId))

/** The notifications of [works], as on Android; iOS puts them in one group. */
internal suspend fun notifyUploads(works: List<UploadWork>) {
    for (work in works.take(NEW_UPLOADS_SHOWN)) {
        val item = work.firstUnseen
        val id = work.key?.let { "${it.source}/${it.seriesId}" } ?: "${item.source}/${item.itemId}"
        post(id, newUploadsTitle(work), newUploadsText(work), ItemId(item.source, item.itemId), UPLOADS)
    }
    if (works.size > NEW_UPLOADS_SHOWN) post(UPLOADS, newUploadsSummary(works.size), null, null, UPLOADS)
}

private fun post(id: String, title: String, text: String?, opens: ItemId?, group: String? = null) {
    val content = UNMutableNotificationContent()
    content.setTitle(title)
    text?.let(content::setBody)
    group?.let(content::setThreadIdentifier)
    opens?.let { content.setUserInfo(mapOf(SOURCE to it.source, ITEM to it.itemId)) }
    UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, null), null)
}
