package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.BIWEEKLY_MAX_GAP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAILY_MAX_GAP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.SLOT_WINDOW_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WeeklySlot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isPaused
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.uploadCadence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.weeklySlot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.time.Instant

/** How far ahead Upcoming looks, in months. */
public const val FORECAST_MONTHS: Int = 3

/** How sure an expected release is: the source gave the date, the follow posts on that weekday, or its usual gap points there. */
public enum class Confidence { SCHEDULED, USUAL_DAY, ESTIMATE }

/** One release a forecast goes by; a time after now is a date the source announced. [number] and [section] are its place in its series. */
public data class Release(val atMillis: Long, val number: Double? = null, val section: Int? = null, val itemId: String? = null)

/**
 * One expected release. [date] is the day it is listed under and [from] to [to] the days it may come on, the same day unless it is an estimate.
 * [atMillis]: the announced time, or the usual one of a [Confidence.USUAL_DAY]; null when only the day is known. [due] is set when the release is late: the day
 * it was expected, with [date] as today. [number] is the entry it will be when the numbers so far tell, and [itemId] the announced item.
 */
public data class Occurrence(
    val date: LocalDate,
    val confidence: Confidence,
    val from: LocalDate = date,
    val to: LocalDate = date,
    val atMillis: Long? = null,
    val due: LocalDate? = null,
    val number: Double? = null,
    val section: Int? = null,
    val itemId: String? = null,
) {
    /** Whether it was expected before and is not out. */
    val late: Boolean get() = due != null
}

/** A day with a release: its newest time, the furthest entry of it, and the days since the release before; null for the first known. */
public data class PastRelease(val date: LocalDate, val atMillis: Long, val number: Double? = null, val section: Int? = null, val gapDays: Int? = null)

/**
 * Why a forecast says what it says: the last releases, newest first, the usual gap between them, the weekday and time of a follow that has them, and
 * whether the source says that the series goes on ([ongoing], null when it does not say).
 */
public data class ForecastReason(val releases: List<PastRelease>, val gapMillis: Long?, val slot: WeeklySlot?, val ongoing: Boolean?)

/** The next releases of one follow in order, the late one first. [daily]: it posts about every day, so a list may collapse it. */
public data class Forecast(val occurrences: List<Occurrence>, val reason: ForecastReason, val daily: Boolean)

/** How many release days a rhythm is read from; older ones say what it was. */
private const val RHYTHM_RELEASES = 9
private const val MIN_RELEASES = 3
private const val REASON_RELEASES = 6

/** How many release days tell on which weekdays a daily follow does not post. */
private const val WEEKDAY_SAMPLE = 10
private const val WEEKDAY_WINDOW = 20

// why: a skipped month or a double week must not end a rhythm, while two gaps have to agree with each other
private const val STEADY_PARTS = 3
private const val STEADY_OF = 4
private const val GAP_TOLERANCE = 0.35
private const val MIN_TOLERANCE_MILLIS: Double = 1.5 * DAY_MILLIS

/** The local day of [atMillis]. */
internal fun localDate(atMillis: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(atMillis).toLocalDateTime(zone).date

private fun LocalDate.at(minuteOfDay: Int, zone: TimeZone): Long = LocalDateTime(this, LocalTime(minuteOfDay / 60, minuteOfDay % 60)).toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

/**
 * What the [releases] of one follow say at [now] of its next ones, up to [FORECAST_MONTHS] ahead, null when they say nothing. Announced dates always count. The
 * rest needs 3 days with a release, a follow that has not stopped ([isPaused]), a series that its source does not call finished ([ongoing]), and one of:
 * - about a release a day: every weekday it posts on, at its usual time;
 * - a [weeklySlot], every week or every second one: that weekday and time;
 * - a steady gap: the day a gap after the last release, and the ones after, each less sure, until two of them would run into each other.
 */
public fun forecast(releases: Collection<Release>, now: Long, ongoing: Boolean? = null, zone: TimeZone = systemTimeZone()): Forecast? {
    val today = localDate(now, zone)
    val horizon = today.plus(FORECAST_MONTHS, DateTimeUnit.MONTH)
    val (out, announced) = releases.partition { it.atMillis <= now }
    val days = releaseDays(out, zone)
    val scheduled = announced.sortedBy { it.atMillis }.map { Occurrence(localDate(it.atMillis, zone), Confidence.SCHEDULED, atMillis = it.atMillis, number = it.number, section = it.section, itemId = it.itemId) }
        .filter { it.date <= horizon }
    val rhythm = if (ongoing == false) null else rhythmOf(days, now, zone)
    val expected = rhythm?.let { r -> withLate(r, today, now).takeWhile { it.date <= horizon }.filterNot { r.isAnnounced(it, scheduled) }.toList() }.orEmpty()
    val occurrences = (numbered(expected, days, announced) + scheduled).sortedWith(compareBy({ !it.late }, { it.date }, { it.atMillis ?: Long.MAX_VALUE }))
    if (occurrences.isEmpty()) return null
    val reason = ForecastReason(days.takeLast(REASON_RELEASES).asReversed(), uploadCadence(days.takeLast(RHYTHM_RELEASES).map { it.atMillis })?.typicalGapMillis, (rhythm as? Rhythm.Weekly)?.slot, ongoing)
    return Forecast(occurrences, reason, daily = rhythm is Rhythm.Daily)
}

private fun releaseDays(out: List<Release>, zone: TimeZone): List<PastRelease> {
    val days = out.groupBy { localDate(it.atMillis, zone) }.entries.sortedBy { it.key }.map { (date, all) ->
        val furthest = all.maxWith(compareBy({ it.section ?: Int.MIN_VALUE }, { it.number ?: Double.NEGATIVE_INFINITY }))
        PastRelease(date, all.maxOf { it.atMillis }, furthest.number, furthest.section)
    }
    return days.mapIndexed { i, day -> if (i == 0) day else day.copy(gapDays = days[i - 1].date.daysUntil(day.date)) }
}

/** How a follow posts: [dates] are its next releases in order from the last one on, whatever today is. */
private sealed interface Rhythm {
    val dates: Sequence<Occurrence>

    /** Whether [expected] is already out of its time at [now]. */
    fun isLate(expected: Occurrence, today: LocalDate, now: Long): Boolean

    /** Whether one of [scheduled] is the release that [expected] stands for. */
    fun isAnnounced(expected: Occurrence, scheduled: List<Occurrence>): Boolean

    class Daily(override val dates: Sequence<Occurrence>) : Rhythm {
        // why: a day without a post is no news for a follow that posts tomorrow again
        override fun isLate(expected: Occurrence, today: LocalDate, now: Long) = false
        override fun isAnnounced(expected: Occurrence, scheduled: List<Occurrence>) = scheduled.any { it.date == expected.date }
    }

    class Weekly(val slot: WeeklySlot, private val weeks: Int, override val dates: Sequence<Occurrence>) : Rhythm {
        override fun isLate(expected: Occurrence, today: LocalDate, now: Long) = expected.date < today || now > (expected.atMillis ?: now) + SLOT_WINDOW_MILLIS
        override fun isAnnounced(expected: Occurrence, scheduled: List<Occurrence>) = scheduled.standFor(expected, days = 1, lateDays = 7 * weeks)
    }

    class Steady(private val gapDays: Double, override val dates: Sequence<Occurrence>) : Rhythm {
        override fun isLate(expected: Occurrence, today: LocalDate, now: Long) = expected.to < today
        override fun isAnnounced(expected: Occurrence, scheduled: List<Occurrence>) = scheduled.standFor(expected, days = (gapDays / 2).toInt(), lateDays = ceil(gapDays).toInt())
    }
}

private fun List<Occurrence>.standFor(expected: Occurrence, days: Int, lateDays: Int): Boolean = any { abs(it.date.daysUntil(expected.date)) <= if (expected.late) lateDays else days }

private fun rhythmOf(all: List<PastRelease>, now: Long, zone: TimeZone): Rhythm? {
    val days = all.takeLast(RHYTHM_RELEASES)
    if (days.size < MIN_RELEASES) return null
    val times = days.map { it.atMillis }
    val gap = uploadCadence(times)?.typicalGapMillis ?: return null
    if (isPaused(gap, times.last(), now)) return null
    val slot = weeklySlot(times, zone)
    if (slot != null && gap in DAILY_MAX_GAP_MILLIS + 1..BIWEEKLY_MAX_GAP_MILLIS) return weekly(days, slot, gap, zone)
    val spread = steadySpread(times, gap) ?: return null
    return if (gap <= DAILY_MAX_GAP_MILLIS) daily(all, now, zone) else steady(days.last().date, gap, spread, localDate(now, zone))
}

/** How far the gaps between [times] that fit [gap] stray from it, null when too few of them fit. */
private fun steadySpread(times: List<Long>, gap: Long): Double? {
    val tolerance = maxOf(gap * GAP_TOLERANCE, MIN_TOLERANCE_MILLIS)
    val strays = times.zipWithNext { a, b -> abs(b - a - gap).toDouble() }
    val fitting = strays.filter { it <= tolerance }
    return if (fitting.size * STEADY_OF >= strays.size * STEADY_PARTS) fitting.max() else null
}

private fun daily(all: List<PastRelease>, now: Long, zone: TimeZone): Rhythm {
    val recent = all.takeLast(WEEKDAY_WINDOW)
    val weekdays = recent.mapTo(HashSet()) { it.date.dayOfWeek }
    val minutes = recent.takeLast(RHYTHM_RELEASES).map { r -> Instant.fromEpochMilliseconds(r.atMillis).toLocalDateTime(zone).let { it.hour * 60 + it.minute } }.sorted()
    val usual = minutes[minutes.size / 2]
    val first = maxOf(all.last().date.plus(1, DateTimeUnit.DAY), localDate(now, zone))
    val dates = generateSequence(first) { it.plus(1, DateTimeUnit.DAY) }.filter { recent.size < WEEKDAY_SAMPLE || it.dayOfWeek in weekdays }
    return Rhythm.Daily(dates.map { Occurrence(it, Confidence.USUAL_DAY, atMillis = it.at(usual, zone)) })
}

private fun weekly(days: List<PastRelease>, slot: WeeklySlot, gap: Long, zone: TimeZone): Rhythm {
    val weeks = (gap / (7.0 * DAY_MILLIS)).roundToInt().coerceAtLeast(1)
    val last = days.last().date
    val anchor = days.last { it.date.dayOfWeek == slot.day }.date
    // why: a release the day before its weekday is that week's, only early
    val dates = generateSequence(anchor.plus(weeks, DateTimeUnit.WEEK)) { it.plus(weeks, DateTimeUnit.WEEK) }.dropWhile { it.minus(1, DateTimeUnit.DAY) <= last }
    return Rhythm.Weekly(slot, weeks, dates.map { Occurrence(it, Confidence.USUAL_DAY, atMillis = it.at(slot.minuteOfDay, zone)) })
}

private fun steady(last: LocalDate, gap: Long, spread: Double, today: LocalDate): Rhythm {
    val gapDays = gap.toDouble() / DAY_MILLIS
    val firstReach = ceil(spread / DAY_MILLIS).coerceAtMost(floor(gapDays / 2))
    val dates = generateSequence(1) { it + 1 }.map { n ->
        val date = last.plus((n * gapDays).roundToInt(), DateTimeUnit.DAY)
        // why: each release is as far off as the ones before it together, which strays add up to as a square root
        val reach = (firstReach * sqrt(n.toDouble())).roundToInt()
        Occurrence(date, Confidence.ESTIMATE, from = date.minus(reach, DateTimeUnit.DAY), to = date.plus(reach, DateTimeUnit.DAY))
    }.withIndex().takeWhile { (i, it) -> i == 0 || it.from.daysUntil(it.to) < gapDays }.map { (_, it) ->
        // why: a release may still come on time after the middle of its days, and is listed today then
        if (it.date < today && it.to >= today) it.copy(date = today) else it
    }
    return Rhythm.Steady(gapDays, dates)
}

/** The dates of [rhythm] from [today] on, after the first one that did not come, as late; none is late when another one is expected today. */
private fun withLate(rhythm: Rhythm, today: LocalDate, now: Long): Sequence<Occurrence> {
    val missed = rhythm.dates.firstOrNull()?.takeIf { rhythm.isLate(it, today, now) } ?: return rhythm.dates
    val rest = rhythm.dates.drop(1).dropWhile { rhythm.isLate(it, today, now) }
    if (rest.firstOrNull()?.date == today) return rest
    return sequenceOf(Occurrence(today, missed.confidence, due = missed.date)) + rest
}

/** [expected] with the numbers their entries will have, when the last releases have them: the next one, and the ones after it when each release is one entry. */
private fun numbered(expected: List<Occurrence>, days: List<PastRelease>, announced: List<Release>): List<Occurrence> {
    val last = days.lastOrNull() ?: return expected
    val number = last.number ?: return expected
    val same = days.takeLast(MIN_RELEASES + 1).filter { it.section == last.section }.mapNotNull { it.number }
    val oneByOne = same.size >= 2 && same.zipWithNext { a, b -> b - a }.all { it == 1.0 }
    val reached = maxOf(number, announced.filter { it.section == last.section }.mapNotNull { it.number }.maxOrNull() ?: number)
    return expected.mapIndexed { i, it -> if (i == 0 || oneByOne) it.copy(number = floor(reached) + 1 + i, section = last.section) else it }
}
