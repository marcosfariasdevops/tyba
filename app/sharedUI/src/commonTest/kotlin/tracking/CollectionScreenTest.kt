package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.shortMonthName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.pickFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Month
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/library.md: Library opens on every saved work, which its filters, its search and its Continue row work on. */
@OptIn(ExperimentalTestApi::class)
class CollectionScreenTest : UiTest() {
    private fun work(id: String, title: String, status: TrackStatus, type: ContentType = ContentType.VIDEO, vararg tags: String) = TrackedWork("x", id, type, title, status = status, addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList())

    private fun opened(id: String, finished: Boolean) = HistoryEntry("x", "$id-2", ContentType.VIDEO, "Second", "https://x.test/$id/2", lastWatchedAtMillis = 5, finished = finished, entry = EntryRef(id, id, null, null, 2.0))

    private fun library(history: List<HistoryEntry> = emptyList()): TestGraph = testGraph().also { graph ->
        runBlocking {
            graph.db.history().insertAll(history)
            listOf(
                work("a", "Alpha", TrackStatus.CURRENT, tags = arrayOf("Cozy")),
                work("b", "Beta", TrackStatus.COMPLETED),
                work("c", "Gamma", TrackStatus.PLANNED, ContentType.COMIC),
            ).forEach { graph.tracking.save(it) }
        }
    }

    private fun ComposeUiTest.open(graph: TestGraph, stack: NavState = NavState(), wide: Boolean = true, onPlay: (PlayItem) -> Unit = {}) {
        setContent { TestHost(graph, shell = testShell(rail = wide, large = wide, stack = stack)) { LibraryScreen(onPlay = onPlay, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        if (!wide) openAll()
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
    }

    /** From the tiles a phone opens on to every saved work. */
    private fun ComposeUiTest.openAll() = onNodeWithTag("library-tile-WORKS").performClick()

    /** The Library under [gate]; the work with id `a` counts as erotica once its entry in history says so. */
    private fun ComposeUiTest.openGated(gate: ContentGate, history: List<HistoryEntry> = listOf(opened("a", finished = false).copy(contentRating = ContentRating.EROTICA)), wide: Boolean = true) = setContent { TestHost(library(history), shell = testShell(rail = wide, large = wide)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } } }

    private fun podcast(at: Long = 9) = HistoryEntry("x", "talk", ContentType.PODCAST, "Pier talk", "https://x.test/talk", creatorName = "Dockside", positionMillis = 1_200_000, durationMillis = 3_600_000, lastWatchedAtMillis = at)

    // why: the section of the side list, not the status chip that counts the same works
    private fun count(n: Int) = hasText("All") and hasText(n.toString()) and hasTestTag("collection-status-all").not()

    private fun card(title: String) = hasTestTag("tracked-card") and hasContentDescription(title)

    /** Taps [choices] ("status-PLANNED") in the filter editor with its switch on [to] and applies them. */
    private fun ComposeUiTest.filterBy(vararg choices: String, to: Polarity = Polarity.INCLUDE) {
        onNodeWithTag("collection-filter-action").performClick()
        choices.forEach { pickFilter("collection-filter-$it", to) }
        onNodeWithTag("collection-filter-apply").performClick()
        waitUntilDoesNotExist(hasTestTag("collection-filter-apply"), 10_000)
    }

    @Test fun libraryOpensOnEverySavedWork() = runComposeUiTest(1300, 900) {
        open(library())
        onNode(card("Beta")).assertExists()
        onNode(card("Gamma")).assertExists()
        onNodeWithTag("continue-row").assertDoesNotExist()
    }

    @Test fun aWorkOfSeveralSourcesIsOneCardThatSaysHowMany() = runComposeUiTest(1300, 900) {
        val graph = library()
        fun info(id: String, name: String) = WorkSourceInfo(WorkKey("x", id), name, "https://x.test/$id", null, ContentType.VIDEO)
        runBlocking { graph.get<WorkSourceRepository>().join(info("a", "Alpha"), info("b", "Beta")) }
        open(graph)
        onNode(card("Alpha") and hasStateDescription("In progress, Not started, 2 sources")).assertExists()
        onNode(card("Beta")).assertDoesNotExist()
        onNode(card("Gamma") and hasStateDescription("Planned")).assertExists()
    }

    @Test fun everyCardSaysWhetherItsWorkIsBeingSeenOrFinished() = runComposeUiTest(1300, 900) {
        open(library())
        onNode(hasTestTag("cover-status") and hasContentDescription("In progress"), useUnmergedTree = true).assertExists()
        onNode(hasTestTag("cover-status") and hasContentDescription("Completed"), useUnmergedTree = true).assertExists()
        onNode(hasTestTag("cover-status") and hasContentDescription("Planned"), useUnmergedTree = true).assertExists()
    }

    @Test fun aCardsLineSaysWhatItsCoverDoesNot() = runComposeUiTest(1300, 900) {
        val graph = library()
        runBlocking {
            graph.db.tracked().upsert(work("d", "Delta", TrackStatus.COMPLETED).copy(progress = 24, total = 24, finishedOn = "2026-03-14"))
            graph.db.tracked().upsert(work("e", "Epsilon", TrackStatus.PAUSED).copy(progress = 2, total = 9))
        }
        open(graph)
        onNode(card("Delta") and hasStateDescription("Completed, 24 episodes · ${shortMonthName(Month.MARCH)} 2026")).assertExists()
        onNode(card("Epsilon") and hasStateDescription("On hold · 2 of 9")).assertExists()
    }

    @Test fun eachStatusChipCountsItsWorks() = runComposeUiTest(1300, 900) {
        open(library())
        onNode(hasTestTag("collection-status-all") and hasText("3")).assertExists()
        onNode(hasTestTag("collection-status-COMPLETED") and hasText("1")).assertExists()
    }

    @Test fun mediaStatusAndTagNarrowTheWorksAndClearBringsThemBack() = runComposeUiTest(1300, 900) {
        open(library())
        filterBy("media-SERIES")
        waitUntilDoesNotExist(card("Gamma"), 10_000)
        onNode(card("Beta")).assertExists()
        onNodeWithTag("collection-active-media-SERIES").assertExists()
        filterBy("status-PLANNED")
        waitUntilDoesNotExist(card("Beta"), 10_000)
        onNode(hasText("No works match")).assertExists()
        onAllNodes(hasText("Clear filters") and hasClickAction()).onLast().performClick()
        waitUntilAtLeastOneExists(card("Gamma"), 10_000)
        filterBy("tag-Cozy")
        waitUntilDoesNotExist(card("Beta"), 10_000)
        onNode(card("Alpha")).assertExists()
    }

    @Test fun whatNarrowsTheWorksIsAChipThatLiftsIt() = runComposeUiTest(400, 900) {
        open(library(), wide = false)
        filterBy("status-COMPLETED", "tag-Cozy", to = Polarity.EXCLUDE)
        waitUntilDoesNotExist(card("Alpha"), 10_000)
        onNode(card("Beta")).assertDoesNotExist()
        onNode(card("Gamma")).assertExists()
        onNode(hasTestTag("collection-filter-action") and hasContentDescription("Filters, 2 applied")).assertExists()
        onNodeWithTag("collection-active-tag-Cozy").performClick()
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
        onNode(card("Beta")).assertDoesNotExist()
        onNodeWithTag("collection-active-clear").performClick()
        waitUntilAtLeastOneExists(card("Beta"), 10_000)
        onNodeWithTag("collection-active-filters").assertDoesNotExist()
    }

    @Test fun aStatusChipShowsItsWorksAloneAndAllBringsTheRestBack() = runComposeUiTest(1300, 900) {
        open(library())
        onNodeWithTag("collection-status-all").assertIsSelected()
        onNodeWithTag("collection-status-COMPLETED").performClick()
        waitUntilDoesNotExist(card("Alpha"), 10_000)
        onNode(card("Beta")).assertExists()
        onNodeWithTag("collection-status-COMPLETED").assertIsSelected()
        // why: the quick chip says it already, so no removable chip repeats it
        onNodeWithTag("collection-active-filters").assertDoesNotExist()
        onNodeWithTag("collection-status-all").performClick()
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
        filterBy("status-COMPLETED", "status-PLANNED")
        waitUntilDoesNotExist(card("Alpha"), 10_000)
        // why: two statuses are no single choice, and All would read as every one of them
        onNodeWithTag("collection-status-all").assertIsNotSelected()
        onNodeWithTag("collection-active-status-PLANNED").assertExists()
    }

    @Test fun aTypeOfMediaHasItsOwnPageWithItsWordsAndItsWorks() = runComposeUiTest(1300, 900) {
        open(library(listOf(opened("c", finished = false).copy(type = ContentType.COMIC))))
        onNode(hasText("Comics") and hasText("1")).performClick()
        waitUntilDoesNotExist(card("Alpha"), 10_000)
        onNode(card("Gamma")).assertExists()
        // why: one status leaves nothing to choose between
        onNodeWithTag("collection-status-all").assertDoesNotExist()
        onNode(hasText("Series") and hasText("2")).performClick()
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
        onNode(hasTestTag("collection-status-CURRENT") and hasText("Watching")).assertExists()
        onNodeWithTag("collection-views-action").assertDoesNotExist()
        onNode(hasText("Books") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(hasText("Nothing here yet", substring = true), 10_000)
    }

    @Test fun cancelLeavesTheWorksAsTheyWere() = runComposeUiTest(400, 900) {
        open(library(), wide = false)
        onNodeWithTag("collection-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("collection-filter-status-PLANNED"), 10_000)
        pickFilter("collection-filter-status-PLANNED")
        onNodeWithTag("collection-filter-cancel").performClick()
        waitUntilDoesNotExist(hasTestTag("collection-filter-sheet"), 10_000)
        onNode(card("Alpha")).assertExists()
        onNodeWithTag("collection-active-filters").assertDoesNotExist()
    }

    @Test fun aSavedViewNarrowsTheWorksAndOneThatLostItsTagShowsNone() = runComposeUiTest(400, 900) {
        val graph = library()
        val views = graph.get<SavedViewRepository>()
        fun saved(name: String, tag: String) = runBlocking { views.create(ViewSurface.COLLECTION, name, ViewQuery(listOf(ViewFacet(FacetKind.WORK_TAG.name, tag)))) }
        val cozy = saved("Calm nights", "Cozy")
        val gone = saved("Old list", "Gone")
        open(graph, wide = false)
        fun pick(id: String) {
            onNodeWithTag("collection-filter-action").performClick()
            waitUntilAtLeastOneExists(hasTestTag("collection-views-action"), 10_000)
            onNodeWithTag("collection-views-action").performClick()
            waitUntilAtLeastOneExists(hasTestTag("collection-view-$id"), 10_000)
            onNodeWithTag("collection-view-$id").performClick()
        }
        pick(cozy)
        waitUntilDoesNotExist(card("Beta"), 10_000)
        onNode(card("Alpha")).assertExists()
        onNode(hasTestTag("collection-active-view") and hasText("Calm nights")).assertExists()

        pick(gone)
        waitUntilAtLeastOneExists(hasTestTag("collection-views-blocked"), 10_000)
        onNode(card("Alpha")).assertDoesNotExist()
        onNodeWithTag("collection-more").performClick()
        onNode(hasText("Statistics") and hasClickAction()).assertIsNotEnabled()
        // why: a tap outside the menu closes it
        onNodeWithTag("collection-more").performClick()
        waitForIdle()
        onNode(hasText("Open the default") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(card("Beta"), 10_000)
        onNodeWithTag("collection-active-view").assertDoesNotExist()
    }

    @Test fun theSavedViewsAreInThePanelAndNotInTheOverflow() = runComposeUiTest(1300, 900) {
        open(library())
        onNodeWithTag("collection-views-action").assertDoesNotExist()
        onNode(hasTestTag("collection-filter-action") and hasContentDescription("View and filters")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("collection-views-action"), 10_000)
        onNodeWithTag("collection-more").performClick()
        onNode(hasText("Statistics") and hasClickAction()).assertExists()
        onNode(hasText("Saved views") and hasClickAction()).assertDoesNotExist()
    }

    @Test fun thePhonesChipsShareTheirLineWithTheFilters() = runComposeUiTest(390, 844) {
        open(library(), wide = false)
        val filters = onNodeWithTag("collection-filter-action").getUnclippedBoundsInRoot()
        val chip = onNodeWithTag("collection-status-all").getUnclippedBoundsInRoot()
        assertTrue(filters.top < chip.bottom && chip.top < filters.bottom, "$filters is beside $chip")
        assertTrue(filters.top >= onNodeWithTag("collection-more").getUnclippedBoundsInRoot().bottom, "$filters is under the bar")
    }

    @Test fun aNarrowPaneBesideTheRailHasTheChipsUnderItsBar() = runComposeUiTest(590, 1000) {
        setContent { TestHost(library(), shell = testShell(rail = true)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        openAll()
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
        val chip = onNodeWithTag("collection-status-all").getUnclippedBoundsInRoot()
        assertTrue(chip.top >= onNodeWithTag("collection-more").getUnclippedBoundsInRoot().bottom, "$chip is under the bar")
    }

    @Test fun whatNarrowsTheWorksIsUnderTheWholeBarOfAWidePane() = runComposeUiTest(1300, 900) {
        open(library())
        val before = onNodeWithTag("collection-status-all").getUnclippedBoundsInRoot()
        filterBy("tag-Cozy")
        waitUntilAtLeastOneExists(hasTestTag("collection-active-tag-Cozy"), 10_000)
        assertEquals(before.top, onNodeWithTag("collection-status-all").getUnclippedBoundsInRoot().top, "the bar's own line stays")
        val applied = onNodeWithTag("collection-active-tag-Cozy").getUnclippedBoundsInRoot()
        assertTrue(applied.top >= onNodeWithTag("collection-more").getUnclippedBoundsInRoot().bottom, "$applied is under the bar")
    }

    @Test fun onlyAllWorksHasSavedViews() = runComposeUiTest(400, 900) {
        val bar = SectionBar("In progress", null)
        setContent { TestHost(library(), shell = testShell()) { TrackingScreen(CollectionList(TrackStatus.CURRENT), 400.dp, bar, {}, {}) } }
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
        onNodeWithTag("collection-filter-action").assertExists()
        onNodeWithTag("collection-views-action").assertDoesNotExist()
    }

    @Test fun theSearchFiltersTheWorksInPlace() = runComposeUiTest(1300, 900) {
        open(library())
        onNode(hasSetTextAction()).assertDoesNotExist()
        onNodeWithTag("bar-search").performClick()
        onAllNodes(hasSetTextAction()).onLast().performTextInput("gam")
        waitUntilDoesNotExist(card("Alpha"), 10_000)
        onNode(card("Gamma")).assertExists()
    }

    @Test fun continueResumesTheEntryLeftOpenWithoutLeavingTheLibrary() = runComposeUiTest(400, 900) {
        var played: PlayItem? = null
        open(library(listOf(opened("a", finished = false))), wide = false) { played = it }
        waitUntilAtLeastOneExists(hasTestTag("continue-card"), 10_000)
        onNodeWithTag("continue-card").performClick()
        waitUntil(timeoutMillis = 10_000) { played != null }
        assertEquals("a-2", played?.itemId)
    }

    @Test fun theButtonOfAContinueCardGoesOnToo() = runComposeUiTest(400, 900) {
        var played: PlayItem? = null
        open(library(listOf(opened("a", finished = false))), wide = false) { played = it }
        waitUntilAtLeastOneExists(hasTestTag("continue-card"), 10_000)
        onNodeWithTag("continue-action", useUnmergedTree = true).performClick()
        waitUntil(timeoutMillis = 10_000) { played != null }
        assertEquals("a-2", played?.itemId)
    }

    @Test fun aLargeFontKeepsTheButtonOfAContinueCardInAPhonesWindow() = runComposeUiTest(390, 844) {
        val graph = library(listOf(opened("a", finished = false)))
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) { TestHost(graph, shell = testShell()) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } } }
        openAll()
        waitUntilAtLeastOneExists(hasTestTag("continue-card"), 10_000)
        val button = onNodeWithTag("continue-action", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(button.right <= 390.dp, "$button")
    }

    @Test fun aBookLeftOpenSaysThePercentAndNoTime() = runComposeUiTest(400, 400) {
        val last = HistoryEntry("x", "a-3", ContentType.BOOK, "Third", "https://x.test/a/3", lastWatchedAtMillis = 5, positionMillis = 100_000, durationMillis = 500_000, entry = EntryRef("a", "a", null, null, 3.0))
        val item = ContinueItem(last, work("a", "Alpha", TrackStatus.CURRENT, ContentType.BOOK))
        setContent {
            TestHost(testGraph(), shell = testShell()) {
                WorkGrid(FeedDensity.AUTO, rememberLazyGridState()) { item { ContinueRow(listOf(item), emptyMap(), { false }, { WorkInfo(null) }, null, 16.dp) {} } }
            }
        }
        waitUntilAtLeastOneExists(hasText("20%", substring = true), 10_000)
        onNode(hasText("left", substring = true)).assertDoesNotExist()
    }

    @Test fun aPaneWithNoWidthLeftStillDraws() = runComposeUiTest(390, 844) {
        val item = ContinueItem(opened("a", finished = false), work("a", "Alpha", TrackStatus.CURRENT))
        setContent {
            TestHost(testGraph(), shell = testShell()) {
                Box(Modifier.width(0.dp).height(400.dp)) {
                    WorkGrid(FeedDensity.AUTO, rememberLazyGridState()) {
                        item { ContinueRow(listOf(item), emptyMap(), { false }, { WorkInfo(null) }, null, 16.dp) {} }
                        item { TrackedCard(checkNotNull(item.work), null, null, ScoreScale.STARS_5, null, blurred = false, onLists = {}) {} }
                    }
                }
            }
        }
        waitForIdle()
    }

    @Test fun aScreenReaderFindsOneControlOnAContinueCard() = runComposeUiTest(400, 900) {
        open(library(listOf(opened("a", finished = false))), wide = false)
        waitUntilAtLeastOneExists(hasTestTag("continue-card"), 10_000)
        onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag("continue-row"))).assertCountEquals(1)
    }

    /** The grid's first line of [n] works, by where their cards are, with the menu button of each. */
    private fun ComposeUiTest.firstLine(n: Int): List<Pair<DpRect, DpRect>> {
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("tracked-card").fetchSemanticsNodes().size >= n }
        val cards = (0 until n).map { onAllNodesWithTag("tracked-card")[it].getUnclippedBoundsInRoot() }
        val line = cards.filter { it.top == cards.first().top }
        val menus = onAllNodes(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("tracked-card")))
        return line.mapIndexed { i, card -> card to menus[i].getUnclippedBoundsInRoot() }
    }

    /** Nine works, Alpha the first of them. */
    // why: the last updated comes first, and rows written in one millisecond tie, so each has a time of its own and not the clock's
    private fun manyWorks(): TestGraph = testGraph().also { graph -> runBlocking { (1..9).forEach { graph.db.tracked().upsert(work("w$it", if (it == 1) "Alpha" else "Work $it", TrackStatus.CURRENT).copy(updatedAtMillis = 10L - it)) } } }

    private fun assertNoMenuCoversTheNextCard(line: List<Pair<DpRect, DpRect>>) {
        val _ = line.zipWithNext { (_, menu), (next, _) -> assertTrue(menu.right <= next.left, "$menu covers $next") }
        line.forEach { (_, menu) -> assertTrue(menu.right - menu.left >= 48.dp && menu.bottom - menu.top >= 48.dp, "$menu is under 48dp") }
    }

    @Test fun aPhoneShowsTwoCoversAcrossWithRoomForEachMenu() = runComposeUiTest(390, 844) {
        open(manyWorks(), wide = false)
        val line = firstLine(3)
        assertEquals(2, line.size)
        assertNoMenuCoversTheNextCard(line)
    }

    @Test fun anExpandedWindowShowsFourCoversBesideTheSections() = runComposeUiTest(1176, 784) {
        open(manyWorks())
        val line = firstLine(5)
        assertEquals(4, line.size)
        assertNoMenuCoversTheNextCard(line)
    }

    @Test fun aCardSaysHowFarItsWorkIs() = runComposeUiTest(390, 844) {
        open(library(), wide = false)
        onNode(card("Gamma") and hasStateDescription("Planned")).assertExists()
        onNode(card("Beta") and hasStateDescription("Completed")).assertExists()
    }

    @Test fun aWorkOfOneEntrySetAsideStillSaysHowFarItIs() = runComposeUiTest(390, 844) {
        val graph = library(listOf("held", "left").map { opened(it, finished = false).copy(positionMillis = 2_520_000, durationMillis = 6_000_000) })
        runBlocking {
            graph.tracking.save(work("held", "Held", TrackStatus.PAUSED).copy(total = 1))
            graph.tracking.save(work("left", "Left", TrackStatus.DROPPED).copy(total = 1))
        }
        open(graph, wide = false)
        waitUntilAtLeastOneExists(card("Held") and hasStateDescription("On hold · 42%"), 10_000)
        waitUntilAtLeastOneExists(card("Left") and hasStateDescription("Dropped · 42%"), 10_000)
        // why: how far it is does not make it something to continue
        onNodeWithTag("continue-row").assertDoesNotExist()
    }

    @Test fun aSeenWorkOfOneEntrySetAsideNamesItsListAlone() = runComposeUiTest(1300, 900) {
        val graph = library()
        runBlocking { graph.db.tracked().upsert(work("seen", "Seen", TrackStatus.PLANNED).copy(progress = 1, total = 1)) }
        open(graph)
        onNode(card("Seen") and hasStateDescription("Planned")).assertExists()
    }

    @Test fun aPhoneSortsFromItsBar() = runComposeUiTest(390, 844) {
        open(library(), wide = false)
        onNode(hasContentDescription("Sort")).performClick()
        onNode(hasText("Title") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("tracked-card").fetchSemanticsNodes().map { it.config[SemanticsProperties.ContentDescription].first() } == listOf("Alpha", "Beta", "Gamma") }
    }

    @Test fun continueOpensTheWorkWhenItsSourceNamesNoNextEntry() = runComposeUiTest(400, 900) {
        val stack = NavState()
        open(library(listOf(opened("a", finished = true))), stack, wide = false)
        waitUntilAtLeastOneExists(hasTestTag("continue-card"), 10_000)
        onNodeWithTag("continue-card").performClick()
        waitUntil(timeoutMillis = 10_000) { stack.shown.any { it is SeriesRoute } }
        assertEquals("a", stack.shown.filterIsInstance<SeriesRoute>().single().seriesId)
    }

    @Test fun aPodcastOfNoSavedWorkContinuesBesideTheWorksAndIsNotCounted() = runComposeUiTest(1300, 900) {
        var played: PlayItem? = null
        open(library(listOf(opened("a", finished = false), podcast()))) { played = it }
        waitUntilAtLeastOneExists(hasTestTag("continue-card") and hasText("Pier talk"), 10_000)
        onAllNodesWithTag("continue-card").assertCountEquals(2)
        onNode(count(3)).assertExists()
        onNode(card("Pier talk")).assertDoesNotExist()
        onNode(hasTestTag("continue-card") and hasText("Pier talk")).performClick()
        waitUntil(timeoutMillis = 10_000) { played != null }
        assertEquals("talk", played?.itemId)
    }

    @Test fun listeningContinuesInALibraryWithNothingSaved() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking { graph.db.history().upsert(podcast()) }
        setContent { TestHost(graph, shell = testShell()) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("continue-card") and hasText("Pier talk"), 10_000)
    }

    @Test fun hiddenWorksAreNeitherDrawnNorCounted() = runComposeUiTest(1300, 900) {
        openGated(ContentGate(sfwMode = true, style = SfwStyle.HIDE))
        waitUntilAtLeastOneExists(count(2), 10_000)
        onNode(card("Beta")).assertExists()
        onNode(hasText("Alpha", substring = true)).assertDoesNotExist()
        onNodeWithTag("continue-row").assertDoesNotExist()
        // why: the tag is on the hidden work alone, so its name would tell of it
        onNode(hasText("Cozy")).assertDoesNotExist()
    }

    @Test fun worksAboveTheAgeLimitAreHiddenWithSfwModeOff() = runComposeUiTest(1300, 900) {
        openGated(ContentGate(max = ContentRating.SUGGESTIVE))
        waitUntilAtLeastOneExists(count(2), 10_000)
        onNode(card("Alpha")).assertDoesNotExist()
        onNodeWithTag("continue-row").assertDoesNotExist()
    }

    @Test fun blurredWorksAreCountedAndTheirNamesMasked() = runComposeUiTest(1300, 900) {
        openGated(ContentGate(sfwMode = true, style = SfwStyle.BLUR))
        waitUntilAtLeastOneExists(card(runBlocking { getString(CoreRes.string.sfw_blurred) }), 10_000)
        waitUntilAtLeastOneExists(hasTestTag("continue-card"), 10_000)
        onNode(count(3)).assertExists()
        onNode(hasText("Alpha", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("Alpha", substring = true)).assertDoesNotExist()
        onNode(card("Beta")).assertExists()
    }

    // why: a podcast of no saved work has a rating of its own alone, from its row in history
    @Test fun aListenedItemOfNoSavedWorkIsGatedByItsOwnRating() = runComposeUiTest(1300, 900) {
        val adult = podcast().copy(contentRating = ContentRating.EROTICA)
        var gate by mutableStateOf(ContentGate(max = ContentRating.PORNOGRAPHIC))
        setContent { TestHost(library(listOf(adult)), shell = testShell(rail = true, large = true)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("continue-card") and hasText("Pier talk"), 10_000)
        gate = gate.copy(sfwMode = true, style = SfwStyle.BLUR)
        waitUntilDoesNotExist(hasText("Pier talk", substring = true), 10_000)
        onNodeWithTag("continue-card").assertExists()
        gate = gate.copy(style = SfwStyle.HIDE)
        waitUntilDoesNotExist(hasTestTag("continue-row"), 10_000)
        onNode(card("Alpha")).assertExists()
    }

    @Test fun deletingAListCountsItsWorksOnlyWhenNoneIsHidden() = runComposeUiTest(400, 900) {
        val tagged = library(listOf(opened("a", finished = false).copy(contentRating = ContentRating.EROTICA)))
        runBlocking { tagged.tracking.save(work("d", "Delta", TrackStatus.CURRENT, tags = arrayOf("Cozy"))) }
        var gate by mutableStateOf(ContentGate(max = ContentRating.PORNOGRAPHIC))
        setContent {
            TestHost(tagged) {
                CompositionLocalProvider(LocalContentGate provides gate) { TrackingScreen(CollectionList(tag = "Cozy"), 400.dp, SectionBar("Cozy", null), {}, {}) }
            }
        }
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
        onNodeWithTag("collection-more").performClick()
        onNode(hasText("Delete list")).performClick()
        waitUntilAtLeastOneExists(hasText("2 works", substring = true), 10_000)
        gate = ContentGate(max = ContentRating.SUGGESTIVE)
        waitUntilAtLeastOneExists(hasText("Every work leaves it", substring = true), 10_000)
        onNode(hasText("1 work", substring = true)).assertDoesNotExist()
    }

    @Test fun aListTheGateEmptiesSaysWhatHidesIt() = runComposeUiTest(400, 900) {
        openGated(ContentGate(sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf("x")), history = emptyList(), wide = false)
        onNodeWithTag("library-tile-WORKS").performClick()
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 10_000)
        onNodeWithTag("tracked-card").assertDoesNotExist()
    }

    @Test fun theCardWaitingForItsNextEntryShowsIt() = runComposeUiTest(400, 300) {
        val item = ContinueItem(opened("a", finished = true), work("a", "Alpha", TrackStatus.CURRENT))
        setContent { TestHost(testGraph()) { ContinueRow(listOf(item), emptyMap(), { false }, { WorkInfo(null) }, item.id, 0.dp) {} } }
        onNodeWithTag("continue-busy", useUnmergedTree = true).assertExists()
    }
}
