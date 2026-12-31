package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workKey

/** Settings › Notifications & refresh › Notifications: tell the user about new uploads from subscriptions; the app also checks for them in the background. */
public val NewUploadsPref: Pref<Boolean> = boolPref("notify.newUploads", PrefScope.SYNCED, false)

/** Which channels notify unless their own bell says otherwise (Settings › Notifications & refresh › Notifications). */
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

/** How often the app runs its background refresh, whether or not new-upload notifications are on. */
public enum class BackgroundCheck(public val minutes: Long) { MIN_30(30), HOUR_1(60), HOURS_3(180), HOURS_6(360), HOURS_12(720) }

/** Desktop: closing the window hides the app in the system tray, or minimizes it where there is none, instead of quitting. Device-only: another computer may have no tray. */
public val CloseMinimizesPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}desktop.closeMinimizes", PrefScope.DEVICE, false)

/** Whether the app refreshes followed sources in the background, whether or not new-upload notifications are on (Settings › Notifications & refresh › Notifications). */
public val BackgroundRefreshPref: Pref<Boolean> = boolPref("refresh.background", PrefScope.SYNCED, true)

public val BackgroundCheckPref: Pref<BackgroundCheck> = enumPref("notify.every", PrefScope.SYNCED, BackgroundCheck.HOUR_1)

// why: a channel can list an old video again (made public, re-sorted); only recent ones are news
internal const val NEW_UPLOAD_MAX_AGE_MILLIS: Long = 3L * 24 * 60 * 60 * 1000

/** At most this many works get a notification each; the rest only count in the summary. */
public const val NEW_UPLOADS_SHOWN: Int = 5

/**
 * One work's new entries in a refresh round: one notification instead of one per entry (#741).
 * [entries] are newest first; [firstUnseen] is the earliest in reading order, what a tap opens.
 */
public data class UploadWork(
    val key: WorkKey?,
    val title: String,
    val contentType: ContentType,
    val entries: List<FeedItem>,
) {
    public val grouped: Boolean get() = entries.size > 1

    public val firstUnseen: FeedItem get() = entries.minWith(uploadReadingOrder)
}

private val uploadReadingOrder: Comparator<FeedItem> = compareBy<FeedItem>(
    { it.entry?.section ?: Int.MAX_VALUE },
    { it.entry?.number ?: Double.MAX_VALUE },
    { it.publishedAtMillis ?: Long.MAX_VALUE },
    { it.itemId },
)

/**
 * Groups a round's new [items] (newest first) into [UploadWork]s by source and series id, each at its newest entry's position;
 * entries without a series stay a work of their own. The sources of one work (ADR 0030) are one, under its home in [homes].
 */
public fun uploadWorks(items: List<FeedItem>, homes: Map<WorkKey, WorkKey> = emptyMap()): List<UploadWork> {
    val out = ArrayList<UploadWork>()
    val index = HashMap<WorkKey, Int>()
    for (item in items) {
        val key = item.workKey()?.let { homes[it] ?: it }
        if (key == null) {
            out += UploadWork(null, item.creatorName, item.type, listOf(item))
            continue
        }
        val at = index[key]
        if (at == null) {
            index[key] = out.size
            val title = item.entry?.seriesTitle?.takeIf { it.isNotBlank() } ?: item.creatorName
            out += UploadWork(key, title, item.type, listOf(item))
        } else {
            val work = out[at]
            out[at] = work.copy(entries = work.entries + item)
        }
    }
    return out
}

/** Entry numbers joined into ranges: "1–5, 8"; unknown numbers are left out. */
public fun uploadRanges(numbers: List<Double?>): String {
    val sorted = numbers.filterNotNull().distinct().sorted()
    if (sorted.isEmpty()) return ""
    val ranges = mutableListOf<Pair<Double, Double>>()
    var start = sorted.first()
    var end = start
    for (n in sorted.drop(1)) {
        if (n - end <= 1.0) {
            end = n
        } else {
            ranges += start to end
            start = n
            end = n
        }
    }
    ranges += start to end
    fun text(n: Double) = if (n % 1.0 == 0.0 && n >= Long.MIN_VALUE && n <= Long.MAX_VALUE) n.toLong().toString() else n.toString()
    return ranges.joinToString(", ") { (a, b) -> if (a == b) text(a) else "${text(a)}–${text(b)}" }
}
