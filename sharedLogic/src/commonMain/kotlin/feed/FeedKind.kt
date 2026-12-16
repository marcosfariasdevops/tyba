package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

/**
 * What the Feed shows: [AUTOMATIC], which shows the kind it resolves to (the family that holds at least [AUTOMATIC_SHARE] of the subscriptions, else
 * [DYNAMIC]); [DYNAMIC], every type with the feed's highlights; or one media family ([VIDEOS] for videos and lives, [COMICS], [MUSIC]).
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

// why: a share of the subscriptions, not of the items, so a few busy video channels do not outweigh followed works; 80% leaves room for a stray
// subscription of another family without sending the Feed to Dynamic
public const val AUTOMATIC_SHARE: Double = 0.8

/**
 * The kind Automatic resolves to for [counts], the subscriptions per family (null is the "other" family of podcasts, books and audiobooks):
 * the media family that holds at least [AUTOMATIC_SHARE] of them, else [FeedKind.DYNAMIC], which also answers for no subscriptions.
 * The other family counts toward the total but never resolves, since it has no feed of its own.
 */
public fun resolveAutomatic(counts: Map<FeedKind?, Int>): FeedKind {
    val total = counts.values.filter { it > 0 }.sum()
    if (total == 0) return FeedKind.DYNAMIC
    return counts.entries.firstOrNull { (kind, n) -> kind != null && kind.types.isNotEmpty() && n.toDouble() / total >= AUTOMATIC_SHARE }?.key ?: FeedKind.DYNAMIC
}

/** The subscriptions per family for [rows]: each subscription counts once, by its most common content type, a tie going to the type of its newest item. */
internal fun familyCounts(rows: List<SubscriptionTypeCount>): Map<FeedKind?, Int> = rows.groupBy { it.source to it.creatorId }.values
    .map { types -> types.maxWith(compareBy<SubscriptionTypeCount> { it.items }.thenBy { it.newestMillis }).type.feedKind() }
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
