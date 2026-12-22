package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.feedKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.eventAtMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.follow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.passes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** How many covers a [HighlightGroup] keeps for its stack. */
private const val GROUP_COVERS = 3

/** What a highlighted subscription is, as the Feed's highlights group it; the order is the display order. */
public enum class HighlightKind { SERIES, COMICS, MUSIC, PODCASTS, BOOKS, AUDIOBOOKS, VIDEOS }

/**
 * One highlighted subscription in a group: [newItems] recent pending Inbox entries, the newest from [newestMillis], drawn with [cover] (its newest pending
 * thumbnail, else its avatar; a video series' poster first) and [avatar] (its subscription avatar, distinct from the cover so a channel shows it); [frequency] is its upload cadence and
 * [paused] whether it stopped posting for more than three of its gaps. When [blurred] (every one of those entries is blurred by the content gate) there is no
 * cover at all, not even the avatar, and the name is drawn masked, as the Comics card does.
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

/** The highlighted subscriptions of one [kind]: [works] of them with [items] pending entries together, and up to three of their [covers]. */
public data class HighlightGroup(val kind: HighlightKind, val entries: List<HighlightEntry>, val works: Int, val items: Int, val covers: List<String>)

/**
 * A highlighted [subscription] with what its recent pending Inbox entries say: the [dominantType] (the most common one), how many there are ([newItems]),
 * when the newest came out ([newestMillis]) and its thumbnail ([cover], null when it has none); [blurred] when the content gate blurs every one of them.
 * [newestUploadMillis] is when the subscription last uploaded anything, seen or not, and decides whether it is paused. [series] says that those
 * entries name a series, which makes a channel's videos Series too.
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
)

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
    .map { (kind, works) ->
        val entries = works.map { it.entry(nowMillis) }.sortedByDescending { it.newestMillis }
        HighlightGroup(kind, entries, works = entries.size, items = entries.sumOf { it.newItems }, covers = entries.mapNotNull { it.cover }.take(GROUP_COVERS))
    }

// why: a blurred work must not fall back to its avatar, which is the work's own artwork and would show what the gate blurs
private fun HighlightedWork.entry(nowMillis: Long): HighlightEntry {
    val subscription = subscription
    // why: a video series is drawn as a portrait cover, which its poster fits and an episode's wide still does not
    val poster = subscription.avatar.takeIf { subscription.feedKind(dominantType) == FeedKind.SERIES }
    return HighlightEntry(
        key = subscription.key,
        name = subscription.name,
        cover = if (blurred) null else poster ?: cover ?: subscription.avatar,
        newItems = newItems,
        newestMillis = newestMillis,
        blurred = blurred,
        frequency = subscription.frequency(),
        paused = isPaused(subscription.uploadGapMillis, newestUploadMillis, nowMillis),
        avatar = if (blurred) null else subscription.avatar,
    )
}

/** What a subscription's recent pending entries add up to: see [HighlightedWork]. */
internal data class PendingSummary(val dominantType: ContentType, val newItems: Int, val newestMillis: Long, val cover: String?, val blurred: Boolean, val series: Boolean = false)

/**
 * Each follow's pending entries from [events] under [gate]: an entry the gate hides is dropped, so it neither counts nor lends its
 * thumbnail; a blurred one counts but does not lend it. The summary holds the count, the type with most of them (the newest breaks a tie), the
 * entries of a series apart from the standalone items, the newest one's time, the thumbnail of the newest entry shown unblurred, and whether every entry is blurred.
 */
internal fun pendingOf(events: List<InboxEvent>, gate: ContentGate): Map<SubKey, PendingSummary> = gate.visible(events)
    .groupBy { it.follow }
    .mapValues { (_, entries) ->
        val shown = entries.filter { gate.visibility(it) == ContentVisibility.SHOW }
        val dominant = entries.groupBy { it.type to it.isSeriesMedia(follow = null) }
            .maxWith(compareBy<Map.Entry<Pair<ContentType, Boolean>, List<InboxEvent>>> { it.value.size }.thenBy { e -> e.value.maxOf { it.eventAtMillis } }).key
        PendingSummary(
            dominantType = dominant.first,
            newItems = entries.size,
            newestMillis = entries.maxOf { it.eventAtMillis },
            cover = shown.maxByOrNull { it.eventAtMillis }?.thumbnail,
            blurred = shown.isEmpty(),
            series = dominant.second,
        )
    }

/**
 * The Feed's highlight groups: the subscriptions the main list underserves, with what the Inbox still holds of them from the Recent window,
 * grouped by what they are. An acknowledged entry leaves; an older pending one stays in the Inbox alone.
 */
public interface FeedHighlights {
    /** The [HighlightGroup]s of the drowned subscriptions: recomputed when the shares, the subscriptions, the Inbox, the Recent window, the distraction rules or the content gate change. */
    public fun highlights(): Flow<List<HighlightGroup>>

    /**
     * The Also new [HighlightGroup]s while Automatic resolves to [main]: subscriptions of another family and subscriptions of [main]
     * whose upload frequency is [UploadFrequency.RARELY] for that family, with recent pending entries, under the same gate and distraction rules.
     */
    public fun alsoNew(main: FeedKind): Flow<List<HighlightGroup>>
}

// why: a subscription is Also new when it is of another family, or of the main family and Rarely; a missing stored family falls back to its items
internal fun Subscription.alsoNew(main: FeedKind, fromItems: ContentType? = null): Boolean {
    val type = familyType() ?: fromItems ?: return false
    if (feedKind(type) != main) return true
    // why: a gap not measured yet is not Rarely, or every new subscription of the main family would leave its feed
    val gap = uploadGapMillis?.takeIf { it > 0 } ?: return false
    return uploadFrequency(gap, type, kind) == UploadFrequency.RARELY
}

internal class RoomFeedHighlights(
    private val db: TybaDatabase,
    private val shares: FeedShares,
    private val gatekeeper: ContentGatekeeper,
    private val prefs: PrefStore,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : FeedHighlights {
    override fun highlights(): Flow<List<HighlightGroup>> = groupsOf(
        combine(shares.shares(), db.subscriptions().observe()) { shareOf, subs -> subs.filter { shareOf[it.key]?.drowned == true } },
    )

    override fun alsoNew(main: FeedKind): Flow<List<HighlightGroup>> = groupsOf(
        combine(db.subscriptions().observe(), db.feed().observeTypeCounts()) { subs, counts ->
            val families = counts.groupBy { SubKey(it.source, it.creatorId) }.mapValues { (_, rows) -> dominantSubscriptionType(rows) }
            subs.filter { it.alsoNew(main, families[it.key]) }
        },
    )

    private data class Scope(val subs: List<Subscription>, val rules: Distractions, val window: RecentWindow)

    // why: only the selected subscriptions' recent entries are read (they are low volume), so the gate and the hidden words run on the rows
    // themselves and a hidden one can neither count nor lend its thumbnail as a cover
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun groupsOf(selected: Flow<List<Subscription>>): Flow<List<HighlightGroup>> = combine(selected, prefs.distractions(), prefs.pref(RecentWindowPref), ::Scope)
        .distinctUntilChanged()
        .flatMapLatest { (subs, rules, window) ->
            if (subs.isEmpty()) {
                flowOf(emptyList())
            } else {
                val keys = subs.map { it.key }
                val members = keys.map { it.feedKey() }
                // why: a refresh writes these tables many times, so the reads settle like the Feed's (the first read stays immediate)
                val events = db.inbox().observePendingSince(
                    members = members,
                    sinceMillis = recentCutoff(clock(), window),
                    showShorts = !rules.hideShorts,
                    showLives = !rules.hideLives,
                    showMembersOnly = !rules.hideMembersOnly,
                ).settled()
                val newestUploads = db.feed().observeNewestUploads(members, keys.map { it.source }.distinct(), keys.map { it.creatorId }.distinct()).settled()
                combine(events, newestUploads, gatekeeper.contentGate()) { pending, uploads, gate ->
                    val summaries = pendingOf(pending.filter { it.passes(rules) }, gate)
                    val uploadedAt = uploads.associate { SubKey(it.source, it.creatorId) to it.newestMillis }
                    highlightGroups(
                        subs.mapNotNull { sub ->
                            summaries[sub.key]?.let { summary ->
                                HighlightedWork(
                                    sub,
                                    summary.dominantType,
                                    summary.newItems,
                                    summary.newestMillis,
                                    summary.cover,
                                    summary.blurred,
                                    newestUploadMillis = uploadedAt[sub.key] ?: summary.newestMillis,
                                    series = summary.series,
                                )
                            }
                        },
                        clock(),
                    )
                }
            }
        }.distinctUntilChanged()
}
