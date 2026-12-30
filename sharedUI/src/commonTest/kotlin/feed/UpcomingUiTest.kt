package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.firstDayOfWeek
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** Issue #2295: Upcoming, the Feed's release calendar, as a list of days and as a month, with its filters, its details and the follows hidden from it. */
@OptIn(ExperimentalTestApi::class)
class UpcomingUiTest : UiTest() {
    private val graph: TestGraph = testGraph()
    private val seed = UpcomingSeed(graph, System.currentTimeMillis())
    private val played = mutableListOf<PlayItem>()

    private fun seeded(write: suspend UpcomingSeed.() -> Unit) = runBlocking { seed.write() }

    private fun row(follow: String, days: Int) = "upcoming-expected-$UPCOMING_SOURCE/$follow/${seed.ahead(days)}"

    private fun graphAt(now: Long, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TestGraph = testFixture(newGraph = { db, _ -> coreTestGraph(db = db, clock = { now }, defaultDispatcher = dispatcher) }).graph

    private fun ComposeUiTest.open(shell: Shell = testShell(), fontScale: Float = 1f, graph: TestGraph = this@UpcomingUiTest.graph, frame: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
        setContent {
            TestHost(graph, shell = shell) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { frame { FeedScreen({ played += it }, onOpenSubscriptions = {}) } }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-upcoming"))
        onNodeWithTag("feed-mode-upcoming").performClick()
        waitUntilAtLeastOneExists(hasTestTag("upcoming-view-agenda"))
        onNodeWithTag("feed-mode-upcoming").assertIsOn()
    }

    private fun ComposeUiTest.click(tag: String) {
        waitUntilAtLeastOneExists(hasTestTag(tag))
        // why: a sheet still on its way up is not where a touch would land
        onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test fun theAgendaListsReleasesUnderTheirDaysAndGoesBackToRecent() = runComposeUiTest(411, 1600) {
        seeded {
            monthly(last = 29)
            weekly(last = 7)
        }
        open()
        waitUntilAtLeastOneExists(hasTestTag(row("weekly", 0)))
        onNodeWithText("Today · ", substring = true).assertExists()
        onNodeWithText("Tomorrow · ", substring = true).assertExists()
        onNodeWithTag(row("monthly", 1)).assertExists()
        assertTrue(onAllNodes(hasText("Lantern Street")).fetchSemanticsNodes().isNotEmpty())

        onNodeWithTag("feed-mode-recent").performClick()
        waitUntilDoesNotExist(hasTestTag("upcoming-agenda"))
        onNodeWithTag("feed-mode-recent").assertIsOn()
    }

    @Test fun aReleaseSaysWhyOnASheetAndOpensItsWork() = runComposeUiTest(411, 1600) {
        seeded { monthly() }
        val stack = NavState()
        open(testShell(stack = stack))
        click(row("monthly", 20))
        waitUntilAtLeastOneExists(hasTestTag("upcoming-sheet"))
        waitUntilAtLeastOneExists(hasTestTag("upcoming-why"))
        onNodeWithText("Comes out about every month.").assertExists()
        assertEquals(3, onAllNodes(hasText("30 days after", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)

        click("upcoming-open-work")
        waitUntil { stack.shown.lastOrNull() is SeriesRoute }
        assertEquals("monthly", (stack.shown.last() as SeriesRoute).seriesId)
        waitUntilDoesNotExist(hasTestTag("upcoming-sheet"))
    }

    @Test fun aWidePaneTellsOfTheNextReleaseBesideTheList() = runComposeUiTest(1400, 900) {
        seeded {
            monthly()
            weekly()
        }
        open(testShell(large = true))
        waitUntilAtLeastOneExists(hasTestTag("upcoming-details"))
        onNodeWithTag(row("weekly", 2)).assertIsSelected()
        click(row("monthly", 20))
        waitUntil { onAllNodes(hasText("Comes out about every month.")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(row("monthly", 20)).assertIsSelected()
        onNodeWithTag("upcoming-sheet").assertDoesNotExist()
    }

    @Test fun aHiddenFollowCanComeBackFromTheMenu() = runComposeUiTest(1400, 900) {
        seeded {
            monthly()
            weekly()
        }
        open(testShell(large = true))
        waitUntilAtLeastOneExists(hasTestTag("upcoming-details"))
        click("upcoming-hide")
        waitUntilDoesNotExist(hasTestTag(row("weekly", 2)))

        // why: each row has a menu too, and the bar's is above them
        onAllNodes(hasContentDescription("More options")).onFirst().performClick()
        waitUntilAtLeastOneExists(hasText("Hidden from Upcoming (1)"))
        onNodeWithText("Hidden from Upcoming (1)").performClick()
        click("upcoming-show-again-$UPCOMING_SOURCE/weekly")
        waitUntilAtLeastOneExists(hasTestTag(row("weekly", 2)))
        onNodeWithText("Nothing is hidden any more.").assertExists()
    }

    @Test fun aReleaseNotifiesByItselfOnceNewUploadsDo() = runComposeUiTest(1400, 900) {
        seeded { monthly() }
        open(testShell(large = true))
        waitUntilAtLeastOneExists(hasText("Turn on New uploads in Settings"))
        runBlocking { graph.prefs.set(NewUploadsPref, true) }
        waitUntilAtLeastOneExists(hasText("Notify me when it is out"))
        click("upcoming-notify")
        waitUntilAtLeastOneExists(hasText("Notifies when it is out"))
        assertEquals(NotifyMode.ALWAYS, runBlocking { graph.db.subscriptions().list() }.single().notify)
    }

    @Test fun dailyChannelsAreOneRowUntilOpened() = runComposeUiTest(411, 1600) {
        seeded { daily() }
        open()
        waitUntilAtLeastOneExists(hasTestTag("upcoming-daily"))
        onNodeWithText("Night Desk").assertDoesNotExist()
        onNodeWithTag("upcoming-daily").performClick()
        waitUntilAtLeastOneExists(hasText("Night Desk"))
    }

    @Test fun theDailyRowsOfTomorrowAndOfTheWeekAfterOpenApartOnTheLastDayOfAWeek() = runComposeUiTest(411, 1600) {
        // why: tomorrow starts the next week then, so both headings are of the same date
        val today = LocalDate(2026, 12, 16).weekStart(firstDayOfWeek()).plus(6, DateTimeUnit.DAY)
        val now = millisAt(today)
        val weekEnd = graphAt(now)
        runBlocking {
            UpcomingSeed(weekEnd, now).run {
                daily(out = true)
                daily("weekdays", "Harbor Bulletin", out = true, free = ahead(1).dayOfWeek)
            }
        }
        open(graph = weekEnd)
        waitUntil { onAllNodes(hasTestTag("upcoming-daily")).fetchSemanticsNodes().size == 2 }

        onAllNodes(hasTestTag("upcoming-daily")).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("upcoming-expected-$UPCOMING_SOURCE/daily/${today.plus(1, DateTimeUnit.DAY)}"))
        onNodeWithTag("upcoming-expected-$UPCOMING_SOURCE/weekdays/${today.plus(2, DateTimeUnit.DAY)}").assertDoesNotExist()
        onAllNodes(hasTestTag("upcoming-daily"))[1].performClick()
        waitUntilAtLeastOneExists(hasTestTag("upcoming-expected-$UPCOMING_SOURCE/weekdays/${today.plus(2, DateTimeUnit.DAY)}"))
    }

    @Test fun theFiltersSwitchListsDailyChannelsAndLeavesNoChip() = runComposeUiTest(411, 1600) {
        seeded { daily() }
        open()
        waitUntilAtLeastOneExists(hasTestTag("upcoming-daily"))
        click("upcoming-filter-action")
        waitUntilAtLeastOneExists(hasTestTag("upcoming-filter-daily"))
        onNodeWithTag("upcoming-filter-daily").performScrollTo()
        click("upcoming-filter-daily")
        click("upcoming-filter-apply")
        waitUntilAtLeastOneExists(hasText("Night Desk"))
        onNodeWithTag("upcoming-daily").assertDoesNotExist()
        onNode(hasTestTag("upcoming-filter-action") and hasContentDescription("1", substring = true)).assertDoesNotExist()
    }

    @Test fun onlyWhatIsGoneOnWithNarrowsTheListAndItsChipLiftsIt() = runComposeUiTest(411, 1600) {
        seeded { monthly() }
        open()
        waitUntilAtLeastOneExists(hasTestTag(row("monthly", 20)))
        click("upcoming-filter-action")
        waitUntilAtLeastOneExists(hasTestTag("upcoming-filter-started"))
        onNodeWithTag("upcoming-filter-started").performScrollTo()
        click("upcoming-filter-started")
        click("upcoming-filter-apply")
        waitUntilDoesNotExist(hasTestTag(row("monthly", 20)))
        waitUntilAtLeastOneExists(hasText("Only what I'm watching or reading"))
    }

    @Test fun theMonthShowsItsDaysAndTheReleasesOfTheOnePicked() = runComposeUiTest(411, 1800) {
        seeded {
            monthly()
            weekly(last = 7)
        }
        open()
        click("upcoming-view-month")
        waitUntilAtLeastOneExists(hasTestTag("upcoming-day-${seed.today}"))
        onNodeWithTag("upcoming-day-${seed.today}").assertIsSelected()
        waitUntilAtLeastOneExists(hasTestTag(row("weekly", 0)))

        repeat(PAST_MONTHS) { onNodeWithTag("upcoming-previous").performClick() }
        waitForIdle()
        onNodeWithTag("upcoming-previous").assertIsNotEnabled()
        waitUntilAtLeastOneExists(hasTestTag("upcoming-day-empty"))
        onNodeWithTag("upcoming-today").performClick()
        waitUntilAtLeastOneExists(hasTestTag(row("weekly", 0)))
    }

    @Test fun aPastReleaseOpensFromItsDay() = runComposeUiTest(411, 1800) {
        seeded { weekly(last = 1) }
        open()
        click("upcoming-view-month")
        val day = seed.ago(1)
        waitUntilAtLeastOneExists(hasTestTag("upcoming-month"))
        waitForIdle()
        if (day.month != seed.today.month) onNodeWithTag("upcoming-previous").performClick()
        click("upcoming-day-$day")
        waitUntilAtLeastOneExists(hasTestTag("upcoming-released-$UPCOMING_SOURCE/weekly0"))
        onNodeWithTag("upcoming-released-$UPCOMING_SOURCE/weekly0").performScrollTo().performClick()
        assertEquals("weekly0", played.single().itemId)
    }

    @Test fun aWideMonthHasItsDayAndTheGridsMarksBesideIt() = runComposeUiTest(1400, 1100) {
        seeded {
            weekly(last = 7)
            premiere(days = 0)
        }
        open(testShell(large = true))
        click("upcoming-view-month")
        waitUntilAtLeastOneExists(hasTestTag("upcoming-legend"))
        click(row("weekly", 0))
        waitUntilAtLeastOneExists(hasTestTag("upcoming-details"))
        click("upcoming-day-back")
        waitUntilDoesNotExist(hasTestTag("upcoming-details"))
        waitUntilAtLeastOneExists(hasTestTag("upcoming-legend"))
    }

    @Test fun aMaskedReleaseKeepsItsNameToItself() = runComposeUiTest(1400, 900) {
        runBlocking {
            graph.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
            graph.prefs.set(SfwModePref, true)
            graph.prefs.set(SfwStylePref, SfwStyle.BLUR)
        }
        seeded { monthly(name = "Secret Nights", rating = ContentRating.EROTICA) }
        val label = runBlocking { getString(CoreRes.string.sfw_blurred) }
        open(testShell(large = true))
        waitUntilAtLeastOneExists(hasTestTag("upcoming-details"))
        assertTrue(onAllNodes(hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        onNode(hasText("Secret", substring = true), useUnmergedTree = true).assertDoesNotExist()
        onNode(hasContentDescription("Secret", substring = true), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun withoutFollowsItLeadsToSubscriptions() = runComposeUiTest {
        open()
        waitUntilAtLeastOneExists(hasText("Import subscriptions"))
    }

    @Test fun withoutARhythmItSaysWhatItNeeds() = runComposeUiTest {
        seeded { premiere(days = -2) }
        open()
        waitUntilAtLeastOneExists(hasText("Nothing expected yet"))
    }

    @Test fun aSearchThatFindsNothingNamesItsWord() = runComposeUiTest(1400, 900) {
        seeded { monthly() }
        open(testShell(large = true))
        waitUntilAtLeastOneExists(hasTestTag(row("monthly", 20)))
        onNodeWithTag("bar-search").performClick()
        waitUntilAtLeastOneExists(hasSetTextAction())
        onNode(hasSetTextAction()).performTextInput("zebra")
        waitUntilAtLeastOneExists(hasText("Nothing in Upcoming matches “zebra”."))
    }

    @Test fun aPagesNextReleaseOpensHere() = runComposeUiTest(1400, 900) {
        seeded {
            weekly()
            monthly()
        }
        val shell = testShell(large = true)
        setContent { TestHost(graph, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-recent"))
        runOnIdle { shell.nav.openUpcoming(SubKey(UPCOMING_SOURCE, "monthly")) }
        waitUntil { onAllNodes(hasTestTag(row("monthly", 20)) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        assertNull(shell.nav.upcomingFocus)
    }

    @Test fun theModesKeepTheirPlaceOnANarrowPhoneAtALargeFont() {
        listOf(320 to 1f, 360 to 1.3f, 390 to 2f).forEach { (width, scale) ->
            runComposeUiTest(width, 1200) {
                seeded { monthly() }
                open(fontScale = scale)
                val search = onNodeWithTag("bar-search").getUnclippedBoundsInRoot()
                val at = listOf("recent", "inbox", "upcoming").map { onNodeWithTag("feed-mode-$it").getUnclippedBoundsInRoot() }
                val _ = at.zipWithNext { a, b -> assertTrue(a.right <= b.left, "$width at $scale: $a, $b") }
                assertTrue(at.last().right <= search.left, "$width at $scale: ${at.last()}, $search")
                assertTrue(at.all { it.right - it.left >= 48.dp }, "$width at $scale")
                // why: a name with no room is an icon that says it
                listOf("Recent", "Inbox", "Upcoming").forEach { name -> assertTrue(onAllNodes(hasText(name) or hasContentDescription(name)).fetchSemanticsNodes().isNotEmpty(), name) }
                waitUntilAtLeastOneExists(hasTestTag(row("monthly", 20)))
            }
        }
    }

    @Test fun anEpisodeOutTodayIsUnderTodayWithItsNumber() = runComposeUiTest(411, 1600) {
        seeded { monthly(last = 0, type = ContentType.VIDEO, name = "Paper Moon") }
        open()
        waitUntilAtLeastOneExists(hasTestTag("upcoming-released-$UPCOMING_SOURCE/monthly4"))
        onNodeWithText("Episode 4", substring = true).assertExists()
    }
}
