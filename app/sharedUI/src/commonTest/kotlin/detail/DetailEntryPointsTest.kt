package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.testRemotePlaylistViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/**
 * The detail pages the app opens from a card or a link: a series, a channel and a source's playlist put their header in a supporting pane from
 * an expanded page and in the grid's first row below it, and a playlist states a count only when it knows one.
 */
@OptIn(ExperimentalTestApi::class)
class DetailEntryPointsTest : UiTest() {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val code = """
globalThis.extension = {
  async series(id) { return { id, title: "Lantern Street", url: "https://t.test/s", type: "comic", sections: [ { id: "v1", title: "", number: 1, entryCount: 1 } ] }; },
  async section() { return { items: [{ id: "c1", type: "comic", title: "Chapter one", url: "https://t.test/c1", entry: { seriesId: "s", seriesTitle: "Lantern Street", sectionId: "v1", section: 1, number: 1 } }] }; },
  async playlist(id, cursor) { const n = Number(cursor || 0); return { items: [{ id: "p" + n, type: "video", title: "Part " + n, url: "https://t.test/p" + n }], nextCursor: String(n + 1) }; } };"""

    private fun seededGraph(): TestGraph {
        val graph = testGraph()
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        return graph
    }

    private fun ComposeUiTest.open(graph: TestGraph, wide: Boolean, screen: @Composable () -> Unit) {
        setContent { TestHost(graph, shell = if (wide) testShell(rail = true, large = true) else testShell()) { screen() } }
    }

    private fun ComposeUiTest.assertHeaderBeside(tag: String, beside: Boolean) {
        if (beside) onNodeWithTag("$tag-header-pane").assertExists() else onNodeWithTag("$tag-header-pane").assertDoesNotExist()
    }

    private fun ComposeUiTest.series(wide: Boolean) {
        val graph = seededGraph()
        val route = SeriesRoute("t.ext", "s", "Lantern Street")
        open(graph, wide) { SeriesScreen(route, {}, onBack = {}, viewModel = remember { testSeriesViewModel(graph, route) }) }
        waitUntilAtLeastOneExists(hasText("Lantern Street"), 5_000)
        assertHeaderBeside("series", wide)
    }

    @Test fun aSeriesHeaderIsASupportingPaneFromExpanded() = runComposeUiTest(1300, 900) { series(wide = true) }

    @Test fun aSeriesHeaderIsInTheColumnOnCompact() = runComposeUiTest(420, 900) { series(wide = false) }

    private fun ComposeUiTest.channel(wide: Boolean) {
        val graph = testGraph()
        runBlocking { graph.db.subscriptions().upsert(Subscription("rss", "https://h/a", "Alpha")) }
        val route = ChannelRoute("rss", "https://h/a", "Alpha")
        open(graph, wide) { ChannelScreen(route, {}, onView = {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { testChannelViewModel(graph, route) }) }
        waitUntilAtLeastOneExists(hasText("Alpha"), 5_000)
        assertHeaderBeside("channel", wide)
    }

    @Test fun aChannelHeaderIsASupportingPaneFromExpanded() = runComposeUiTest(1300, 900) { channel(wide = true) }

    @Test fun aChannelHeaderIsInTheColumnOnCompact() = runComposeUiTest(420, 900) { channel(wide = false) }

    private fun ComposeUiTest.playlist(wide: Boolean, count: Long) {
        val graph = seededGraph()
        val route = RemotePlaylistRoute("t.ext", "pl", "A playlist", itemCount = count)
        open(graph, wide) { RemotePlaylistScreen(route, {}, onBack = {}, viewModel = remember { testRemotePlaylistViewModel(graph, route) }) }
        waitUntilAtLeastOneExists(hasText("Play all") and hasClickAction(), 5_000)
        assertHeaderBeside("playlist", wide)
    }

    @Test fun aPlaylistHeaderIsASupportingPaneFromExpanded() = runComposeUiTest(1300, 900) { playlist(wide = true, count = 7) }

    @Test fun aPlaylistStatesTheCountItsSourceGave() = runComposeUiTest(420, 900) {
        playlist(wide = false, count = 7)
        onNodeWithText("7 videos", substring = true).assertExists()
    }

    @Test fun aPlaylistWithMorePagesAndNoCountStatesNone() = runComposeUiTest(420, 900) {
        playlist(wide = false, count = -1)
        onNodeWithText(" videos", substring = true).assertDoesNotExist()
    }
}
