package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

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
        waitUntilAtLeastOneExists(card("Alpha"), 10_000)
    }

    /** The Library under [gate]; the work with id `a` counts as erotica once its entry in history says so. */
    private fun ComposeUiTest.openGated(gate: ContentGate, history: List<HistoryEntry> = listOf(opened("a", finished = false).copy(contentRating = ContentRating.EROTICA)), wide: Boolean = true) = setContent { TestHost(library(history), shell = testShell(rail = wide, large = wide)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } } }

    private fun podcast(at: Long = 9) = HistoryEntry("x", "talk", ContentType.PODCAST, "Pier talk", "https://x.test/talk", creatorName = "Dockside", positionMillis = 1_200_000, durationMillis = 3_600_000, lastWatchedAtMillis = at)

    private fun count(list: String, n: Int) = hasText(list) and hasText(n.toString())

    private fun card(title: String) = hasTestTag("tracked-card") and hasContentDescription(title)

    private fun ComposeUiTest.pick(menu: String, choice: String) {
        onNodeWithTag(menu).performScrollTo().performClick()
        onNodeWithTag("$menu-$choice").performClick()
        waitForIdle()
    }

    @Test fun libraryOpensOnEverySavedWork() = runComposeUiTest(1300, 900) {
        open(library())
        onNode(card("Beta")).assertExists()
        onNode(card("Gamma")).assertExists()
        onNodeWithTag("continue-row").assertDoesNotExist()
    }

    @Test fun mediaStatusAndTagNarrowTheWorksAndClearBringsThemBack() = runComposeUiTest(1300, 900) {
        open(library())
        onNodeWithTag("collection-media-SERIES").performScrollTo().performClick()
        waitUntilDoesNotExist(card("Gamma"), 10_000)
        onNode(card("Beta")).assertExists()
        pick("collection-status", "PLANNED")
        waitUntilDoesNotExist(card("Beta"), 10_000)
        onNode(hasText("Clear filters") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(card("Gamma"), 10_000)
        pick("collection-tag", "Cozy")
        waitUntilDoesNotExist(card("Beta"), 10_000)
        onNode(card("Alpha")).assertExists()
    }

    @Test fun theSearchFiltersTheWorksInPlace() = runComposeUiTest(1300, 900) {
        open(library())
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
        onNode(count("All works", 3)).assertExists()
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
        waitUntilAtLeastOneExists(count("All works", 2), 10_000)
        onNode(card("Beta")).assertExists()
        onNode(hasText("Alpha", substring = true)).assertDoesNotExist()
        onNodeWithTag("continue-row").assertDoesNotExist()
        // why: the tag is on the hidden work alone, so its name would tell of it
        onNode(hasText("Cozy")).assertDoesNotExist()
    }

    @Test fun worksAboveTheAgeLimitAreHiddenWithSfwModeOff() = runComposeUiTest(1300, 900) {
        openGated(ContentGate(max = ContentRating.SUGGESTIVE))
        waitUntilAtLeastOneExists(count("All works", 2), 10_000)
        onNode(card("Alpha")).assertDoesNotExist()
        onNodeWithTag("continue-row").assertDoesNotExist()
    }

    @Test fun blurredWorksAreCountedAndTheirNamesMasked() = runComposeUiTest(1300, 900) {
        openGated(ContentGate(sfwMode = true, style = SfwStyle.BLUR))
        waitUntilAtLeastOneExists(card(runBlocking { getString(CoreRes.string.sfw_blurred) }), 10_000)
        waitUntilAtLeastOneExists(hasTestTag("continue-card"), 10_000)
        onNode(count("All works", 3)).assertExists()
        onNode(hasText("Alpha", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("Alpha", substring = true)).assertDoesNotExist()
        onNode(card("Beta")).assertExists()
    }

    @Test fun aListTheGateEmptiesSaysWhatHidesIt() = runComposeUiTest(400, 900) {
        openGated(ContentGate(sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf("x")), history = emptyList(), wide = false)
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 10_000)
        onNodeWithTag("tracked-card").assertDoesNotExist()
    }

    @Test fun theCardWaitingForItsNextEntryShowsIt() = runComposeUiTest(400, 300) {
        val item = ContinueItem(opened("a", finished = true), work("a", "Alpha", TrackStatus.CURRENT))
        setContent { TestHost(testGraph()) { ContinueRow(listOf(item), Covers(emptyMap()), { false }, item.id, 0.dp) {} } }
        onNodeWithTag("continue-busy").assertExists()
    }
}
