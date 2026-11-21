package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.CancellationException

/** Settings › Updates › Notifications: tell the user about new uploads from subscriptions; the app also checks for them in the background. */
public val NewUploadsPref: Pref<Boolean> = boolPref("notify.newUploads", PrefScope.SYNCED, false)

/** How often the app checks in the background while [NewUploadsPref] is on. */
public enum class BackgroundCheck(public val minutes: Long) { MIN_30(30), HOUR_1(60), HOURS_3(180), HOURS_6(360), HOURS_12(720) }

/** Desktop: closing the window hides the app in the system tray, or minimizes it where there is none, instead of quitting. Device-only: another computer may have no tray. */
public val CloseMinimizesPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}desktop.closeMinimizes", PrefScope.DEVICE, false)

public val BackgroundCheckPref: Pref<BackgroundCheck> = enumPref("notify.every", PrefScope.SYNCED, BackgroundCheck.HOUR_1)

// why: a channel can list an old video again (made public, re-sorted); only recent ones are news
internal const val NEW_UPLOAD_MAX_AGE_MILLIS: Long = 3L * 24 * 60 * 60 * 1000

/** At most this many items get a notification each; the rest only count in the summary. */
public const val NEW_UPLOADS_SHOWN: Int = 5

/**
 * Of a refresh batch, the items worth a notification: from a channel refreshed before (so a new subscription or an import stays quiet)
 * whose notifications are on, not in the feed yet, published in the last [NEW_UPLOAD_MAX_AGE_MILLIS], and not hidden by Distractions (switches and hidden words).
 */
internal suspend fun Library.newUploadsAmong(items: List<FeedItem>, seasoned: Set<SubKey>): List<FeedItem> {
    val now = clock()
    val d = distractionsNow()
    val candidates = items.filter { i ->
        SubKey(i.source, i.creatorId) in seasoned && i.publishedAtMillis?.let { now - it <= NEW_UPLOAD_MAX_AGE_MILLIS } == true && !d.hidesFeed(i)
    }
    if (candidates.isEmpty()) return emptyList()
    return candidates.groupBy { it.source }.flatMap { (source, list) ->
        val known = list.map { it.itemId }.chunked(500).flatMap { db.feed().known(source, it) }.toSet()
        list.filter { it.itemId !in known }
    }.distinctBy { it.source to it.itemId }.sortedByDescending { it.publishedAtMillis }
}

/** The channels of [subs] whose new uploads may notify: refreshed at least once and not muted; empty while [NewUploadsPref] is off or nothing posts them. */
internal suspend fun Library.notifyingChannels(subs: List<Subscription>): Set<SubKey> {
    if (onNewUploads == null || !prefValue(NewUploadsPref)) return emptySet()
    return subs.filter { it.notify && it.lastRefreshMillis != null }.map { it.key }.toSet()
}

/** Hands [items] to the platform; a failure to post never fails the refresh. */
internal suspend fun Library.announce(items: List<FeedItem>) {
    if (items.isEmpty()) return
    try {
        onNewUploads?.invoke(items)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // why: a notification that cannot be posted is lost, the items are still in the feed
    }
}

/** A feed item by its key, for a notification that opens it. */
public suspend fun Library.feedItem(source: String, itemId: String): FeedItem? = db.feed().get(source, itemId)

public suspend fun Library.setNotify(sub: Subscription, on: Boolean): Unit = db.subscriptions().setNotify(sub.source, sub.creatorId, on)

private suspend fun Library.distractionsNow(): Distractions =
    Distractions(prefValue(HideShortsPref), prefValue(HideLivesPref), prefValue(HideUpNextPref), prefValue(HideExploreFeedsPref), prefValue(HiddenWordsPref))
