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
