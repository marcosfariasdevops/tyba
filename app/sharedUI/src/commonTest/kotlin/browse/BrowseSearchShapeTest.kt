package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A Browse search stores its first page's majority shape and the next loading reads it (#1426). */
@OptIn(ExperimentalTestApi::class)
class BrowseSearchShapeTest : UiTest() {
    private val filters = FacetFilters(SavedStateHandle())

    private fun item(id: String, type: ContentType) = SourcedItem("ext", Item(id, type, "Title $id", "https://x/$id"))

    @Test fun aSearchWritesTheFirstPagesMajorityShapeAndTheNextLoadingReadsIt() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val session = testBrowseViewModel(graph).field
        val env = shelfEnv(400.dp, prefs = graph.prefs)
        val pref = lastCardShapePref("search/ext")
        val results = listOf(item("c1", ContentType.COMIC), item("c2", ContentType.COMIC), item("v1", ContentType.VIDEO))
        var search by mutableStateOf(SearchState(searched = "cats", results = results, loaded = results.size))
        var view by mutableStateOf(BrowseView.RESULTS)
        setContent {
            TestHost(graph) {
                SearchResults(
                    session, search, view, listOf("ext"), listOf("ext"), "Ext", env, FeedDensity.AUTO, {}, false, {}, {},
                    prefs = graph.prefs, filters = filters,
                ) {}
            }
        }
        runBlocking { withTimeout(5_000) { graph.prefs.pref(pref).first { it == CardShape.PORTRAIT } } }
        waitForIdle()
        search = SearchState(searched = "dogs", loading = true)
        view = BrowseView.LOADING
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        val bounds = onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true)[0].getBoundsInRoot()
        val ratio = (bounds.bottom - bounds.top).value / (bounds.right - bounds.left).value
        assertEquals(1.5f, ratio, 0.01f)
        assertTrue(runBlocking { graph.prefs.prefValue(pref) } == CardShape.PORTRAIT)
        assertEquals("device.lastCardShape.search/ext", pref.key)
    }
}
