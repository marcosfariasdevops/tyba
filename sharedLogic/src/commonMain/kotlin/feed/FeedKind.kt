package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

/**
 * What the Feed shows: [AUTOMATIC], which shows the kind it resolves to (the family holding at least [AUTOMATIC_CONSUMED_SHARE] of the history
 * opened in the last [AUTOMATIC_WINDOW_MILLIS], else the family that holds at least [AUTOMATIC_SHARE] of the subscriptions, else [DYNAMIC]);
 * [DYNAMIC] (shown as All), every type with the feed's highlights; or one media family ([VIDEOS] for videos and lives, [COMICS], [MUSIC]).
 * The other types (podcasts, books, audiobooks) have no family of their own and show only in [DYNAMIC].
 */
public enum class FeedKind {
    AUTOMATIC,
    DYNAMIC,
    VIDEOS,
    COMICS,
    MUSIC,
    ;

    /** The content types this kind keeps; empty means every type, the way an empty `FeedFilter.types` does. */
    public val types: Set<ContentType>
        get() = when (this) {
            AUTOMATIC, DYNAMIC -> emptySet()
            VIDEOS -> setOf(ContentType.VIDEO, ContentType.LIVE)
            COMICS -> setOf(ContentType.COMIC)
            MUSIC -> setOf(ContentType.MUSIC)
        }
}

/** The family [this] belongs to; null for podcasts, books and audiobooks, which share one "other" family. */
public fun ContentType.feedKind(): FeedKind? = when (this) {
    ContentType.VIDEO, ContentType.LIVE -> FeedKind.VIDEOS
    ContentType.COMIC -> FeedKind.COMICS
    ContentType.MUSIC -> FeedKind.MUSIC
    ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK -> null
}

/**
 * The kinds the switcher offers for [followed]: Automatic and Dynamic, then each media family the feed holds, in a fixed order.
 * Nothing is offered while the feed holds fewer than two families, so the switcher hides with one type or with none.
 */
public fun offeredKinds(followed: Set<ContentType>): List<FeedKind> {
    val families = followed.map { it.feedKind() }.toSet()
    if (families.size < 2) return emptyList()
    return FeedKind.entries.filter { kind ->
        when (kind) {
            FeedKind.AUTOMATIC, FeedKind.DYNAMIC -> true
            else -> kind in families
        }
    }
}

/**
 * What a picked [FeedKind] shows: [automatic] (what Automatic resolved to) for Automatic, itself otherwise.
 */
public fun FeedKind.shown(automatic: FeedKind): FeedKind = if (this == FeedKind.AUTOMATIC) automatic else this

// why: recent consumption shows what the person opens now, while subscriptions show what they follow; 60% of history opened in the last 30 days
// lets one family lead without being nearly all of it, and 80% of subscriptions leaves room for a stray subscription of another family
public const val AUTOMATIC_CONSUMED_SHARE: Double = 0.6

/** The history window Automatic counts consumption in (docs/library.md). */
public const val AUTOMATIC_WINDOW_MILLIS: Long = 30 * DAY_MILLIS

/** The share of the subscriptions a family needs when nothing was consumed in the window (docs/library.md). */
public const val AUTOMATIC_SHARE: Double = 0.8

/**
 * The kind Automatic resolves to: [consumed] is the history entries per family last opened in the window and [subscriptions] the subscriptions
 * per family (null is the "other" family of podcasts, books and audiobooks); only a family in [offered], the families the switcher offers,
 * can win. Consumption decides when it has at least one entry of an offered media family: the family holding at least
 * [AUTOMATIC_CONSUMED_SHARE] of all consumed entries wins, else [FeedKind.DYNAMIC]. With no such consumption, the family holding at least
 * [AUTOMATIC_SHARE] of the subscriptions wins, else [FeedKind.DYNAMIC], which also answers for none. The other family counts toward the
 * total but never resolves, since it has no feed of its own; history of only that family falls back to the subscriptions rule.
 */
public fun resolveAutomatic(consumed: Map<FeedKind?, Int>, subscriptions: Map<FeedKind?, Int>, offered: Set<FeedKind>): FeedKind {
    val eaten = consumed.filter { (kind, n) -> n > 0 && (kind == null || kind in offered) }
    if (eaten.keys.any { it != null && it.types.isNotEmpty() }) return leading(eaten, AUTOMATIC_CONSUMED_SHARE, offered)
    val counted = subscriptions.filter { (kind, n) -> n > 0 && (kind == null || kind in offered) }
    return leading(counted, AUTOMATIC_SHARE, offered)
}

private fun leading(counts: Map<FeedKind?, Int>, share: Double, offered: Set<FeedKind>): FeedKind {
    val total = counts.values.sum()
    if (total == 0) return FeedKind.DYNAMIC
    return counts.entries.firstOrNull { (kind, n) -> kind != null && kind in offered && kind.types.isNotEmpty() && n.toDouble() / total >= share }?.key ?: FeedKind.DYNAMIC
}

/** The history entries per family for [rows], each content type mapped to its [feedKind]; the other family shares one null key. */
internal fun historyFamilyCounts(rows: List<HistoryTypeCount>): Map<FeedKind?, Int> = rows.filter { it.items > 0 }
    .groupBy { it.type.feedKind() }
    .mapValues { (_, types) -> types.sumOf { it.items } }

/** The subscriptions per family for [rows]: each subscription counts once, by its most common content type, a tie going to the type of its newest item. */
internal fun familyCounts(rows: List<SubscriptionTypeCount>): Map<FeedKind?, Int> = rows.groupBy { it.source to it.creatorId }.values
    .map { types -> dominantType(types, { it.type }, { it.items }, { it.newestMillis })?.feedKind() }
    .groupingBy { it }.eachCount()

/** What the Feed opens on at every app start: the kind left open last ([LAST_USED]) or one fixed kind. */
public enum class FeedStart {
    LAST_USED,
    AUTOMATIC,
    DYNAMIC,
    VIDEOS,
    COMICS,
    MUSIC,
    ;

    /** The kind this start fixes; null for [LAST_USED], which keeps the saved one. */
    public val kind: FeedKind? get() = FeedKind.entries.firstOrNull { it.name == name }
}

/** The Feed's kind on this device; its own pick, independent of the type filter, Automatic by default. */
public val FeedKindPref: Pref<FeedKind> = enumPref("device.feed.kind", PrefScope.DEVICE, FeedKind.AUTOMATIC)

/** What the Feed opens on at every app start, on this device; a kind picked later lasts until the app closes. */
public val FeedStartPref: Pref<FeedStart> = enumPref("device.feed.start", PrefScope.DEVICE, FeedStart.LAST_USED)
