package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What a highlighted subscription is, as the Feed's highlights group it; the order is the display order. */
public enum class HighlightKind { SERIES, COMICS, MUSIC, PODCASTS, BOOKS, AUDIOBOOKS, VIDEOS }

/**
 * One highlighted subscription in a group: [newItems] recent pending Inbox entries, the newest from [newestMillis], drawn with [cover] (its newest pending
 * thumbnail, else its avatar; its avatar first in Series, whose tiles are portrait covers) and [avatar] (its subscription avatar, distinct from the cover so a channel shows it);
 * [paused] whether it stopped posting for more than three of its gaps. When [blurred] (every one of those entries is blurred by the content gate) there is no
 * cover at all, not even the avatar, and the name is drawn masked, as the Comics card does. [workType] is the type of the series that was followed, whose [name] is a
 * title; null for a channel. [rating] is the lowest age rating of those entries, the one that decides [blurred]; null is what its source counts as.
 */
public data class HighlightEntry(
    val key: SubKey,
    val name: String,
    val cover: String?,
    val newItems: Int,
    val newestMillis: Long,
    val blurred: Boolean = false,
    val paused: Boolean = false,
    val avatar: String? = null,
    val workType: ContentType? = null,
    val rating: ContentRating? = null,
)

/** The highlighted subscriptions of one [kind]. */
public data class HighlightGroup(val kind: HighlightKind, val entries: List<HighlightEntry>)

/**
 * A highlighted [subscription] with what its recent pending Inbox entries say: the [dominantType] (the most common one), how many there are ([newItems]),
 * when the newest came out ([newestMillis]) and its thumbnail ([cover], null when it has none); [blurred] when the content gate blurs every one of them.
 * [newestUploadMillis] is when the subscription last uploaded anything, seen or not, and decides whether it is paused. [series] says that the
 * entries are the ones of a series; a subscription that also has standalone items is two works, one of each.
 */
public data class HighlightedWork(
    val subscription: Subscription,
    val dominantType: ContentType,
    val newItems: Int,
    val newestMillis: Long,
    val cover: String?,
    val blurred: Boolean = false,
    val newestUploadMillis: Long = newestMillis,
    val series: Boolean = false,
    val rating: ContentRating? = null,
)

/** The media family this kind of highlight shows. */
public val HighlightKind.family: FeedKind
    get() = when (this) {
        HighlightKind.SERIES -> FeedKind.SERIES
        HighlightKind.COMICS -> FeedKind.COMICS
        HighlightKind.MUSIC -> FeedKind.MUSIC
        HighlightKind.PODCASTS -> FeedKind.PODCASTS
        HighlightKind.BOOKS -> FeedKind.BOOKS
        HighlightKind.AUDIOBOOKS -> FeedKind.AUDIOBOOKS
        HighlightKind.VIDEOS -> FeedKind.VIDEOS
    }

/** The [HighlightKind] of a subscription of this [kind] whose items are mostly [type], the entries of a series when [series]: its media family ([feedKind]). */
public fun highlightKind(kind: SubscriptionKind, type: ContentType, series: Boolean = false): HighlightKind = when (type) {
    // why: a drowned video channel is the one kind that is neither a work nor a feed of its own; it may be dropped on user feedback
    ContentType.VIDEO, ContentType.LIVE -> if (series || kind == SubscriptionKind.SERIES) HighlightKind.SERIES else HighlightKind.VIDEOS

    ContentType.COMIC -> HighlightKind.COMICS

    ContentType.MUSIC -> HighlightKind.MUSIC

    ContentType.PODCAST -> HighlightKind.PODCASTS

    ContentType.BOOK -> HighlightKind.BOOKS

    ContentType.AUDIOBOOK -> HighlightKind.AUDIOBOOKS
}

/**
 * The highlight groups of [highlighted], in [HighlightKind] order and only the kinds that have entries; a group's entries
 * come newest first, and a subscription with nothing pending has no entry.
 */
public fun highlightGroups(highlighted: List<HighlightedWork>, nowMillis: Long): List<HighlightGroup> = highlighted.filter { it.newItems > 0 }
    .groupBy { highlightKind(it.subscription.kind, it.dominantType, it.series) }
    .entries.sortedBy { it.key }
    .map { (kind, works) -> HighlightGroup(kind, works.map { it.entry(nowMillis) }.sortedByDescending { it.newestMillis }) }

// why: a blurred work must not fall back to its avatar, which is the work's own artwork and would show what the gate blurs
private fun HighlightedWork.entry(nowMillis: Long): HighlightEntry {
    val subscription = subscription
    // why: Series is drawn as portrait covers, which a poster or a channel's picture fits better than an episode's wide still
    val poster = subscription.avatar.takeIf { highlightKind(subscription.kind, dominantType, series) == HighlightKind.SERIES }
    return HighlightEntry(
        key = subscription.key,
        name = subscription.name,
        cover = if (blurred) null else poster ?: cover ?: subscription.avatar,
        newItems = newItems,
        newestMillis = newestMillis,
        blurred = blurred,
        paused = isPaused(subscription.uploadGapMillis, newestUploadMillis, nowMillis),
        avatar = if (blurred) null else subscription.avatar,
        workType = dominantType.takeIf { subscription.kind == SubscriptionKind.SERIES },
        rating = rating,
    )
}

/**
 * The Feed's highlight groups: the subscriptions the main list underserves, with what the Inbox still holds of them from the Recent window,
 * grouped by what they are. An acknowledged entry leaves; an older pending one stays in the Inbox alone.
 */
public interface FeedHighlights {
    /**
     * The [HighlightGroup]s of the drowned subscriptions outside [excludedSources]: recomputed when the shares, the subscriptions, the Inbox, the Recent window,
     * the distraction rules or the content gate change.
     */
    public fun highlights(excludedSources: Set<String> = emptySet()): Flow<List<HighlightGroup>>

    /**
     * The Also new [HighlightGroup]s while Automatic resolves to [main]: what subscriptions hold of another family, and subscriptions of [main]
     * whose upload frequency is [UploadFrequency.RARELY] for that family, with recent pending entries, under the same gate and distraction rules and outside [excludedSources].
     */
    public fun alsoNew(main: FeedKind, excludedSources: Set<String> = emptySet()): Flow<List<HighlightGroup>>
}
