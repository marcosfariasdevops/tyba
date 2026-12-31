package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Released
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Upcoming
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

private const val WEEK_DAYS = 7

/** From this gap on a follow's later releases are listed too: there are few of them, and they are why one looks months ahead. */
private const val RARE_GAP_MILLIS = 25L * 24 * 3_600_000

/** The part of the agenda a heading names: near days one by one, the week after as one, and the rest by month. */
internal sealed interface AgendaSpan {
    data object Today : AgendaSpan

    data object Tomorrow : AgendaSpan

    data object Day : AgendaSpan

    data object Week : AgendaSpan

    /** What is left of a month that has days above it. */
    data object LaterInMonth : AgendaSpan

    data object Month : AgendaSpan
}

/**
 * One heading of the agenda from [date] on, what came out and what is [expected] under it, and the [daily] follows it counts in one row. Only a heading of a
 * single day leaves the date off its rows ([dated]).
 */
internal data class AgendaSection(val span: AgendaSpan, val date: LocalDate, val released: List<Released>, val expected: List<Expected>, val daily: List<Expected>) {
    /** Which section this is, for the keys of its rows: tomorrow and the week that starts with it have the same [date]. */
    val id: String get() = "$span/$date"
    val dated: Boolean get() = span == AgendaSpan.Week || span == AgendaSpan.LaterInMonth || span == AgendaSpan.Month
}

/** The first day of the week of this date, for weeks that start on [first]. */
internal fun LocalDate.weekStart(first: DayOfWeek): LocalDate = minus((dayOfWeek.isoDayNumber - first.isoDayNumber + WEEK_DAYS) % WEEK_DAYS, DateTimeUnit.DAY)

/** The weeks that hold the month of [month], whole: what a month's grid shows. */
internal fun monthDays(month: LocalDate, first: DayOfWeek): List<LocalDate> {
    val start = LocalDate(month.year, month.month, 1)
    val from = start.weekStart(first)
    val to = start.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).weekStart(first).plus(WEEK_DAYS - 1, DateTimeUnit.DAY)
    return List(from.daysUntil(to) + 1) { from.plus(it, DateTimeUnit.DAY) }
}

/**
 * The agenda of [this] from today on, for weeks that start on [first]: of each follow its next release, with the later ones only where the source gave their date or they
 * are rare, so a weekly channel does not fill it. The follows that post daily are one row of their day unless [daysOneByOne].
 */
internal fun Upcoming.agenda(first: DayOfWeek, daysOneByOne: Boolean): List<AgendaSection> {
    val listed = HashSet<Any>()
    val nextWeek = today.weekStart(first).plus(WEEK_DAYS, DateTimeUnit.DAY)
    val weekEnd = nextWeek.plus(WEEK_DAYS - 1, DateTimeUnit.DAY)
    fun spanOf(date: LocalDate): Pair<AgendaSpan, LocalDate> = when {
        date == today -> AgendaSpan.Today to date
        date == today.plus(1, DateTimeUnit.DAY) -> AgendaSpan.Tomorrow to date
        date < nextWeek -> AgendaSpan.Day to date
        date <= weekEnd -> AgendaSpan.Week to nextWeek
        date.year == weekEnd.year && date.month == weekEnd.month -> AgendaSpan.LaterInMonth to LocalDate(date.year, date.month, 1)
        else -> AgendaSpan.Month to LocalDate(date.year, date.month, 1)
    }

    val days = days.filter { it.date >= today }.map { day ->
        day.copy(
            released = if (day.date == today) day.released else emptyList(),
            expected = day.expected.filter { e -> listed.add(e.follow.key) || e.occurrence.confidence == Confidence.SCHEDULED || (e.reason.gapMillis ?: 0) >= RARE_GAP_MILLIS },
        )
    }
    return days.groupBy { spanOf(it.date) }.map { (at, held) ->
        val (daily, own) = held.flatMap { it.expected }.partition { it.daily && !daysOneByOne }
        AgendaSection(at.first, at.second, held.flatMap { it.released }, own, daily)
    }.filter { it.released.isNotEmpty() || it.expected.isNotEmpty() || it.daily.isNotEmpty() }
}
