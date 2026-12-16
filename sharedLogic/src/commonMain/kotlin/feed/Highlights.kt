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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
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
public enum class HighlightKind { SERIES, COMICS, MUSIC, PODCASTS, BOOKS, VIDEOS }

/**
 * One drowned subscription in a group: [newItems] unseen items, the newest from [newestMillis], drawn with [cover] (its newest unseen thumbnail, else its avatar)
 * and [avatar] (its subscription avatar, distinct from the cover so a channel shows it); [frequency] is its upload cadence and [paused] whether it stopped
 * posting for more than three of its gaps. When [blurred] (every unseen item is blurred by the content gate) there is no cover at all, not even the avatar,
 * and the name is drawn masked, as the Comics card does.
 */
public data class HighlightEntry(
    val key: SubKey,
    val name: String,
    val cover: String?,
    val newItems: Int,
    val newestMillis: Long,
    val blurred: Boolean = false,
    val frequency: UploadFrequency = UploadFrequency.RARELY,
    val paused: Boolean = false,
    val avatar: String? = null,
)

/** The drowned subscriptions of one [kind]: [works] of them with [items] unseen items together, and up to three of their [covers]. */
public data class HighlightGroup(val kind: HighlightKind, val entries: List<HighlightEntry>, val works: Int, val items: Int, val covers: List<String>)

/**
 * A drowned [subscription] with what its unseen feed items say: the [dominantType] (the most common one), how many there are ([newItems]),
 * when the newest unseen was published ([newestMillis]) and its thumbnail ([cover], null when it has none); [blurred] when the content gate blurs every one of them.
 * [newestUploadMillis] is when the subscription last uploaded anything, watched or not, and decides whether it is paused.
 */
public data class DrownedWork(
    val subscription: Subscription,
    val dominantType: ContentType,
    val newItems: Int,
    val newestMillis: Long,
    val cover: String?,
    val blurred: Boolean = false,
    val newestUploadMillis: Long = newestMillis,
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
        ContentType.VIDEO, ContentType.LIVE -> HighlightKind.VIDEOS
    }
}

/**
 * The highlight groups of the [drowned] subscriptions, in [HighlightKind] order and only the kinds that have entries; a group's entries
 * come newest first, and a subscription with nothing unseen has no entry.
 */
public fun highlightGroups(drowned: List<DrownedWork>, nowMillis: Long): List<HighlightGroup> = drowned.filter { it.newItems > 0 }
    .groupBy { highlightKind(it.subscription.kind, it.dominantType) }
    .entries.sortedBy { it.key }
    .map { (kind, works) ->
        val entries = works.map { it.entry(nowMillis) }.sortedByDescending { it.newestMillis }
        HighlightGroup(kind, entries, works = entries.size, items = entries.sumOf { it.newItems }, covers = entries.mapNotNull { it.cover }.take(GROUP_COVERS))
    }

// why: a blurred work must not fall back to its avatar, which is the work's own artwork and would show what the gate blurs
private fun DrownedWork.entry(nowMillis: Long): HighlightEntry {
    val subscription = subscription
    return HighlightEntry(
        key = subscription.key,
        name = subscription.name,
        cover = if (blurred) null else cover ?: subscription.avatar,
        newItems = newItems,
        newestMillis = newestMillis,
        blurred = blurred,
        frequency = subscription.frequency(),
        paused = isPaused(subscription.uploadGapMillis, newestUploadMillis, nowMillis),
        avatar = if (blurred) null else subscription.avatar,
    )
}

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

/** The Feed's highlight groups: the Dynamic feed's drowned subscriptions and Automatic's Also new subscriptions, with new items, grouped by what they are. */
public interface FeedHighlights {
    /** The [HighlightGroup]s now: recomputed when the shares, the subscriptions, the feed, what was watched or the content gate change. */
    public fun highlights(): Flow<List<HighlightGroup>>

    /**
     * The Also new [HighlightGroup]s while Automatic resolves to [main]: subscriptions of another family and subscriptions of [main]
     * whose upload frequency is [UploadFrequency.RARELY] for that family, with unseen items, under the same gate and distraction rules.
     */
    public fun alsoNew(main: FeedKind): Flow<List<HighlightGroup>>
}

// why: a subscription is Also new when it is of another family, or of the main family and Rarely; a missing stored family falls back to its items
internal fun Subscription.alsoNew(main: FeedKind, fromItems: ContentType? = null): Boolean {
    val type = familyType() ?: fromItems ?: return false
    if (type.feedKind() != main) return true
    // why: a gap not measured yet is not Rarely, or every new subscription of the main family would leave its feed
    val gap = uploadGapMillis?.takeIf { it > 0 } ?: return false
    return uploadFrequency(gap, type, kind) == UploadFrequency.RARELY
}

internal class RoomFeedHighlights(
    private val db: TybaDatabase,
    private val shares: FeedShares,
    private val gatekeeper: ContentGatekeeper,
    private val channels: ChannelRepository,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : FeedHighlights {
    override fun highlights(): Flow<List<HighlightGroup>> = groupsOf(
        combine(shares.shares(), db.subscriptions().observe(), channels.distractions()) { shareOf, subs, d ->
            subs.filter { shareOf[it.key]?.drowned == true } to d
        },
    )

    override fun alsoNew(main: FeedKind): Flow<List<HighlightGroup>> = groupsOf(
        combine(db.subscriptions().observe(), db.feed().observeTypeCounts(), channels.distractions()) { subs, counts, d ->
            val families = counts.groupBy { SubKey(it.source, it.creatorId) }.mapValues { (_, rows) -> dominantSubscriptionType(rows) }
            subs.filter { it.alsoNew(main, families[it.key]) } to d
        },
    )

    // why: only the selected subscriptions' unseen items are read (they are low volume), so the gate and the Feed's distraction rules run
    // on the rows themselves and a hidden item can neither count nor lend its thumbnail as a cover
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun groupsOf(selected: Flow<Pair<List<Subscription>, Distractions>>): Flow<List<HighlightGroup>> = selected.distinctUntilChanged().flatMapLatest { (subs, d) ->
        if (subs.isEmpty()) {
            flowOf(emptyList())
        } else {
            val keys = subs.map { it.key }
            val members = keys.map { it.feedKey() }
            val sources = keys.map { it.source }.distinct()
            val creators = keys.map { it.creatorId }.distinct()
            // why: a refresh writes feed_items many times, so the reads settle like the Feed's (the first read stays immediate)
            val rows = db.feed().observeUnseenOf(
                members = members,
                sources = sources,
                creators = creators,
                showShorts = !d.hideShorts,
                showLives = !d.hideLives,
                showMembersOnly = !d.hideMembersOnly,
            ).settled()
            val newestUploads = db.feed().observeNewestUploads(members, sources, creators).settled()
            combine(rows, newestUploads, gatekeeper.contentGate()) { unseenRows, uploads, gate ->
                val unseen = unseenOf(unseenRows.filterNot { d.hides(Surface.FEED, it.candidate()) }, gate)
                val uploadedAt = uploads.associate { SubKey(it.source, it.creatorId) to it.newestMillis }
                highlightGroups(
                    subs.mapNotNull { sub ->
                        unseen[sub.key]?.let { summary ->
                            DrownedWork(
                                sub,
                                summary.dominantType,
                                summary.newItems,
                                summary.newestMillis,
                                summary.cover,
                                summary.blurred,
                                newestUploadMillis = uploadedAt[sub.key] ?: summary.newestMillis,
                            )
                        }
                    },
                    clock(),
                )
            }
        }
    }.distinctUntilChanged()
}
