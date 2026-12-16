package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.feedKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** How many covers a [HighlightGroup] keeps for its stack. */
private const val GROUP_COVERS = 3

/** What a drowned subscription is, as the Dynamic feed's highlights group it; the order is the display order. */
public enum class HighlightKind { SERIES, COMICS, BOOKS, PODCASTS, MUSIC, RARE_CHANNELS }

/**
 * One drowned subscription in a group: [newItems] unseen items, the newest from [newestMillis], drawn with [cover] (its newest unseen thumbnail, else its avatar).
 * When [blurred] (every unseen item is blurred by the content gate) there is no cover, not even the avatar, and the name is drawn masked, as the Comics card does.
 */
public data class HighlightEntry(val key: SubKey, val name: String, val cover: String?, val newItems: Int, val newestMillis: Long, val blurred: Boolean = false)

/** The drowned subscriptions of one [kind]: [works] of them with [items] unseen items together, and up to three of their [covers]. */
public data class HighlightGroup(val kind: HighlightKind, val entries: List<HighlightEntry>, val works: Int, val items: Int, val covers: List<String>)

/**
 * A drowned [subscription] with what its unseen feed items say: the [dominantType] (the most common one), how many there are ([newItems]),
 * when the newest was published ([newestMillis]) and its thumbnail ([cover], null when it has none); [blurred] when the content gate blurs every one of them.
 */
public data class DrownedWork(
    val subscription: Subscription,
    val dominantType: ContentType,
    val newItems: Int,
    val newestMillis: Long,
    val cover: String?,
    val blurred: Boolean = false,
)

/** The [HighlightKind] of a subscription of this [kind] whose items are mostly [type]. */
public fun highlightKind(kind: SubscriptionKind, type: ContentType): HighlightKind = when (kind) {
    SubscriptionKind.SERIES -> when (type) {
        ContentType.VIDEO, ContentType.LIVE -> HighlightKind.SERIES
        ContentType.COMIC -> HighlightKind.COMICS
        ContentType.BOOK, ContentType.AUDIOBOOK -> HighlightKind.BOOKS
        ContentType.PODCAST -> HighlightKind.PODCASTS
        ContentType.MUSIC -> HighlightKind.MUSIC
    }

    SubscriptionKind.CHANNEL -> when (type) {
        ContentType.PODCAST -> HighlightKind.PODCASTS

        ContentType.MUSIC -> HighlightKind.MUSIC

        ContentType.COMIC -> HighlightKind.COMICS

        ContentType.BOOK, ContentType.AUDIOBOOK -> HighlightKind.BOOKS

        // why: a drowned video channel is the one kind that is neither a work nor a feed of its own; it may be dropped on user feedback
        ContentType.VIDEO, ContentType.LIVE -> HighlightKind.RARE_CHANNELS
    }
}

/**
 * The highlight groups of the [drowned] subscriptions, in [HighlightKind] order and only the kinds that have entries; a group's entries
 * come newest first, and a subscription with nothing unseen has no entry.
 */
public fun highlightGroups(drowned: List<DrownedWork>): List<HighlightGroup> = drowned.filter { it.newItems > 0 }
    .groupBy { highlightKind(it.subscription.kind, it.dominantType) }
    .entries.sortedBy { it.key }
    .map { (kind, works) ->
        val entries = works.map { it.entry() }.sortedByDescending { it.newestMillis }
        HighlightGroup(kind, entries, works = entries.size, items = entries.sumOf { it.newItems }, covers = entries.mapNotNull { it.cover }.take(GROUP_COVERS))
    }

// why: a blurred work must not fall back to its avatar, which is the work's own artwork and would show what the gate blurs
private fun DrownedWork.entry() = HighlightEntry(subscription.key, subscription.name, if (blurred) null else cover ?: subscription.avatar, newItems, newestMillis, blurred)

/** What a subscription's unseen feed items add up to: see [DrownedWork]. */
internal data class UnseenSummary(val dominantType: ContentType, val newItems: Int, val newestMillis: Long, val cover: String?, val blurred: Boolean)

private fun FeedItem.at(): Long = publishedAtMillis ?: fetchedAtMillis

/**
 * Each subscription's unseen items from [rows] under [gate]: an item the gate hides is dropped, so it neither counts nor lends its
 * thumbnail; a blurred one counts but does not lend it. The summary holds the count, the type with most of them (the newest breaks a tie),
 * the newest one's time, the thumbnail of the newest item shown unblurred, and whether every item is blurred.
 */
internal fun unseenOf(rows: List<FeedItem>, gate: ContentGate): Map<SubKey, UnseenSummary> = rows.filter { gate.visibility(it) != ContentVisibility.HIDE }
    .groupBy { SubKey(it.source, it.creatorId) }
    .mapValues { (_, items) ->
        val byType = items.groupBy { it.type }
        UnseenSummary(
            dominantType = byType.maxWith(compareBy<Map.Entry<ContentType, List<FeedItem>>> { it.value.size }.thenBy { e -> e.value.maxOf { it.at() } }).key,
            newItems = items.size,
            newestMillis = items.maxOf { it.at() },
            cover = items.filter { gate.visibility(it) == ContentVisibility.SHOW }.maxByOrNull { it.at() }?.thumbnail,
            blurred = items.none { gate.visibility(it) == ContentVisibility.SHOW },
        )
    }

/** The Dynamic feed's highlights: the drowned subscriptions with new items, grouped by what they are. */
public interface FeedHighlights {
    /** The [HighlightGroup]s now: recomputed when the shares, the subscriptions, the feed, what was watched or the content gate change. */
    public fun highlights(): Flow<List<HighlightGroup>>
}

internal class RoomFeedHighlights(
    private val db: TybaDatabase,
    private val shares: FeedShares,
    private val gatekeeper: ContentGatekeeper,
    private val channels: ChannelRepository,
) : FeedHighlights {
    // why: only the drowned subscriptions' unseen items are read (they are low volume), so the gate and the Feed's distraction rules run
    // on the rows themselves and a hidden item can neither count nor lend its thumbnail as a cover
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun highlights(): Flow<List<HighlightGroup>> = combine(shares.shares(), db.subscriptions().observe(), channels.distractions()) { shareOf, subs, d ->
        subs.filter { shareOf[it.key]?.drowned == true } to d
    }.distinctUntilChanged().flatMapLatest { (drowned, d) ->
        if (drowned.isEmpty()) {
            flowOf(emptyList())
        } else {
            val keys = drowned.map { it.key }
            // why: a refresh writes feed_items many times, so the read settles like the Feed's (the first read stays immediate)
            val rows = db.feed().observeUnseenOf(
                members = drowned.map { it.key.feedKey() },
                sources = keys.map { it.source }.distinct(),
                creators = keys.map { it.creatorId }.distinct(),
                showShorts = !d.hideShorts,
                showLives = !d.hideLives,
                showMembersOnly = !d.hideMembersOnly,
            ).settled()
            combine(rows, gatekeeper.contentGate()) { unseenRows, gate ->
                val unseen = unseenOf(unseenRows.filterNot { d.hides(Surface.FEED, it.candidate()) }, gate)
                highlightGroups(drowned.mapNotNull { sub -> unseen[sub.key]?.let { DrownedWork(sub, it.dominantType, it.newItems, it.newestMillis, it.cover, it.blurred) } })
            }
        }
    }.distinctUntilChanged()
}
