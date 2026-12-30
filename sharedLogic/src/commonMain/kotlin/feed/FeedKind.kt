package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

/**
 * What the Feed shows: [AUTOMATIC], which shows the kind it resolves to (the family holding at least [AUTOMATIC_CONSUMED_SHARE] of the history
 * opened in the last [AUTOMATIC_WINDOW_MILLIS], else the family that holds at least [AUTOMATIC_SHARE] of the subscriptions, else [DYNAMIC]);
 * [DYNAMIC] (shown as All), every type with the feed's highlights; or one media family: [VIDEOS] for standalone videos and lives, [SERIES] for
 * the videos and lives of a series, and one for each other content type. Every item is in exactly one family ([feedKind]). [FILMS] is a family
 * of the lists that hold films as works, Library above all ([listFamily]): the Feed keeps a film among the videos and never offers it.
 */
public enum class FeedKind {
    AUTOMATIC,
    DYNAMIC,
    VIDEOS,
    FILMS,
    SERIES,
    COMICS,
    MUSIC,
    PODCASTS,
    BOOKS,
    AUDIOBOOKS,
    ;

    /** Whether this kind is one media family, not a mix of them. */
    public val isFamily: Boolean get() = this != AUTOMATIC && this != DYNAMIC

    /** Whether this kind keeps the series of videos and lives, which [types] cannot say. */
    public val series: Boolean get() = this == SERIES

    /** The content types this kind keeps, the videos and lives of a series aside ([series]); empty for the mixed kinds, for [SERIES] and for [FILMS]. */
    public val types: Set<ContentType>
        get() = when (this) {
            AUTOMATIC, DYNAMIC, FILMS, SERIES -> emptySet()
            VIDEOS -> setOf(ContentType.VIDEO, ContentType.LIVE)
            COMICS -> setOf(ContentType.COMIC)
            MUSIC -> setOf(ContentType.MUSIC)
            PODCASTS -> setOf(ContentType.PODCAST)
            BOOKS -> setOf(ContentType.BOOK)
            AUDIOBOOKS -> setOf(ContentType.AUDIOBOOK)
        }
}

/** The family an item of this type is in; [series] says that it belongs to a series ([isSeriesMedia]), which moves only videos and lives. */
public fun ContentType.feedKind(series: Boolean = false): FeedKind = when (this) {
    ContentType.VIDEO, ContentType.LIVE -> if (series) FeedKind.SERIES else FeedKind.VIDEOS
    ContentType.COMIC -> FeedKind.COMICS
    ContentType.MUSIC -> FeedKind.MUSIC
    ContentType.PODCAST -> FeedKind.PODCASTS
    ContentType.BOOK -> FeedKind.BOOKS
    ContentType.AUDIOBOOK -> FeedKind.AUDIOBOOKS
}

// why: SERIES_ROW in SeriesRow.kt is the same rule in SQL, for the reads that filter and count by family

/**
 * Whether this item is a video or live of a series: it names its series entry, stands for a whole series, or came from a follow of a series
 * ([follow]). Only what the source said counts, never a title or a source name.
 */
public fun ItemRow.isSeriesMedia(follow: SubscriptionKind?): Boolean = (type == ContentType.VIDEO || type == ContentType.LIVE) &&
    (entry != null || itemKind == ItemKind.SERIES || follow == SubscriptionKind.SERIES)

/**
 * The family this item is in among the filters of a list, [follow] being the kind of the follow it came from: the one of the Feed, but for a film its source marks
 * as a whole work, which is in [FeedKind.FILMS].
 */
public fun ItemRow.listFamily(follow: SubscriptionKind? = null): FeedKind = type.listFamily(isSeriesMedia(follow), itemKind)

/** The family among a list's filters of an item of this type and [kind]; [series] says that it belongs to a series. */
public fun ContentType.listFamily(series: Boolean, kind: ItemKind): FeedKind = if (this == ContentType.VIDEO && kind == ItemKind.WORK && !series) FeedKind.FILMS else feedKind(series)

/** The family this subscription is in when nothing but its follow and the [type] most of its items have says so. */
internal fun Subscription.feedKind(type: ContentType): FeedKind = type.feedKind(series = kind == SubscriptionKind.SERIES)

/**
 * The media families this subscription is offered under: [held], those of its items ([FeedRepository.familiesByFollow]), else the one its stored
 * family and its kind say while the feed holds none of its items.
 */
public fun Subscription.families(held: Set<FeedKind>?): Set<FeedKind> = held ?: familyType()?.let { setOf(feedKind(it)) }.orEmpty()

/**
 * The kinds the switcher offers for [families], the ones the feed holds: Automatic and Dynamic, then each family in a fixed order.
 * Nothing is offered while the feed holds fewer than two families, so the switcher hides with one family or with none.
 */
public fun offeredKinds(families: Set<FeedKind>): List<FeedKind> = if (families.size < 2) emptyList() else FeedKind.entries.filter { !it.isFamily || it in families }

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
 * per family; only a family in [offered], the families the feed holds, counts and can win. Consumption decides when it has at least one entry:
 * the family holding at least [AUTOMATIC_CONSUMED_SHARE] of the consumed entries wins, else [FeedKind.DYNAMIC]. With no consumption, the family
 * holding at least [AUTOMATIC_SHARE] of the subscriptions wins, else [FeedKind.DYNAMIC], which also answers for none.
 */
public fun resolveAutomatic(consumed: Map<FeedKind, Int>, subscriptions: Map<FeedKind, Int>, offered: Set<FeedKind>): FeedKind {
    val eaten = consumed.filter { (kind, n) -> n > 0 && kind in offered }
    if (eaten.isNotEmpty()) return leading(eaten, AUTOMATIC_CONSUMED_SHARE)
    return leading(subscriptions.filter { (kind, n) -> n > 0 && kind in offered }, AUTOMATIC_SHARE)
}

private fun leading(counts: Map<FeedKind, Int>, share: Double): FeedKind {
    val total = counts.values.sum()
    return counts.entries.firstOrNull { (_, n) -> n.toDouble() / total >= share }?.key ?: FeedKind.DYNAMIC
}

/** The history entries per family for [rows]. */
internal fun historyFamilyCounts(rows: List<HistoryTypeCount>): Map<FeedKind, Int> = rows.filter { it.items > 0 }
    .groupBy { it.type.feedKind(it.series) }
    .mapValues { (_, types) -> types.sumOf { it.items } }

/** What this row holds: the items of a series, the ones of none, or both. */
private val SubscriptionTypeCount.held: List<HeldType>
    get() = listOfNotNull(HeldType(type, series = true).takeIf { series > 0 }, HeldType(type, series = false).takeIf { series < items })

private fun List<SubscriptionTypeCount>.bySubscription(): Map<SubKey, List<SubscriptionTypeCount>> = groupBy { SubKey(it.source, it.creatorId) }

/** The content types each subscription holds items of for [rows], series apart. */
internal fun heldTypes(rows: List<SubscriptionTypeCount>): Map<SubKey, Set<HeldType>> = rows.bySubscription().mapValues { (_, types) -> types.flatMapTo(HashSet()) { it.held } }

/** The families [rows] hold items of. */
internal fun heldFamilies(rows: List<SubscriptionTypeCount>): Set<FeedKind> = rows.flatMapTo(HashSet()) { row -> row.held.map { it.type.feedKind(it.series) } }

/**
 * The families each subscription is offered under for [rows]: the one of its most common content type, a tie going to the type of its newest item.
 * Series is told per item, so a channel of videos that holds both episodes and standalone videos is in Series and in Videos.
 */
internal fun familiesBySubscription(rows: List<SubscriptionTypeCount>): Map<SubKey, Set<FeedKind>> = rows.bySubscription().mapValues { (_, types) ->
    val main = dominantSubscriptionType(types)?.feedKind()
    heldFamilies(types.filter { it.type.feedKind() == main })
}

/** The subscriptions per family for [rows]: each counts once, by its most common content type, as a series when at least half of those items are of one. */
internal fun familyCounts(rows: List<SubscriptionTypeCount>): Map<FeedKind, Int> = rows.bySubscription().values
    .map { types -> types.maxWith(compareBy<SubscriptionTypeCount> { it.items }.thenBy { it.newestMillis }).let { it.type.feedKind(series = it.series * 2 >= it.items) } }
    .groupingBy { it }.eachCount()

/** What the Feed opens on at every app start: the media chip picked last ([LAST_USED]) or one fixed kind. */
public enum class FeedStart {
    LAST_USED,
    AUTOMATIC,
    DYNAMIC,
    VIDEOS,
    SERIES,
    COMICS,
    MUSIC,
    PODCASTS,
    BOOKS,
    AUDIOBOOKS,
    ;

    /** The kind this start fixes; null for [LAST_USED], which keeps the saved one. */
    public val kind: FeedKind? get() = FeedKind.entries.firstOrNull { it.name == name }
}

/** The media chip picked last on this device while the Feed opens on [FeedStart.LAST_USED], Automatic for none; no other pick writes it. */
public val FeedKindPref: Pref<FeedKind> = enumPref("device.feed.kind", PrefScope.DEVICE, FeedKind.AUTOMATIC)

/** What the Feed opens on at every app start, on this device; with a fixed kind, one picked later lasts until the app closes. */
public val FeedStartPref: Pref<FeedStart> = enumPref("device.feed.start", PrefScope.DEVICE, FeedStart.LAST_USED)

/** Whether Also new shows on this device: the pane beside Recent, or the row above it on a narrower window. Its close button and the overflow menu write it. */
public val AlsoNewPref: Pref<Boolean> = boolPref("device.feed.alsoNew", PrefScope.DEVICE, true)
