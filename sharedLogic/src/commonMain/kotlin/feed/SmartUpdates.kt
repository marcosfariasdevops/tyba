package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.pow
import kotlin.time.Instant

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
public fun watchTiers(history: List<HistoryEntry>, now: Long): Map<SubKey, Watch> = history.mapNotNull { h -> h.creatorId?.let { SubKey(h.source, it) to h } }.groupBy({ it.first }, { it.second }).mapValues { (_, views) ->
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

/**
 * When a channel last checked at [lastCheck] is next due, from its own upload cadence only: not before 2/3 of its typical
 * upload gap has passed since its last upload, then at most every quarter gap (a day at most) while the upload is late, and
 * never later than [MAX_UNCHECKED_MILLIS] after the check. Too few uploads to tell = daily. Never checked = due now (0).
 */
public fun nextCheckAt(lastCheck: Long?, cadence: UploadCadence?): Long {
    if (lastCheck == null) return 0
    if (cadence == null) return lastCheck + DAY_MILLIS
    val byUploads = cadence.lastUploadMillis + cadence.typicalGapMillis * 2 / 3
    val recheck = lastCheck + minOf(cadence.typicalGapMillis / 4, DAY_MILLIS)
    return minOf(maxOf(byUploads, recheck), lastCheck + MAX_UNCHECKED_MILLIS)
}

/** The weekday and local minute of the day (0..1439) at which a channel usually posts. */
public data class WeeklySlot(val day: DayOfWeek, val minuteOfDay: Int)

internal const val SLOT_SAMPLE = 6
internal const val SLOT_MIN_MATCHES = 4
internal const val SLOT_TOLERANCE_MINUTES = 120
internal const val SLOT_FIRST_CHECK_MILLIS: Long = 30 * 60 * 1000L
internal const val SLOT_STEP_MILLIS: Long = HOUR_MILLIS
internal const val SLOT_WINDOW_MILLIS: Long = 6 * HOUR_MILLIS
private const val SLOT_SAFETY_MILLIS: Long = 3 * DAY_MILLIS + 12 * HOUR_MILLIS
private const val SLOT_EARLY_MILLIS: Long = 2 * HOUR_MILLIS

/**
 * The weekly slot of a channel: at least 4 of its newest 6 distinct uploads fall on one weekday within 2 h of each other
 * (local time in [zone]); the slot is that weekday at the members' median minute. Null when no such group exists.
 */
public fun weeklySlot(publishedAt: Collection<Long>, zone: TimeZone = TimeZoneContext.System.currentTimeZone()): WeeklySlot? {
    val local = publishedAt.distinct().sortedDescending().take(SLOT_SAMPLE).map { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone) }
    if (local.size < SLOT_MIN_MATCHES) return null
    // why: local is newest first, so maxByOrNull (first max wins) gives a tie to the newer anchor
    val members = local.map { anchor ->
        local.filter { it.dayOfWeek == anchor.dayOfWeek && kotlin.math.abs(it.minuteOfDayLocal() - anchor.minuteOfDayLocal()) <= SLOT_TOLERANCE_MINUTES }
    }.maxByOrNull { it.size } ?: return null
    if (members.size < SLOT_MIN_MATCHES) return null
    val minutes = members.map { it.minuteOfDayLocal() }.sorted()
    val median = if (minutes.size % 2 == 1) minutes[minutes.size / 2] else (minutes[minutes.size / 2 - 1] + minutes[minutes.size / 2]) / 2
    return WeeklySlot(members.first().dayOfWeek, median)
}

private fun LocalDateTime.minuteOfDayLocal(): Int = hour * 60 + minute

/**
 * When a channel with a weekly [slot] last checked at [lastCheck] is next due. After each slot occurrence S it is checked at
 * S + 30 min and then hourly until S + 6 h, stopping once [lastUpload] shows this week's upload landed (at or after S - 2 h).
 * One safety check at S + 3.5 days comes outside the windows. Never checked = due now (0).
 */
public fun nextSlotCheckAt(lastCheck: Long?, lastUpload: Long?, slot: WeeklySlot, zone: TimeZone = TimeZoneContext.System.currentTimeZone()): Long {
    if (lastCheck == null) return 0
    val at = Instant.fromEpochMilliseconds(lastCheck).toLocalDateTime(zone)
    val time = LocalTime(slot.minuteOfDay / 60, slot.minuteOfDay % 60)

    // why: a week is added to the local date, not 168 hours, so a slot keeps its wall-clock time across a clock change
    fun startOf(date: LocalDate) = LocalDateTime(date, time).toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
    var day = at.date.minus((at.dayOfWeek.isoDayNumber - slot.day.isoDayNumber + 7) % 7, DateTimeUnit.DAY)
    if (startOf(day) > lastCheck) day = day.minus(1, DateTimeUnit.WEEK)
    val start = startOf(day)
    val done = lastUpload != null && lastUpload >= start - SLOT_EARLY_MILLIS
    if (!done) {
        val steps = (SLOT_WINDOW_MILLIS - SLOT_FIRST_CHECK_MILLIS) / SLOT_STEP_MILLIS
        val first = (0..steps).map { start + SLOT_FIRST_CHECK_MILLIS + it * SLOT_STEP_MILLIS }.firstOrNull { it > lastCheck }
        if (first != null) return first
    }
    val nextWindow = startOf(day.plus(1, DateTimeUnit.WEEK)) + SLOT_FIRST_CHECK_MILLIS
    // why: one check outside the windows each week catches an off-slot upload or a moved slot, and needs no stored state
    val safety = start + SLOT_SAFETY_MILLIS
    return if (safety > lastCheck) minOf(safety, nextWindow) else nextWindow
}

/** [nextSlotCheckAt] when the channel has a weekly [slot], else the gap-based [nextCheckAt] from its [cadence]. */
public fun nextCheckAt(lastCheck: Long?, cadence: UploadCadence?, slot: WeeklySlot?, zone: TimeZone = TimeZoneContext.System.currentTimeZone()): Long = if (slot != null) nextSlotCheckAt(lastCheck, cadence?.lastUploadMillis, slot, zone) else nextCheckAt(lastCheck, cadence)

/** SMART checks each channel by its upload cadence; ALL ("Refresh all") checks every subscription, still paced. */
public enum class RefreshMode { SMART, ALL }

/** The subscriptions a round refreshes, in order, and the ones it left for later by their upload cadence. */
public data class RoundPlan(val due: List<Subscription>, val skippedByCadence: List<SubKey> = emptyList()) {
    val skipped: Int get() = skippedByCadence.size
}

/** What a round needs to know about one subscription besides its row. */
public data class ChannelSignals(val watch: Watch = UNWATCHED, val cadence: UploadCadence? = null, val slot: WeeklySlot? = null)

/**
 * Orders [subs] Frequent, Occasional, Rare (most watched first, then oldest added, so an import keeps its file order) and,
 * in [RefreshMode.SMART] with [smart] on, leaves out the ones whose upload cadence says they are not due at [now]. A failed channel is always due; a channel
 * stopped by a source limit is due once its retry time has passed. Smart updates off: every subscription, in the given order.
 */
public fun planRound(
    subs: List<Subscription>,
    signals: Map<SubKey, ChannelSignals>,
    now: Long,
    mode: RefreshMode,
    smart: Boolean,
    zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): RoundPlan {
    if (!smart) return RoundPlan(subs)
    val signalOf = { s: Subscription -> signals[s.key] ?: ChannelSignals() }
    val ordered = subs.sortedWith(
        compareBy<Subscription> { signalOf(it).watch.tier.ordinal }.thenByDescending { signalOf(it).watch.score }.thenBy { it.addedAtMillis },
    )
    if (mode == RefreshMode.ALL) return RoundPlan(ordered)
    val byCadence = ArrayList<SubKey>()
    val due = ordered.filter { sub ->
        val retryAt = sub.sourceLimitRetryAt()
        if (retryAt != null) return@filter retryAt <= now
        if (sub.lastError != null) return@filter true
        if (signalOf(sub).let { nextCheckAt(sub.lastRefreshMillis, it.cadence, it.slot, zone) } <= now) return@filter true
        byCadence += sub.key
        false
    }
    return RoundPlan(due, byCadence)
}

/** On by default; off = every subscription every refresh, paced by the Pacer. */
public val SmartUpdatesPref: Pref<Boolean> = boolPref("updates.smart", PrefScope.SYNCED, true)

// why: kept in lastError (no schema change); a source limit is not a failure, so readers ask [failed], and SubscriptionDao.observeFailed leaves it out
internal const val SOURCE_LIMIT_PREFIX = "source-limit@"

/** The lastError of a channel whose refresh the source's rate limit stopped; retried at [retryAt]. */
public fun sourceLimitError(retryAt: Long): String = SOURCE_LIMIT_PREFIX + retryAt

/** When the source that failed with [this] may be asked again, by its own word; null when it asks for no pause. */
internal fun Throwable?.pausedUntil(now: Long): Long? = (this as? BuiltInFailure)?.pause?.let { now + it.inWholeMilliseconds }

/** What a refresh that failed at [now] stores as its subscription's `lastError`. */
internal fun Throwable.storedError(now: Long): String = pausedUntil(now)?.let(::sourceLimitError) ?: errorText()

/** When a channel stopped by a source limit is retried; null when it was not. */
public fun Subscription.sourceLimitRetryAt(): Long? = lastError?.takeIf { it.startsWith(SOURCE_LIMIT_PREFIX) }?.removePrefix(SOURCE_LIMIT_PREFIX)?.toLongOrNull()

/** The last refresh failed (a source limit is not a failure). */
public val Subscription.failed: Boolean get() = lastError != null && sourceLimitRetryAt() == null
