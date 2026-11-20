package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.pow

/** How much the user watches a subscription's channel; refresh walks the tiers in this order. */
public enum class WatchTier { FREQUENT, OCCASIONAL, RARE }

internal const val HOUR_MILLIS: Long = 60L * 60 * 1000
internal const val DAY_MILLIS: Long = 24 * HOUR_MILLIS
internal const val FREQUENT_WINDOW_MILLIS: Long = 30 * DAY_MILLIS
internal const val OCCASIONAL_WINDOW_MILLIS: Long = 182 * DAY_MILLIS
// why: a view loses half its weight every two weeks, so a channel watched daily last month ranks below one watched today
private const val SCORE_HALF_LIFE_MILLIS: Double = 14.0 * DAY_MILLIS
/** A channel is never left unchecked longer than this, whatever its upload cadence says. */
public const val MAX_UNCHECKED_MILLIS: Long = 30 * DAY_MILLIS
private const val MIN_UPLOADS_FOR_CADENCE = 3

/** A subscription's [tier] and its [score] (recent views weigh more), which orders channels inside a tier. */
public data class Watch(val tier: WatchTier, val score: Double)

public val UNWATCHED: Watch = Watch(WatchTier.RARE, 0.0)

/** Watch tiers per channel from [history]: Frequent = watched in the last 30 days, Occasional = within 6 months, Rare = the rest (absent from the map). */
public fun watchTiers(history: List<HistoryEntry>, now: Long): Map<SubKey, Watch> =
    history.filter { it.creatorId != null }.groupBy { SubKey(it.source, it.creatorId!!) }.mapValues { (_, views) ->
        val newest = now - views.maxOf { it.lastWatchedAtMillis }
        val tier = when {
            newest <= FREQUENT_WINDOW_MILLIS -> WatchTier.FREQUENT
            newest <= OCCASIONAL_WINDOW_MILLIS -> WatchTier.OCCASIONAL
            else -> WatchTier.RARE
        }
        Watch(tier, views.sumOf { 0.5.pow((now - it.lastWatchedAtMillis).coerceAtLeast(0) / SCORE_HALF_LIFE_MILLIS) })
    }

/** A channel's typical gap between uploads (the median gap) and when it last uploaded. */
public data class UploadCadence(val typicalGapMillis: Long, val lastUploadMillis: Long)

/** From the publish times of a channel's known uploads (lives and premieres count); null with fewer than 3 distinct times. */
public fun uploadCadence(publishedAt: Collection<Long>): UploadCadence? {
    val times = publishedAt.distinct().sorted()
    if (times.size < MIN_UPLOADS_FOR_CADENCE) return null
    val gaps = times.zipWithNext { a, b -> b - a }.sorted()
    val median = if (gaps.size % 2 == 1) gaps[gaps.size / 2] else (gaps[gaps.size / 2 - 1] + gaps[gaps.size / 2]) / 2
    return UploadCadence(median, times.last())
}

/** The longest wait between checks per tier; 0 = every refresh. */
public data class TierCadences(
    val frequent: Long = 0,
    val occasional: Long = 6 * HOUR_MILLIS,
    val rare: Long = DAY_MILLIS,
) {
    public operator fun get(tier: WatchTier): Long = when (tier) {
        WatchTier.FREQUENT -> frequent
        WatchTier.OCCASIONAL -> occasional
        WatchTier.RARE -> rare
    }
}

/**
 * When a channel last checked at [lastCheck] is next due: by its tier cadence, but not before 2/3 of its typical upload gap
 * has passed since its last upload, and never later than [MAX_UNCHECKED_MILLIS] after the check. Never checked = due now (0).
 */
public fun nextCheckAt(lastCheck: Long?, tier: WatchTier, cadence: UploadCadence?, cadences: TierCadences): Long {
    if (lastCheck == null) return 0
    val byTier = lastCheck + cadences[tier]
    val byUploads = cadence?.let { it.lastUploadMillis + it.typicalGapMillis * 2 / 3 } ?: byTier
    return minOf(maxOf(byTier, byUploads), lastCheck + MAX_UNCHECKED_MILLIS)
}

/** SMART follows tiers and upload cadence; ALL ("Refresh all") checks every subscription, still paced. */
public enum class RefreshMode { SMART, ALL }

/** The subscriptions a round refreshes, in order, and how many it left for later: by tier cadence or by upload cadence. */
public data class RoundPlan(val due: List<Subscription>, val skippedByTier: List<SubKey> = emptyList(), val skippedByCadence: List<SubKey> = emptyList()) {
    val skipped: Int get() = skippedByTier.size + skippedByCadence.size
}

/** What a round needs to know about one subscription besides its row. */
public data class ChannelSignals(val watch: Watch = UNWATCHED, val cadence: UploadCadence? = null)

/**
 * Orders [subs] Frequent, Occasional, Rare (most watched first, then oldest added, so an import keeps its file order) and,
 * in [RefreshMode.SMART] with [smart] on, leaves out the ones not due at [now]. A failed channel is always due; a channel
 * stopped by a source limit is due once its retry time has passed. Smart updates off: every subscription, in the given order.
 */
public fun planRound(
    subs: List<Subscription>,
    signals: Map<SubKey, ChannelSignals>,
    cadences: TierCadences,
    now: Long,
    mode: RefreshMode,
    smart: Boolean,
): RoundPlan {
    if (!smart) return RoundPlan(subs)
    val signalOf = { s: Subscription -> signals[s.key] ?: ChannelSignals() }
    val ordered = subs.sortedWith(
        compareBy<Subscription> { signalOf(it).watch.tier.ordinal }.thenByDescending { signalOf(it).watch.score }.thenBy { it.addedAtMillis },
    )
    if (mode == RefreshMode.ALL) return RoundPlan(ordered)
    val byTier = ArrayList<SubKey>()
    val byCadence = ArrayList<SubKey>()
    val due = ordered.filter { sub ->
        val retryAt = sub.sourceLimitRetryAt()
        if (retryAt != null) return@filter retryAt <= now
        if (sub.lastError != null) return@filter true
        val s = signalOf(sub)
        if (nextCheckAt(sub.lastRefreshMillis, s.watch.tier, s.cadence, cadences) <= now) return@filter true
        if (nextCheckAt(sub.lastRefreshMillis, s.watch.tier, null, cadences) <= now) byCadence += sub.key else byTier += sub.key
        false
    }
    return RoundPlan(due, byTier, byCadence)
}

/** On by default; off = every subscription every refresh, paced by the Pacer. */
public val SmartUpdatesPref: Pref<Boolean> = boolPref("updates.smart", PrefScope.SYNCED, true)

private fun cadencePref(tier: WatchTier, default: Long): Pref<Long> =
    Pref("updates.cadence.${tier.name.lowercase()}", PrefScope.SYNCED, default, Long::toString) { it.toLongOrNull()?.takeIf { v -> v >= 0 } }

public fun tierCadencePref(tier: WatchTier): Pref<Long> = cadencePref(tier, TierCadences()[tier])

public fun Library.tierCadences(): Flow<TierCadences> =
    combine(WatchTier.entries.map { pref(tierCadencePref(it)) }) { (f, o, r) -> TierCadences(f, o, r) }

internal suspend fun Library.tierCadencesNow(): TierCadences =
    TierCadences(prefValue(tierCadencePref(WatchTier.FREQUENT)), prefValue(tierCadencePref(WatchTier.OCCASIONAL)), prefValue(tierCadencePref(WatchTier.RARE)))

// why: tiers come from history, cadence from the known uploads already in the feed, so planning a round costs no calls
internal suspend fun Library.channelSignals(): Map<SubKey, ChannelSignals> {
    val watch = watchTiers(db.history().list(), clock())
    val uploads = db.feed().publishedTimes().groupBy({ SubKey(it.source, it.creatorId) }, { it.publishedAtMillis })
    return (watch.keys + uploads.keys).associateWith { k -> ChannelSignals(watch[k] ?: UNWATCHED, uploads[k]?.let(::uploadCadence)) }
}

// why: kept in lastError (no schema change); a source limit is not a failure, so readers ask [failed], and SubscriptionDao.observeFailed leaves it out
private const val SOURCE_LIMIT_PREFIX = "source-limit@"

/** The lastError of a channel whose refresh the source's rate limit stopped; retried at [retryAt]. */
public fun sourceLimitError(retryAt: Long): String = SOURCE_LIMIT_PREFIX + retryAt

/** When a channel stopped by a source limit is retried; null when it was not. */
public fun Subscription.sourceLimitRetryAt(): Long? =
    lastError?.takeIf { it.startsWith(SOURCE_LIMIT_PREFIX) }?.removePrefix(SOURCE_LIMIT_PREFIX)?.toLongOrNull()

/** The last refresh failed (a source limit is not a failure). */
public val Subscription.failed: Boolean get() = lastError != null && sourceLimitRetryAt() == null
