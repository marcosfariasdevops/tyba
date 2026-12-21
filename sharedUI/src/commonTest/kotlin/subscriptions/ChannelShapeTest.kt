package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** A channel tab loads in the shape remembered from its first page, per source and tab, else in its declared type's shape (#1427, #1437). */
@OptIn(ExperimentalTestApi::class)
class ChannelShapeTest : UiTest() {
    @Composable
    private fun ChannelBodyUnderTest(graph: TestGraph, holder: ChannelTabs, info: ChannelInfo) {
        val links = remember(graph) { testLinkEvents(graph) }
        val items = remember(links) {
            ChannelItemsUi(ItemStatuses.EMPTY, NoMenu, links, null, {}, PlaylistArt({ _, _ -> null }, { _, _ -> emptyList() }), {})
        }
        val body = rememberChannelBody(holder, null, info.source, info.creatorId, info.name, info.avatar, info, graph.prefs)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth
            val layout = gridLayout(FeedDensity.AUTO, width)
            MediaGrid(layout) { channelBody(body, layout, width, items, {}, {}) }
        }
    }

    private fun ComposeUiTest.videosTabSkeletonAspect(stored: CardShape?): Float {
        val graph = testGraph()
        if (stored != null) runBlocking { graph.prefs.set(lastCardShapePref("channel/t.ext/videos"), stored) }
        val gate = CompletableDeferred<TabPage>()
        val info = ChannelInfo("t.ext", "c", "Channel", hasUploads = true, tabs = listOf(CreatorTab.VIDEOS))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val holder = ChannelTabs(scope, { _ -> null }, { _, _ -> gate.await() })
        setContent { TestHost(graph) { ChannelBodyUnderTest(graph, holder, info) } }
        waitUntil(timeoutMillis = 5_000) { holder.selected.value == CreatorTab.VIDEOS }
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        val b = onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true)[0].getBoundsInRoot()
        gate.complete(TabPage())
        scope.cancel()
        return (b.right - b.left).value / (b.bottom - b.top).value
    }

    @Test fun aDeclaredTabLoadsWithItsDeclaredShapeOnTheFirstVisit() = runComposeUiTest(420, 900) {
        assertEquals(CardShape.LANDSCAPE.aspect, videosTabSkeletonAspect(stored = null), 0.01f)
    }

    @Test fun aRememberedShapeWinsOverTheDeclaredTabType() = runComposeUiTest(420, 900) {
        assertEquals(CardShape.PORTRAIT.aspect, videosTabSkeletonAspect(stored = CardShape.PORTRAIT), 0.01f)
    }

    @Test fun anUntypedTabWritesItsFirstPageShapePerSourceAndTab() = runComposeUiTest(420, 900) {
        val graph = testGraph()
        val gate = CompletableDeferred<TabPage>()
        val info = ChannelInfo("t.ext", "c", "Channel", hasUploads = true, tabs = listOf(CreatorTab.PLAYLISTS))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val holder = ChannelTabs(scope, { _ -> null }, { _, _ -> gate.await() })
        setContent { TestHost(graph) { ChannelBodyUnderTest(graph, holder, info) } }
        waitUntil(timeoutMillis = 5_000) { holder.selected.value == CreatorTab.PLAYLISTS }
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        gate.complete(TabPage(items = listOf(Item("c1", ContentType.COMIC, "Comic", "https://t.test/c1"))))
        val pref = lastCardShapePref("channel/t.ext/playlists")
        assertEquals("device.lastCardShape.channel/t.ext/playlists", pref.key)
        waitUntil(timeoutMillis = 5_000) { runBlocking { graph.prefs.prefValue(pref) == CardShape.PORTRAIT } }
        scope.cancel()
    }
}
