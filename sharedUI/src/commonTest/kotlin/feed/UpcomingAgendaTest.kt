package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.ForecastReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Occurrence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Upcoming
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingDay
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val DAY = 24 * 3_600_000L

/** How the agenda of Upcoming groups its days, what a month's grid holds, and how the filters read (docs/ui.md). */
class UpcomingAgendaTest {
    // why: 2026-12-16 is a Wednesday
    private val today = LocalDate(2026, 12, 16)

    private fun expected(name: String, date: LocalDate, gapDays: Int = 7, confidence: Confidence = Confidence.USUAL_DAY, daily: Boolean = false) = Expected(
        Subscription("rss", name, name),
        Occurrence(date, confidence),
        ForecastReason(emptyList(), gapDays * DAY, null, null),
        daily,
        emptySet(),
        null,
        null,
        ContentVisibility.SHOW,
    )

    private fun agenda(vararg releases: Expected, oneByOne: Boolean = false) = Upcoming(today, releases.groupBy { it.occurrence.date }.map { (date, all) -> UpcomingDay(date, emptyList(), all) }.sortedBy { it.date }, emptySet(), emptyList())
        .agenda(DayOfWeek.MONDAY, oneByOne)

    @Test fun nearDaysHaveAHeadingEachAndTheRestAreByWeekAndMonth() {
        val sections = agenda(
            expected("a", today),
            expected("b", LocalDate(2026, 12, 17)),
            expected("c", LocalDate(2026, 12, 20)),
            expected("d", LocalDate(2026, 12, 21)),
            expected("e", LocalDate(2026, 12, 27)),
            expected("f", LocalDate(2026, 12, 28)),
            expected("g", LocalDate(2027, 1, 5)),
        )

        assertEquals(listOf(AgendaSpan.Today, AgendaSpan.Tomorrow, AgendaSpan.Day, AgendaSpan.Week, AgendaSpan.LaterInMonth, AgendaSpan.Month), sections.map { it.span })
        assertEquals(listOf("d", "e"), sections.single { it.span == AgendaSpan.Week }.expected.map { it.follow.creatorId })
        assertEquals(LocalDate(2027, 1, 1), sections.last().date)
        assertEquals(listOf(false, false, false, true, true, true), sections.map { it.dated }, "a heading of one day has the date for its rows")
    }

    @Test fun aWeeklyFollowIsListedOnceAndARareOrScheduledOneEachTime() {
        val weeks = listOf(LocalDate(2026, 12, 18), LocalDate(2026, 12, 25), LocalDate(2027, 1, 1))
        fun dates(gapDays: Int, confidence: Confidence) = agenda(*weeks.map { expected("a", it, gapDays, confidence) }.toTypedArray()).flatMap { it.expected }.map { it.occurrence.date }

        assertEquals(weeks.take(1), dates(7, Confidence.USUAL_DAY))
        assertEquals(weeks, dates(30, Confidence.ESTIMATE))
        assertEquals(weeks, dates(7, Confidence.SCHEDULED))
    }

    @Test fun dailyFollowsAreCountedApartUnlessListedOneByOne() {
        val releases = arrayOf(expected("a", today), expected("news", today, gapDays = 1, daily = true))

        val counted = agenda(*releases).single()
        assertEquals(listOf("a") to listOf("news"), counted.expected.map { it.follow.creatorId } to counted.daily.map { it.follow.creatorId })
        val listed = agenda(*releases, oneByOne = true).single()
        assertEquals(listOf("a", "news"), listed.expected.map { it.follow.creatorId })
        assertTrue(listed.daily.isEmpty())
    }

    @Test fun aDayThatIsOverIsNotInTheAgenda() = assertTrue(agenda(expected("a", LocalDate(2026, 12, 15))).isEmpty())

    @Test fun aMonthsGridHasItsWeeksWhole() {
        val monday = monthDays(LocalDate(2026, 12, 1), DayOfWeek.MONDAY)
        assertEquals(LocalDate(2026, 11, 30) to LocalDate(2027, 1, 3), monday.first() to monday.last())
        assertEquals(35, monday.size)
        val sunday = monthDays(LocalDate(2026, 12, 1), DayOfWeek.SUNDAY)
        assertEquals(LocalDate(2026, 11, 29) to LocalDate(2027, 1, 2), sunday.first() to sunday.last())
        // why: a February that starts on the week's first day fills four weeks and no more
        assertEquals(28, monthDays(LocalDate(2027, 2, 1), DayOfWeek.MONDAY).size)
    }

    private fun confidence(value: Confidence) = FacetValue(FacetKind.CONFIDENCE, value.name)

    @Test fun leavingOutHowSureADateIsKeepsTheOthers() {
        val picks = FacetSelection(excluded = mapOf(FacetKind.CONFIDENCE to setOf(confidence(Confidence.ESTIMATE)))).upcomingPicks("")

        assertEquals(setOf(Confidence.SCHEDULED, Confidence.USUAL_DAY), picks.filter.confidences)
        assertTrue(picks.expected)
        val none = FacetSelection(excluded = mapOf(FacetKind.CONFIDENCE to Confidence.entries.mapTo(HashSet(), ::confidence))).upcomingPicks("")
        assertFalse(none.expected, "with every one left out nothing is expected, and not everything")
    }

    @Test fun theSwitchesAndTheSearchReachTheFilter() {
        val picks = FacetSelection(included = mapOf(FacetKind.STATUS to setOf(startedFacet, dailyFacet))).upcomingPicks("moon")

        assertTrue(picks.filter.started)
        assertTrue(picks.oneByOne)
        assertEquals("moon", picks.filter.text)
        assertTrue(picks.filter.confidences.isEmpty())
    }
}
