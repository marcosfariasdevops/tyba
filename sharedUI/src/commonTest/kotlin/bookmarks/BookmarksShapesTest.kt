package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

/** Bookmarks' loading grid keeps the playlist grid's column count (#1427). */
@OptIn(ExperimentalTestApi::class)
class BookmarksShapesTest : UiTest() {
    private class HangingBookmarks(private val base: BookmarkRepository) : BookmarkRepository by base {
        override fun all(): Flow<List<Bookmark>> = flow { awaitCancellation() }
    }

    private fun viewModel(graph: TestGraph, repo: BookmarkRepository = graph.bookmarkRepository) = BookmarksViewModel(
        repo,
        SavedStateHandle(),
        graph.prefs,
        sectionItemStatus(graph),
        sectionDensity(graph),
        sectionContentGate(graph),
        sectionItemActions(graph),
    )

    private fun ComposeUiTest.firstRowColumns(tag: String): Int {
        val matches = onAllNodesWithTag(tag, useUnmergedTree = true)
        val bounds = matches.fetchSemanticsNodes().indices.map { matches[it].getBoundsInRoot() }
        val top = bounds.minOf { it.top }
        return bounds.count { abs(it.top.value - top.value) < 0.5f }
    }

    @Test fun theLoadingGridHasTheSameColumnsAsTheContentGrid() = runComposeUiTest(1600, 1000) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(LayoutScreen.PLAYLISTS.pref, FeedDensity(columns = 3))
            repeat(6) { i ->
                val item = PlayItem("test", "id$i", ContentType.VIDEO, "Title $i", "https://x/$i", creatorId = "c$i", creatorName = "Chan $i", durationSeconds = 600)
                graph.bookmarkRepository.add(item, 1_000L)
            }
        }
        val loading = viewModel(graph, HangingBookmarks(graph.bookmarkRepository))
        val content = viewModel(graph)
        setContent {
            TestHost(graph, shell = testShell(large = true)) {
                Row(Modifier.fillMaxSize()) {
                    val width: Dp = 800.dp
                    Box(Modifier.weight(1f).fillMaxHeight()) { BookmarksScreen({}, { _, _ -> }, width, SectionBar("Bookmarks", null), viewModel = loading) }
                    Box(Modifier.weight(1f).fillMaxHeight()) { BookmarksScreen({}, { _, _ -> }, width, SectionBar("Bookmarks", null), viewModel = content) }
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("collection-card-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                onAllNodesWithTag("bookmark-channel-card", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        waitForIdle()
        assertEquals(3, firstRowColumns("bookmark-channel-card"))
        assertEquals(firstRowColumns("bookmark-channel-card"), firstRowColumns("collection-card-skeleton"))
    }
}
