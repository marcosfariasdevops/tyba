package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** A channel under this share of the Feed's volume is drowned when it posts weekly or rarely ([UploadFrequency.WEEKLY] is the weekly or rarer bar for videos, [UploadFrequency.RARELY] for the other families). */
public const val DROWNED_CHANNEL_SHARE: Double = 0.02

/** A series under this share of the Feed's volume is drowned. */
public const val DROWNED_SERIES_SHARE: Double = 0.10

/**
 * A subscription's share of the Feed's volume (docs/library.md): the [itemsPerDay] its stored upload gap predicts, its [share] of the
 * total (0.0 when the total is 0) and whether the Feed buries it ([drowned]).
 */
public data class FeedShare(val itemsPerDay: Double, val share: Double, val drowned: Boolean)

/**
 * Each subscription's [FeedShare] by key: a channel posting hourly takes most of the Feed, so a weekly one next to it falls under 1%.
 * A channel is drowned under [DROWNED_CHANNEL_SHARE] when it posts weekly or rarely in the videos family, or rarely in another family;
 * a series under [DROWNED_SERIES_SHARE]. A subscription alone in the Feed is never drowned, since nothing else buries it. A subscription
 * with no known gap yet (new, or a series not walked) has no volume, so next to any other it is drowned: the highlights show it until its gap is known.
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
    SubscriptionKind.CHANNEL -> share < DROWNED_CHANNEL_SHARE && drownedByCadence()
}

private fun Subscription.drownedByCadence(): Boolean {
    val f = frequency()
    val type = familyType()
    // why: a missing family is an old row and keeps the videos thresholds until a round fills it
    val videos = type == null || type.feedKind() == FeedKind.VIDEOS
    return if (videos) f >= UploadFrequency.WEEKLY else f == UploadFrequency.RARELY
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
