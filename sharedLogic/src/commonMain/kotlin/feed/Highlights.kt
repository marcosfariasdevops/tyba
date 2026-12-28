package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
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

/** What a subscription's recent pending entries of a series, or its other ones, add up to: see [HighlightedWork]. */
internal data class PendingSummary(val dominantType: ContentType, val newItems: Int, val newestMillis: Long, val cover: String?, val blurred: Boolean, val series: Boolean = false, val rating: ContentRating? = null)

/**
 * Each follow's pending entries from [events] under [gate], those of a series ([isSeriesMedia], [kindOf] being the kind of the follow) apart from the
 * others: an entry the gate hides is dropped, so it neither counts nor lends its thumbnail; a blurred one counts but does not lend it. A summary holds
 * the count, the type with most of them (the newest breaks a tie), the newest one's time, the thumbnail of the newest entry shown unblurred,
 * whether every entry is blurred, and the lowest rating of them, which is what that goes by.
 */
internal fun pendingOf(events: List<InboxEvent>, gate: ContentGate, kindOf: (SubKey) -> SubscriptionKind? = { null }): Map<SubKey, List<PendingSummary>> = gate.visible(events)
    .groupBy { it.follow }
    .mapValues { (follow, all) ->
        val kind = kindOf(follow)
        all.groupBy { it.isSeriesMedia(kind) }.map { (series, entries) ->
            val shown = entries.filter { gate.visibility(it) == ContentVisibility.SHOW }
            PendingSummary(
                dominantType = entries.groupBy { it.type }
                    .maxWith(compareBy<Map.Entry<ContentType, List<InboxEvent>>> { it.value.size }.thenBy { e -> e.value.maxOf { it.eventAtMillis } }).key,
                newItems = entries.size,
                newestMillis = entries.maxOf { it.eventAtMillis },
                cover = shown.maxByOrNull { it.eventAtMillis }?.thumbnail,
                blurred = shown.isEmpty(),
                series = series,
                rating = entries.map { it.contentRating ?: gate.creatorRating(it.source, follow.creatorId) }.minBy { gate.effective(follow.source, it, stored = true) },
            )
        }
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

/** A subscription a highlight shows: its entries of a series ([series]), its other ones ([others]) or both. */
internal data class HighlightPick(val subscription: Subscription, val series: Boolean = true, val others: Boolean = true)

/**
 * What Also new shows of this subscription while Automatic resolves to [main], null for nothing: its entries of another family, and those of [main]
 * too when it posts Rarely. [held] is the families of its items and [fromItems] the type most of them have, for a missing stored family.
 */
internal fun Subscription.alsoNew(main: FeedKind, held: Set<FeedKind>?, fromItems: ContentType?): HighlightPick? {
    val families = families(held)
    // why: a gap not measured yet is not Rarely, or every new subscription of the main family would leave its feed
    val rarely = uploadGapMillis?.takeIf { it > 0 }?.let { uploadFrequency(it, familyType() ?: fromItems, kind) } == UploadFrequency.RARELY
    if (families.none { it != main || rarely }) return null
    val others = families.firstOrNull { it != FeedKind.SERIES } ?: FeedKind.VIDEOS
    return HighlightPick(this, series = rarely || main != FeedKind.SERIES, others = rarely || main != others)
}

internal class RoomFeedHighlights(
    private val db: TybaDatabase,
    private val shares: FeedShares,
    private val gatekeeper: ContentGatekeeper,
    private val prefs: PrefStore,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val dispatcher: CoroutineDispatcher,
) : FeedHighlights {
    override fun highlights(excludedSources: Set<String>): Flow<List<HighlightGroup>> = groupsOf(
        excludedSources,
        combine(shares.shares(), db.subscriptions().observe()) { shareOf, subs -> subs.filter { shareOf[it.key]?.drowned == true }.map { HighlightPick(it) } },
    )

    override fun alsoNew(main: FeedKind, excludedSources: Set<String>): Flow<List<HighlightGroup>> = groupsOf(
        excludedSources,
        combine(db.subscriptions().observe(), db.settledTypeCounts()) { subs, counts ->
            val types = counts.groupBy { SubKey(it.source, it.creatorId) }.mapValues { (_, rows) -> dominantSubscriptionType(rows) }
            val held = familiesBySubscription(counts)
            subs.mapNotNull { it.alsoNew(main, held[it.key], types[it.key]) }
        },
    )

    private data class Scope(val picks: List<HighlightPick>, val rules: Distractions, val window: RecentWindow)

    // why: only the selected subscriptions' recent entries are read (they are low volume), so the gate and the hidden words run on the rows
    // themselves and a hidden one can neither count nor lend its thumbnail as a cover
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun groupsOf(excludedSources: Set<String>, selected: Flow<List<HighlightPick>>): Flow<List<HighlightGroup>> = combine(selected.map { picks -> picks.filter { it.subscription.source !in excludedSources } }, prefs.distractions(), prefs.pref(RecentWindowPref), ::Scope)
        .distinctUntilChanged()
        .flatMapLatest { (picks, rules, window) ->
            if (picks.isEmpty()) {
                flowOf(emptyList())
            } else {
                val kinds = picks.associate { it.subscription.key to it.subscription.kind }
                val keys = picks.map { it.subscription.key }
                val members = keys.map { it.feedKey() }
                // why: a refresh writes these tables many times, so the reads settle like the Feed's (the first read stays immediate)
                val events = db.inbox().observePendingSince(
                    members = members,
                    excludedSources = excludedSources.toList(),
                    sinceMillis = recentCutoff(clock(), window),
                    showShorts = !rules.hideShorts,
                    showLives = !rules.hideLives,
                    showMembersOnly = !rules.hideMembersOnly,
                ).settled()
                val newestUploads = db.feed().observeNewestUploads(members, keys.map { it.source }.distinct(), keys.map { it.creatorId }.distinct()).settled()
                combine(events, newestUploads, gatekeeper.contentGate()) { pending, uploads, gate ->
                    val summaries = pendingOf(pending.filter { it.passes(rules) }, gate) { kinds[it] }
                    val uploadedAt = uploads.associate { SubKey(it.source, it.creatorId) to it.newestMillis }
                    highlightGroups(
                        picks.flatMap { pick ->
                            val sub = pick.subscription
                            summaries[sub.key].orEmpty().filter { if (it.series) pick.series else pick.others }.map { summary ->
                                HighlightedWork(
                                    sub,
                                    summary.dominantType,
                                    summary.newItems,
                                    summary.newestMillis,
                                    summary.cover,
                                    summary.blurred,
                                    newestUploadMillis = uploadedAt[sub.key] ?: summary.newestMillis,
                                    series = summary.series,
                                    rating = summary.rating,
                                )
                            }
                        },
                        clock(),
                    )
                }
            }
        }
        .distinctUntilChanged()
        // why: the groups, the gate and the type counts go through every row, which must not run where the screen draws
        .flowOn(dispatcher)
}
