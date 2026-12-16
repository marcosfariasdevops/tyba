package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.uploadFrequency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** A channel under this share of the Feed's volume is drowned when it posts weekly or rarely. */
public const val DROWNED_CHANNEL_SHARE: Double = 0.02

/** A series under this share of the Feed's volume is drowned. */
public const val DROWNED_SERIES_SHARE: Double = 0.10

/** The frequencies a share can drown: a channel posting more often keeps its place on the first screen by itself. */
private val DROWNED_FREQUENCIES: Set<UploadFrequency> = setOf(UploadFrequency.WEEKLY, UploadFrequency.RARELY)

/**
 * A subscription's share of the Feed's volume (docs/library.md): the [itemsPerDay] its stored upload gap predicts, its [share] of the
 * total (0.0 when the total is 0) and whether the Feed buries it ([drowned]).
 */
public data class FeedShare(val itemsPerDay: Double, val share: Double, val drowned: Boolean)

/**
 * Each subscription's [FeedShare] by key: a channel posting hourly takes most of the Feed, so a weekly one next to it falls under 1%.
 * A channel is drowned under [DROWNED_CHANNEL_SHARE] when it posts weekly or rarely, a series under [DROWNED_SERIES_SHARE]; a
 * subscription alone in the Feed is never drowned, since nothing else buries it. A subscription with no known gap yet (new, or a series
 * not walked) has no volume, so next to any other it is drowned: the highlights show it until its gap is known.
 */
public fun feedShares(subscriptions: List<Subscription>): Map<SubKey, FeedShare> {
    val distinct = subscriptions.distinctBy { it.key }
    val perDay = distinct.associate { it.key to it.itemsPerDay() }
    val total = perDay.values.sum()
    val alone = distinct.size == 1
    return distinct.associate { sub ->
        val itemsPerDay = perDay.getValue(sub.key)
        val share = if (total > 0.0) itemsPerDay / total else 0.0
        sub.key to FeedShare(itemsPerDay, share, drowned = !alone && sub.drowned(share))
    }
}

/** The stored gap when it can be one: a missing or non-positive gap is unknown, which counts as [UploadFrequency.RARELY]. */
private val Subscription.knownGap: Long? get() = uploadGapMillis?.takeIf { it > 0 }

private fun Subscription.itemsPerDay(): Double = knownGap?.let { DAY_MILLIS.toDouble() / it } ?: 0.0

private fun Subscription.drowned(share: Double): Boolean = when (kind) {
    SubscriptionKind.SERIES -> share < DROWNED_SERIES_SHARE
    SubscriptionKind.CHANNEL -> uploadFrequency(knownGap) in DROWNED_FREQUENCIES && share < DROWNED_CHANNEL_SHARE
}

/** The subscriptions' shares of the Feed's volume, for the Dynamic feed's highlights. */
public interface FeedShares {
    /** Each subscription's [FeedShare] by key: recomputed when the subscriptions change outside a round and when a round ends. */
    public fun shares(): Flow<Map<SubKey, FeedShare>>
}

internal class RoomFeedShares(
    private val db: TybaDatabase,
    // why: a round rewrites every upload gap when it ends, so the shares wait for it instead of reading one mid-round
    private val refreshState: RefreshState,
) : FeedShares {
    override fun shares(): Flow<Map<SubKey, FeedShare>> = combine(
        db.subscriptions().observe(),
        refreshState.updates.map { it.running }.distinctUntilChanged(),
    ) { subs, running -> subs to running }
        .filter { (_, running) -> !running }
        .map { (subs, _) -> feedShares(subs) }
        .distinctUntilChanged()
}
