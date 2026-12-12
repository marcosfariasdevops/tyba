package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Settings › Updates › Notifications: tell the user about new uploads from subscriptions; the app also checks for them in the background. */
public val NewUploadsPref: Pref<Boolean> = boolPref("notify.newUploads", PrefScope.SYNCED, false)

/** Which channels notify unless their own bell says otherwise (Settings › Updates › Notifications). */
public enum class NotifyFor { ALL, OFTEN, CHOSEN }

public val NotifyForPref: Pref<NotifyFor> = enumPref("notify.for", PrefScope.SYNCED, NotifyFor.ALL)

/**
 * A channel's bell. [code] is what the database stores: 0 and 1 are what the old mute switch wrote (off, on), so an upgrade needs no migration.
 */
public enum class NotifyMode(public val code: Int) { NEVER(0), DEFAULT(1), ALWAYS(2) }

/** Whether a new upload from a channel in [tier] (null: not watched in the last 6 months) is news under [global] and the channel's own [mode]. */
public fun notifies(global: NotifyFor, mode: NotifyMode, tier: WatchTier?): Boolean = when (mode) {
    NotifyMode.NEVER -> false

    NotifyMode.ALWAYS -> true

    NotifyMode.DEFAULT -> when (global) {
        NotifyFor.ALL -> true
        NotifyFor.OFTEN -> tier == WatchTier.FREQUENT
        NotifyFor.CHOSEN -> false
    }
}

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
        SubKey(i.source, i.creatorId) in seasoned && i.publishedAtMillis?.let { now - it <= NEW_UPLOAD_MAX_AGE_MILLIS } == true && !d.hides(Surface.NOTIFICATION, i.candidate())
    }
    if (candidates.isEmpty()) return emptyList()
    return candidates.groupBy { it.source }.flatMap { (source, list) ->
        val known = list.map { it.itemId }.chunked(500).flatMap { db.feed().known(source, it) }.toSet()
        list.filter { it.itemId !in known }
    }.distinctBy { it.source to it.itemId }.sortedByDescending { it.publishedAtMillis }
}

/** The channels of [subs] whose new uploads are news by [notifies]: refreshed at least once; says nothing of the notifications switch. */
internal suspend fun Library.newsChannels(subs: List<Subscription>): Set<SubKey> {
    val global = prefValue(NotifyForPref)
    val tiers = if (global == NotifyFor.OFTEN) watchTiers(db.history().list(), clock()) else emptyMap()
    return subs.filter { it.lastRefreshMillis != null && notifies(global, it.notify, tiers[it.key]?.tier) }.map { it.key }.toSet()
}

/** The channels of [subs] that may post a notification: [newsChannels], empty while [NewUploadsPref] is off or nothing posts them. */
internal suspend fun Library.notifyingChannels(subs: List<Subscription>): Set<SubKey> {
    if (onNewUploads == null || !prefValue(NewUploadsPref)) return emptySet()
    return newsChannels(subs)
}

/** Whether any subscription is in the Frequent watch tier now. */
public fun Library.hasFrequentChannels(): Flow<Boolean> = combine(db.subscriptions().observe(), db.history().observeChannelWatches()) { subs, watches ->
    val now = clock()
    // why: the same rule as [watchTiers], read off each channel's newest watch instead of every history row
    val frequent = watches.filter { now - it.lastWatchedAtMillis <= FREQUENT_WINDOW_MILLIS }.map { SubKey(it.source, it.creatorId) }.toSet()
    subs.any { it.key in frequent }
}.distinctUntilChanged()

/** Hands [items] to the platform; a failure to post never fails the refresh. */
internal suspend fun Library.announce(all: List<FeedItem>) {
    if (all.isEmpty()) return
    // why: an upload the gate would blur or hide must not show its title on the lock screen; hidden ones never, blurred ones while SFW mode is on
    val gate = contentGateNow()
    val items = all.filter { gate.visibility(it).let { v -> v == ContentVisibility.SHOW || (!gate.sfwMode && v != ContentVisibility.HIDE) } }
    if (items.isEmpty()) return
    try {
        onNewUploads?.invoke(items)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        CrashReports.error("new-uploads", e)
        // why: a notification that cannot be posted is lost, the items are still in the feed
    }
}

/** A feed item by its key, for a notification that opens it. */
public suspend fun Library.feedItem(source: String, itemId: String): FeedItem? = db.feed().get(source, itemId)

public suspend fun Library.setNotify(sub: Subscription, mode: NotifyMode): Unit = db.subscriptions().setNotify(sub.source, sub.creatorId, mode)
