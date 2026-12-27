package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

public data class FeedFilter(
    val groupId: Long? = null,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    /** Source categories (API 1.6.0) to keep, matched per item or per channel by the [CategoryMode]; an item whose category is not known yet is left out. */
    val categories: Set<String> = emptySet(),
    /** Upload frequencies to keep, by the channel's stored gap ([uploadFrequency]). */
    val frequencies: Set<UploadFrequency> = emptySet(),
    /** Groups whose channels' items are left out; an exclusion wins over an included group. */
    val excludedGroups: Set<Long> = emptySet(),
    /** Content types to leave out; an exclusion wins over an included type. */
    val excludedTypes: Set<ContentType> = emptySet(),
    /** Sources whose items are left out; an exclusion wins over an included source. */
    val excludedSources: Set<String> = emptySet(),
    /** Source categories (API 1.6.0) to leave out, matched like the included categories by the CategoryMode. */
    val excludedCategories: Set<String> = emptySet(),
    /** Upload frequencies to leave out, by the channel's stored gap ([uploadFrequency]); an exclusion wins over an included frequency. */
    val excludedFrequencies: Set<UploadFrequency> = emptySet(),
    /** Start of the Recent window, in epoch millis; null keeps the ordinary feed filter and order. */
    val recentSinceMillis: Long? = null,
    /** The Recent view's clock, in epoch millis, used to tell a publication time from a discovery time; null keeps the ordinary feed order. */
    val recentNowMillis: Long? = null,
    /** Whether to keep the videos and lives of a series ([isSeriesMedia]), a media pick beside [types], whose videos and lives are standalone ones. */
    val series: Boolean = false,
    /** Whether to leave the videos and lives of a series out, beside [excludedTypes]; an exclusion wins over [series]. */
    val excludedSeries: Boolean = false,
    /** Only this followed channel's items, within the other picks; null keeps every channel. */
    val channel: SubKey? = null,
    /** Whether items whose history says finished are left out; null follows [HideWatchedPref]. */
    val hideFinished: Boolean? = null,
) {
    init {
        require((recentSinceMillis == null) == (recentNowMillis == null)) {
            "FeedFilter.recentSinceMillis and recentNowMillis must both be null or both be set"
        }
    }

    /** Whether a media pick, included or excluded, narrows the list. */
    public val narrowsMedia: Boolean get() = types.isNotEmpty() || series || excludedTypes.isNotEmpty() || excludedSeries

    /** This filter with its media picks replaced by the family [kind], or lifted for a mixed kind. */
    public fun withMedia(kind: FeedKind): FeedFilter = copy(types = kind.types, series = kind.series, excludedTypes = emptySet(), excludedSeries = false)
}

public fun Group.includes(source: String, member: Boolean): Boolean = (allChannels || member) && (sources.isEmpty() || source in sources)

/** How many items the feed shows at first; the screen asks for this many more each time it scrolls near the end. */
public const val FEED_PAGE: Int = 200

/** Feed › Hide finished: leaves out items whose history says finished, while the view has no choice of its own ([FeedFilter.hideFinished]). */
public val HideWatchedPref: Pref<Boolean> = boolPref("feed.hideWatched", PrefScope.SYNCED, false)

/** The window of the Feed's Recent view: items whose recency time falls within this many days of now. */
public enum class RecentWindow(public val days: Int) {
    DAYS_7(7),
    DAYS_14(14),
    DAYS_30(30),
}

/** The window the Feed's Recent view reads; defaults to two weeks. */
public val RecentWindowPref: Pref<RecentWindow> = enumPref("feed.recentWindow", PrefScope.SYNCED, RecentWindow.DAYS_14)

/** A publication this far after now is treated as misdated, so its discovery time sets its recency. */
internal const val FUTURE_TOLERANCE: Long = DAY_MILLIS

/** When Recent counts this item from: its publication, or its discovery when it has no date or one more than a day after [nowMillis]. */
public fun FeedItem.recentAtMillis(nowMillis: Long): Long = publishedAtMillis?.takeIf { it <= nowMillis + FUTURE_TOLERANCE } ?: firstSeenAtMillis

/** The start of the Recent window ending at [nowMillis]. */
public fun recentCutoff(nowMillis: Long, window: RecentWindow): Long = nowMillis - window.days * DAY_MILLIS

internal fun Item.toFeedItem(sub: Subscription, now: Long): FeedItem = FeedItem(
    sub.source, id, sub.creatorId, creator?.name ?: sub.name, type, title, url, thumbnail, durationSeconds, publishedAtMillis, now, membersOnly = membersOnly, short = short, entry = entry, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating, releaseKind = releaseKind, kind = kind,
)
