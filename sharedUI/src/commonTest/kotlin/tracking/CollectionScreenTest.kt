package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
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
}
