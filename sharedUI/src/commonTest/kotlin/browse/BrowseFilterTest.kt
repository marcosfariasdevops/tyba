package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.pickFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WAIT = 15_000L

/** The filters of a search's results (docs/ui.md): they narrow what has loaded and say so. */
@OptIn(ExperimentalTestApi::class)
class BrowseFilterTest : UiTest() {
    private val graph: TestGraph = testGraph()
    private val filters = FacetFilters(SavedStateHandle())

    private fun item(source: String, id: String, type: ContentType, kind: ItemKind = ItemKind.MEDIA) = SourcedItem(source, Item(id, type, "Title $id", "https://x/$id", kind = kind))

    // why: a card draws its title without semantics and says it in its description
    private fun ComposeUiTest.cards(title: String) = onAllNodes(hasContentDescription(title, substring = true)).fetchSemanticsNodes().size
    private fun ComposeUiTest.count(text: String) = onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun ComposeUiTest.await(count: Int, tag: String) = waitUntil(timeoutMillis = WAIT) { onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size == count }

    private fun ComposeUiTest.show(results: List<SourcedItem>) {
        val session = testBrowseViewModel(graph).field
        setContent {
            TestHost(graph) {
                SearchResults(
                    session, SearchState(searched = "cats", results = results, loaded = results.size), BrowseView.RESULTS, listOf("one", "two"), listOf("one", "two"), "All sources",
                    shelfEnv(1000.dp, names = mapOf("one" to "First source", "two" to "Second source"), prefs = graph.prefs), FeedDensity.AUTO, {}, false, {}, {}, prefs = graph.prefs, filters = filters,
                ) {}
            }
        }
    }

    @Test fun aSourceFilterNarrowsTheLoadedResultsAndCountsOnlyThem() = runComposeUiTest(1000, 1600) {
        show(listOf(item("one", "c1", ContentType.COMIC), item("one", "c2", ContentType.COMIC), item("two", "v1", ContentType.VIDEO)))
        await(1, "results-filter-action")
        assertEquals(0, onAllNodesWithTag("results-loaded").fetchSemanticsNodes().size)
        onNodeWithTag("results-filter-action").performClick()
        await(1, "results-filter-source-one")
        pickFilter("results-filter-source-one")
        onNodeWithTag("results-filter-apply").performClick()
        await(1, "results-loaded")
        assertEquals(1, count("Showing 2 of 3 loaded results"))
        waitUntil(timeoutMillis = WAIT) { cards("Title v1") == 0 }
        onNodeWithTag("results-active-source-one").performClick()
        waitUntil(timeoutMillis = WAIT) { cards("Title v1") > 0 }
        assertEquals(FacetSelection(), filters.now.picks)
    }

    @Test fun filmsAreAMediaOfTheirOwnBesideTheVideos() = runComposeUiTest(1000, 1600) {
        show(listOf(item("one", "film", ContentType.VIDEO, ItemKind.WORK), item("one", "clip", ContentType.VIDEO)))
        // why: the row also composes each chip to measure it, without semantics, and only the merged tree leaves that one out
        waitUntil(timeoutMillis = WAIT) { onAllNodesWithTag("results-media-FILMS").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("results-media-FILMS").performClick()
        waitUntil(timeoutMillis = WAIT) { cards("Title clip") == 0 }
        assertEquals(1, cards("Title film"))
    }

    @Test fun loadMoreWaitsWhileAPageLoads() = runComposeUiTest(1000, 800) {
        var end by mutableStateOf(ListEnd.BUTTON)
        var asked = 0
        setContent { TestHost(graph) { LazyVerticalGrid(GridCells.Fixed(1)) { narrowedTail(end) { asked++ } } } }
        onNodeWithTag("results-load-more").assertIsEnabled().performClick()
        end = ListEnd.NONE
        waitForIdle()
        onNodeWithTag("results-load-more").assertIsNotEnabled()
        assertEquals(1, count("Loading"))
        assertEquals(1, asked)
    }

    @Test fun resultsOfOneSourceAndKindOfferNoFilter() = runComposeUiTest(1000, 1600) {
        show(listOf(item("one", "c1", ContentType.COMIC), item("one", "c2", ContentType.COMIC)))
        waitUntil(timeoutMillis = WAIT) { cards("Title c1") > 0 }
        assertEquals(0, onAllNodesWithTag("results-filter-action").fetchSemanticsNodes().size)
    }
}
