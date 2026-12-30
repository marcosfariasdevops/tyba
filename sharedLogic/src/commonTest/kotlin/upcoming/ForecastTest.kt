package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WeeklySlot
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val UTC = TimeZoneContext.System.get("UTC")

private fun at(date: LocalDate, hour: Int = 18, minute: Int = 0): Long = LocalDateTime(date, LocalTime(hour, minute)).toInstant(UTC, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

private fun day(year: Int, month: Int, day: Int) = LocalDate(year, month, day)

private fun LocalDate.days(n: Int) = plus(n, DateTimeUnit.DAY)

private fun forecastAt(now: Long, releases: List<Release>, ongoing: Boolean? = null) = forecast(releases, now, ongoing, UTC)

class ForecastTest {
    /** Episodes 4 to 8 of a monthly series: 31, 30, 30 and 32 days apart. */
    private val monthly = listOf(day(2026, 8, 14), day(2026, 9, 14), day(2026, 10, 14), day(2026, 11, 13), day(2026, 12, 15))
        .mapIndexed { i, d -> Release(at(d), number = 4.0 + i, section = 1, itemId = "e${4 + i}") }

    // why: 2026-12-04 is a Friday
    private val friday = day(2026, 12, 4)

    private fun every(days: Int, count: Int, last: LocalDate = friday, hour: Int = 21) = (0 until count).map { Release(at(last.minus(days * it, DateTimeUnit.DAY), hour)) }

    @Test fun aMonthlySeriesIsExpectedInSeveralMonthsAndEachIsLessSure() {
        val found = assertNotNull(forecastAt(at(day(2026, 12, 20)), monthly))

        val next = found.occurrences.first()
        assertEquals(Confidence.ESTIMATE, next.confidence)
        assertEquals(31, day(2026, 12, 15).daysUntil(next.date), "a usual gap after the last release")
        assertTrue(next.from < next.date && next.date < next.to)
        assertEquals(listOf(9.0, 10.0, 11.0), found.occurrences.map { it.number })
        assertEquals(listOf(1, 2, 3), found.occurrences.map { it.date.month.ordinal + 1 })
        val reach = found.occurrences.map { it.from.daysUntil(it.to) }
        assertEquals(reach.sorted(), reach)
        assertTrue(found.occurrences.all { it.atMillis == null && !it.late })
        assertFalse(found.daily)
    }

    @Test fun theReasonListsTheLastReleasesWithTheirGaps() {
        val reason = assertNotNull(forecastAt(at(day(2026, 12, 20)), monthly, ongoing = true)).reason

        assertEquals(listOf(8.0 to 32, 7.0 to 30, 6.0 to 30, 5.0 to 31, 4.0 to null), reason.releases.map { it.number to it.gapDays })
        assertEquals(day(2026, 12, 15), reason.releases.first().date)
        assertEquals(true, reason.ongoing)
        assertEquals(30L * DAY_MILLIS + DAY_MILLIS / 2, reason.gapMillis)
        assertNull(reason.slot)
    }

    @Test fun nothingIsSaidOfTooFewReleasesAPausedFollowOrAFinishedSeries() {
        assertNull(forecastAt(at(day(2026, 12, 20)), monthly.takeLast(2)))
        assertNull(forecastAt(at(day(2027, 4, 1)), monthly), "more than three gaps of silence")
        assertNull(forecastAt(at(day(2026, 12, 20)), monthly, ongoing = false))
        assertNull(forecastAt(at(day(2026, 12, 20)), emptyList()))
    }

    @Test fun releasesWithoutARhythmSayNothing() {
        val days = listOf(0, 3, 40, 44, 90, 95, 120).map { Release(at(day(2026, 8, 1).days(it))) }

        assertNull(forecastAt(at(day(2026, 12, 1)), days))
    }

    @Test fun aSkippedMonthDoesNotEndARhythm() {
        val days = listOf(0, 30, 60, 120, 150, 180).map { Release(at(day(2026, 1, 1).days(it))) }

        val found = assertNotNull(forecastAt(at(day(2026, 1, 1).days(185)), days))

        assertEquals(day(2026, 1, 1).days(210), found.occurrences.first().date)
    }

    @Test fun aWeeklySlotIsExpectedOnItsWeekdayAtItsTime() {
        val found = assertNotNull(forecastAt(at(friday.days(2)), every(7, 6)))

        val next = found.occurrences.first()
        assertEquals(Occurrence(friday.days(7), Confidence.USUAL_DAY, atMillis = at(friday.days(7), 21)), next)
        assertTrue(found.occurrences.all { it.date.dayOfWeek == DayOfWeek.FRIDAY })
        assertEquals(13, found.occurrences.size, "every Friday of three months")
        assertEquals(WeeklySlot(DayOfWeek.FRIDAY, 21 * 60), found.reason.slot)
        assertFalse(found.daily)
    }

    @Test fun aFollowThatPostsEverySecondWeekSkipsTheOneBetween() {
        val found = assertNotNull(forecastAt(at(friday.days(2)), every(14, 6)))

        assertEquals(listOf(friday.days(14), friday.days(28)), found.occurrences.take(2).map { it.date })
        assertEquals(Confidence.USUAL_DAY, found.occurrences.first().confidence)
    }

    @Test fun aReleaseADayEarlyIsThatWeeksOne() {
        val found = assertNotNull(forecastAt(at(friday.days(6), 22), every(7, 5) + Release(at(friday.days(6), 21))))

        assertEquals(friday.days(14), found.occurrences.first().date)
    }

    @Test fun aWeeklyReleaseIsLateSixHoursAfterItsTime() {
        val due = friday.days(7)
        assertFalse(assertNotNull(forecastAt(at(due, 23), every(7, 6))).occurrences.first().late)

        val found = assertNotNull(forecastAt(at(due.days(1), 4), every(7, 6)))

        assertEquals(Occurrence(due.days(1), Confidence.USUAL_DAY, due = due), found.occurrences.first())
        assertEquals(friday.days(14), found.occurrences[1].date, "the next one stands where it did")
        assertEquals(1, found.occurrences.count { it.late })
    }

    @Test fun aLateReleaseGivesWayToTheOneExpectedToday() {
        val found = assertNotNull(forecastAt(at(friday.days(14), 12), every(7, 6)))

        assertEquals(friday.days(14), found.occurrences.first().date)
        assertFalse(found.occurrences.first().late)
    }

    @Test fun anEstimateIsLateOnlyOnceItsDaysArePast() {
        val next = assertNotNull(forecastAt(at(day(2026, 12, 20)), monthly)).occurrences.first()

        val onTime = assertNotNull(forecastAt(at(next.to), monthly)).occurrences.first()
        assertFalse(onTime.late)
        assertEquals(next.to, onTime.date, "listed on today while it may still come")
        assertEquals(next.from to next.to, onTime.from to onTime.to)

        val late = assertNotNull(forecastAt(at(next.to.days(1)), monthly)).occurrences.first()
        assertTrue(late.late)
        assertEquals(next.date, late.due)
        assertEquals(next.to.days(1), late.date)
        assertEquals(9.0, late.number)
    }

    @Test fun aDailyFollowIsMarkedAndNeverLate() {
        val found = assertNotNull(forecastAt(at(friday.days(2), 23), every(1, 24, hour = 9)))

        assertTrue(found.daily)
        assertEquals(friday.days(2), found.occurrences.first().date)
        assertEquals(at(friday.days(2), 9), found.occurrences.first().atMillis)
        assertTrue(found.occurrences.none { it.late })
        assertEquals(listOf(1), found.occurrences.map { it.date }.zipWithNext { a, b -> a.daysUntil(b) }.distinct())
    }

    @Test fun aDailyFollowThatRestsOnWeekendsIsNotExpectedThen() {
        val days = (0 until 28).map { friday.minus(it, DateTimeUnit.DAY) }.filter { it.dayOfWeek !in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) }.map { Release(at(it, 9)) }

        val found = assertNotNull(forecastAt(at(friday, 12), days))

        assertTrue(found.daily)
        assertEquals(friday.days(3), found.occurrences.first().date)
        assertTrue(found.occurrences.none { it.date.dayOfWeek == DayOfWeek.SATURDAY || it.date.dayOfWeek == DayOfWeek.SUNDAY })
    }

    @Test fun anAnnouncedDateTakesThePlaceOfTheOneItStandsFor() {
        val announced = Release(at(day(2027, 1, 12)), number = 9.0, section = 1, itemId = "e9")

        val found = assertNotNull(forecastAt(at(day(2026, 12, 20)), monthly + announced))

        assertEquals(Occurrence(day(2027, 1, 12), Confidence.SCHEDULED, atMillis = announced.atMillis, number = 9.0, section = 1, itemId = "e9"), found.occurrences.first())
        assertEquals(listOf(Confidence.ESTIMATE), found.occurrences.drop(1).map { it.confidence }.distinct())
        assertEquals(10.0, found.occurrences[1].number)
        assertEquals(2, found.occurrences[1].date.month.ordinal + 1)
    }

    @Test fun anAnnouncedDateCountsWithoutARhythmAndAfterTheEnd() {
        val announced = Release(at(day(2027, 1, 12)))

        assertEquals(listOf(Confidence.SCHEDULED), assertNotNull(forecastAt(at(day(2026, 12, 20)), listOf(announced))).occurrences.map { it.confidence })
        assertEquals(1, assertNotNull(forecastAt(at(day(2026, 12, 20)), monthly + announced, ongoing = false)).occurrences.size)
        assertNull(forecastAt(at(day(2026, 12, 20)), listOf(Release(at(day(2027, 3, 21))))), "further ahead than Upcoming looks")
    }

    @Test fun severalEntriesOfADayAreOneRelease() {
        val pairs = monthly.flatMap { listOf(it.copy(number = assertNotNull(it.number) * 2 - 1), it.copy(atMillis = it.atMillis + 1, number = assertNotNull(it.number) * 2)) }

        val found = assertNotNull(forecastAt(at(day(2026, 12, 20)), pairs))

        assertEquals(17.0, found.occurrences.first().number)
        assertNull(found.occurrences[1].number, "two entries a day do not tell the number of the one after")
        assertEquals(5, found.reason.releases.size)
    }

    @Test fun aChannelHasNoNumbers() {
        val found = assertNotNull(forecastAt(at(friday.days(2)), every(7, 6)))

        assertTrue(found.occurrences.all { it.number == null })
    }
}
