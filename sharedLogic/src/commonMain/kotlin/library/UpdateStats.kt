@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest

/**
 * One source as Settings > Updates shows it: subscriptions per watch tier, calls and refusals in the last 24 h,
 * its rate limit and the gap Auto keeps now ([autoGapMillis], 0 = full speed), heavy load and the stored [stats].
 */
public data class SourceOverview(
    val source: String,
    val subscriptions: Int,
    val tiers: Map<WatchTier, Int>,
    val calls24h: CallCount,
    val limit: RateLimit,
    val autoGapMillis: Long,
    val heavy: Boolean,
    val stats: SourceStats,
)

/** One channel's line: its tier, its upload cadence (null under 3 known uploads), its weekly [slot] if any and when it is next checked. */
public data class ChannelUpdate(val sub: Subscription, val watch: Watch, val cadence: UploadCadence?, val nextCheckAt: Long, val slot: WeeklySlot? = null)

/** Every subscribed source's overview, most subscriptions first, again after every round and subscription change. */
public fun Library.updateOverview(): Flow<List<SourceOverview>> =
    combine(db.subscriptions().observe(), updates) { subs, state -> subs to state.running }.mapLatest { (subs, _) -> overviewOf(subs) }

private suspend fun Library.overviewOf(subs: List<Subscription>): List<SourceOverview> {
    val signals = channelSignals()
    val now = clock()
    return subs.groupBy { it.source }.map { (source, ofSource) ->
        val stats = prefValue(sourceStatsPref(source))
        val rss = source == RSS_SOURCE
        SourceOverview(
            source,
            ofSource.size,
            ofSource.groupingBy { (signals[it.key]?.watch ?: UNWATCHED).tier }.eachCount(),
            stats.last24h(now),
            if (rss) RateLimit.Off else rateLimitOf(source),
            if (rss) 0 else pacers.autoGap(source),
            heavyNow(source, { stats }, { ofSource.size }),
            stats,
        )
    }.sortedByDescending { it.subscriptions }
}

/** [source]'s channels with their tier, cadence and next check, in the order a round walks them. */
public suspend fun Library.channelUpdates(source: String): List<ChannelUpdate> {
    val signals = channelSignals()
    val subs = db.subscriptions().list().filter { it.source == source }
    val order = planRound(subs, signals, clock(), RefreshMode.ALL, smart = true).due
    return order.map { sub ->
        val s = signals[sub.key] ?: ChannelSignals()
        ChannelUpdate(sub, s.watch, s.cadence, nextCheckAt(sub.lastRefreshMillis, s.cadence, s.slot), s.slot)
    }
}
