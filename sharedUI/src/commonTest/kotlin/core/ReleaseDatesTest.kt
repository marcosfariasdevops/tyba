package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WeeklySlot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.ForecastReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Occurrence
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

private const val DAY = 24 * 3_600_000L

/** How the date of a release and its rhythm are said, in Upcoming and on a followed page (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class ReleaseDatesTest : UiTest() {
    private val date = LocalDate(2027, 1, 14)

    private fun release(at: Occurrence, gapDays: Int? = null, slot: WeeklySlot? = null, type: ContentType = ContentType.COMIC) = Expected(
        Subscription("rss", "c1", "Alpha"),
        at,
        ForecastReason(emptyList(), gapDays?.let { it * DAY }, slot, null),
        false,
        emptySet(),
        type,
        null,
        ContentVisibility.SHOW,
    )

    @Test fun aGapIsSaidInTheUnitItIsNear() {
        val said = mapOf(
            1 to Cadence(1, CadenceUnit.DAY), 3 to Cadence(3, CadenceUnit.DAY), 7 to Cadence(1, CadenceUnit.WEEK), 10 to Cadence(10, CadenceUnit.DAY), 14 to Cadence(2, CadenceUnit.WEEK),
            30 to Cadence(1, CadenceUnit.MONTH), 45 to Cadence(6, CadenceUnit.WEEK), 61 to Cadence(2, CadenceUnit.MONTH), 91 to Cadence(3, CadenceUnit.MONTH),
        )

        assertEquals(said, said.mapValues { (days, _) -> cadenceOf(days * DAY) })
    }

    @Test fun aRangeNamesItsMonthOnce() = runComposeUiTest {
        setContent {
            Text(dateRange(LocalDate(2027, 1, 11), LocalDate(2027, 1, 17)))
            Text(dateRange(LocalDate(2027, 1, 28), LocalDate(2027, 2, 3)))
        }
        onNodeWithText("Jan 11 – 17").assertExists()
        onNodeWithText("Jan 28 – Feb 3").assertExists()
    }

    @Test fun aDateSaysHowSureItIs() = runComposeUiTest {
        setContent {
            Text(Occurrence(date, Confidence.ESTIMATE).whenText(dated = false))
            Text(Occurrence(date, Confidence.USUAL_DAY).whenText(dated = true))
            Text(Occurrence(date, Confidence.ESTIMATE, due = LocalDate(2027, 1, 9)).whenText(dated = false))
        }
        onNodeWithText("Around Jan 14").assertExists()
        onNodeWithText("Jan 14").assertExists()
        onNodeWithText("Late · due Jan 9").assertExists()
    }

    @Test fun aRhythmIsSaidByItsWeekdayOrItsGap() = runComposeUiTest {
        val at = Occurrence(date, Confidence.USUAL_DAY)
        setContent {
            Text(release(at, 7, WeeklySlot(DayOfWeek.THURSDAY, 720)).cadenceText().orEmpty())
            Text(release(at, 14, WeeklySlot(DayOfWeek.THURSDAY, 720)).whyText().orEmpty())
            Text(release(at.copy(confidence = Confidence.SCHEDULED)).whyText().orEmpty())
        }
        onNodeWithText("Thursdays").assertExists()
        onNodeWithText("Comes out about every 2 weeks.").assertExists()
        onNodeWithText("The source gave this date.").assertExists()
    }

    @Test fun aPagesLineNamesTheNextEntryAndOpensItInUpcoming() = runComposeUiTest {
        val shell = testShell()
        setContent { TestHost(testGraph(), shell = shell) { NextReleaseLine(release(Occurrence(date, Confidence.ESTIMATE, number = 5.0), 30)) } }
        onNodeWithText("Chapter 5 expected around Jan 14").assertExists()
        onNodeWithTag("next-release-open").performClick()
        assertEquals(SubKey("rss", "c1"), shell.nav.upcomingFocus)
    }
}
