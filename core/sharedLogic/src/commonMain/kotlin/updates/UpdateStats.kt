package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadCadence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.Watch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WeeklySlot

/**
 * One source as Settings > Notifications & refresh shows it: subscriptions per watch tier, calls and refusals in the last 24 h,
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
