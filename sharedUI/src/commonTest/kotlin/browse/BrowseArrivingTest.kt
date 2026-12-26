package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.view
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A search's results while sources are still out (#1968): what is on screen stays where it is as the others answer or fail. */
@OptIn(ExperimentalTestApi::class)
class BrowseArrivingTest : UiTest() {
    private val keys = listOf("one", "two", "three")
    private var state by mutableStateOf(SearchState())

    private fun items(source: String, type: ContentType, count: Int = 8, creator: Boolean = false) = List(count) { SourcedItem(source, Item("$source$it", type, "Title $source$it", "https://x/$source$it", creator = if (creator) CreatorRef("c$source", "Maker $source") else null)) }

    private fun ComposeUiTest.cards(title: String) = onAllNodes(hasContentDescription(title, substring = true))
    private fun ComposeUiTest.shown(title: String) = cards(title).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.top(title: String) = cards(title)[0].getBoundsInRoot().top

    private fun ComposeUiTest.show(keys: List<String> = this@BrowseArrivingTest.keys) {
        val graph = testGraph()
        val session = testBrowseViewModel(graph).field
        val filters = FacetFilters(SavedStateHandle())
        setContent {
            TestHost(graph) {
                Column {
                    SearchResults(session, state, state.view(false), keys, keys, "All sources", shelfEnv(1000.dp, prefs = graph.prefs), FeedDensity.AUTO, {}, false, {}, {}, prefs = graph.prefs, filters = filters) {}
                }
            }
        }
    }

    private fun arriving(vararg groups: List<SourcedItem>, failed: Map<String, String> = emptyMap(), more: Boolean = true): SearchState {
        val results = groups.flatMap { it }
        return SearchState("cats", results, failed = failed, loading = more, loaded = results.size, arriving = more, groups = groups.map { it.first().key })
    }

    private fun ComposeUiTest.awaitTag(tag: String) {
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
    }

    private fun ComposeUiTest.await(next: SearchState, title: String) {
        state = next
        waitUntil(timeoutMillis = 15_000) { shown(title) }
        waitForIdle()
    }

    @Test fun aLateSourceComesBelowWhatIsOnScreen() = runComposeUiTest(1000, 1600) {
        show()
        val two = items("two", ContentType.VIDEO)
        await(arriving(two), "Title two0")
        assertTrue(!shown("Title two3"), "three rows of a source while others are out")
        val before = top("Title two0")
        await(arriving(two, items("one", ContentType.COMIC, creator = true)), "Title one0")
        assertEquals(before, top("Title two0"))
        assertTrue(top("Title one0") > before)
    }

    @Test fun aLateFailureCoversTheTopInsteadOfPushingTheCardsDown() = runComposeUiTest(1000, 450) {
        show()
        val two = items("two", ContentType.VIDEO)
        val one = items("one", ContentType.VIDEO)
        await(arriving(two, one), "Title two0")
        val before = top("Title two0")
        state = arriving(two, one, failed = mapOf("three" to "timed out"), more = false)
        awaitTag("browse-error-card")
        assertEquals(before, top("Title two0"))
    }

    @Test fun aNoticeThatGoesLeavesTheCardsWhereTheyAre() = runComposeUiTest(1000, 450) {
        show()
        val two = items("two", ContentType.VIDEO)
        val one = items("one", ContentType.VIDEO)
        await(arriving(two, one), "Title two0")
        val before = top("Title two0")
        state = arriving(two, one, failed = mapOf("three" to "timed out"), more = false)
        awaitTag("browse-error-card")
        state = arriving(two, one, more = false)
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("browse-error-card").fetchSemanticsNodes().isEmpty() }
        waitForIdle()
        assertEquals(before, top("Title two0"))
    }

    @Test fun openingTheNoticesMovesTheRowsAndClosingThemBringsThemBack() = runComposeUiTest(1000, 450) {
        show()
        val one = items("one", ContentType.VIDEO)
        await(arriving(one, failed = mapOf("two" to "timed out", "three" to "timed out")), "Title one0")
        val before = top("Title one0")
        onNodeWithTag("browse-error-header").performClick()
        waitForIdle()
        assertTrue(!shown("Title one0") || top("Title one0") > before)
        onNodeWithTag("browse-error-header").performClick()
        waitForIdle()
        assertEquals(before, top("Title one0"))
    }

    @Test fun theOnlySourceAskedShowsAllItsRowsAtOnce() = runComposeUiTest(1000, 1600) {
        show(listOf("two"))
        await(arriving(items("two", ContentType.VIDEO)), "Title two7")
    }

    @Test fun theOnlySourceWithResultsShowsThemAllOnceTheOthersAnswered() = runComposeUiTest(1000, 1600) {
        show()
        val two = items("two", ContentType.VIDEO)
        await(arriving(two), "Title two0")
        await(arriving(two, more = false), "Title two7")
    }
}
