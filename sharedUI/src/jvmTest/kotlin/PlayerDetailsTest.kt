package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.player.CommentsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerActions
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerActionsHost
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerChannel
import io.gitlab.marcosfariasdev.tyba.sharedui.player.VideoDetails
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchControls
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** The video page under the title (#448): no tabs; the description collapses under the title, comments are the only content below. */
@OptIn(ExperimentalTestApi::class)
class PlayerDetailsTest {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "A video", "u")
    private val playing = NowPlaying(item, loading = false, detail = Detail(Item("v", ContentType.VIDEO, "A video", "u"), description = "The description text"))
    private val comment = Comment("a", "first comment", CreatorRef("UC1", "@alice"))

    @Composable
    private fun Details(graph: TestGraph, ui: (CommentThreads?) -> CommentsUi, fetch: (suspend (String?) -> Page<Comment>)?, now: NowPlaying) {
        val scope = rememberCoroutineScope()
        val threads = fetch?.let { f -> remember { CommentThreads(scope, graph.channels.autoload(AutoloadList.COMMENTS), fetch = f) } }
        val page = rememberScrollState()
        val actions = remember { testItemActions(graph) }
        val host = PlayerActionsHost({}, { 0L }, { WatchControls.None }, scope, LocalNotices.current, remember { actions.menuEvents() }, remember { testLinkEvents(graph) }, actions::player)
        // why: the channel row's state and its subscribe and unsubscribe, as PlayerViewModel hands them to the player, over the test's library
        val subscriptions by remember { graph.subscriptions.all() }.collectAsState(null)
        val groups by remember { graph.groups.grouped() }.collectAsState(null)
        var subscribing by remember { mutableStateOf<ChannelTarget?>(null) }
        val channel = PlayerChannel(
            subscriptions,
            channelTargets(now.item.source, now.item.creatorChannels()),
            subscribing,
            groups,
            onSubscribing = { subscribing = it },
            onSubscribe = { t, ids, new -> graph.subscriptions.subscribe(t.source, t.creator, ids, new) },
            onUnsubscribe = { t -> scope.launch { graph.subscriptions.remove(t.source, t.creator.id) } },
        )
        CompositionLocalProvider(LocalPlayerActions provides host) {
            Column(Modifier.height(800.dp).verticalScroll(page)) {
                VideoDetails(now, ui(threads), channel, {}, { _, _, _ -> }, {}, page, Modifier)
            }
        }
    }

    private fun on(threads: CommentThreads?) = CommentsUi(false, false, CommentsMode.OFF, null, null, below = threads)

    private fun ComposeUiTest.show(graph: TestGraph = testGraph(), ui: (CommentThreads?) -> CommentsUi = ::on, now: NowPlaying = playing, fetch: (suspend (String?) -> Page<Comment>)?) {
        setContent { TestHost(graph) { Details(graph, ui, fetch, now) } }
        waitForIdle()
    }

    private fun ComposeUiTest.waitForText(text: String) = waitUntil { runCatching { onNodeWithText(text).assertExists() }.isSuccess }

    @Test fun withCommentsTheyShowBelowAndTheDescriptionStartsCollapsed() = runComposeUiTest {
        show { Page(listOf(comment)) }
        waitForText("first comment")
        onNodeWithText("The description text").assertDoesNotExist()
        onNodeWithText("Description").assertDoesNotExist()
        onNodeWithContentDescription("Show description").performClick()
        waitForText("The description text")
        onNodeWithContentDescription("Hide description").performClick()
        waitUntil { runCatching { onNodeWithText("The description text").assertDoesNotExist() }.isSuccess }
    }

    @Test fun theArrowEndsTheChannelRowAndTheDescriptionOpensUnderIt() = runComposeUiTest {
        show(now = playing.copy(item = item.copy(creatorId = "UC1", creatorName = "Alice"))) { Page(listOf(comment)) }
        onNode(hasTestTag("details-expand") and hasAnyAncestor(hasTestTag("details-channel"))).assertExists()
        val row = onNodeWithTag("details-channel").getBoundsInRoot()
        val arrow = onNodeWithTag("details-expand").getBoundsInRoot()
        assertTrue(arrow.right > row.right - 64.dp, "the arrow sits at the row's right end")
        onNodeWithContentDescription("Show description").performClick()
        waitForText("The description text")
        assertTrue(onNodeWithTag("details-description").getBoundsInRoot().top >= row.bottom, "the description opens under the channel row")
    }

    @Test fun withCommentsOffTheDescriptionOpensAndNothingIsBelow() = runComposeUiTest {
        show(ui = { CommentsUi(false, false, CommentsMode.OFF, null, null, belowOff = SurfaceOff.GLOBAL_SWITCH) }, fetch = null)
        onNodeWithText("The description text").assertExists()
        onNodeWithContentDescription("Hide description").assertExists()
        onNodeWithTag("details-comments").assertDoesNotExist()
    }

    @Test fun withAutoloadOffALoadCommentsButtonHoldsTheirPlace() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(autoloadPref(AutoloadList.COMMENTS), false) }
        show(graph) { Page(listOf(comment)) }
        onNodeWithText("Load comments").assertExists()
        onNodeWithText("first comment").assertDoesNotExist()
        onNodeWithText("Load comments").performClick()
        waitForText("first comment")
        onNodeWithText("Load comments").assertDoesNotExist()
    }

    @Test fun withNoCommentsTheListSaysSo() = runComposeUiTest {
        show { Page(emptyList()) }
        waitForText("No comments")
        onNodeWithText("The description text").assertDoesNotExist()
    }

    @Test fun aSubscribedChannelShowsUnsubscribeAndLeavesOnConfirmation() = runComposeUiTest {
        val lib = testGraph()
        runBlocking { lib.subscriptions.subscribe("s", CreatorRef("UC1", "Alice"), emptySet()) }
        show(lib, now = playing.copy(item = item.copy(creatorId = "UC1", creatorName = "Alice"))) { Page(emptyList()) }
        waitUntil { runCatching { onNodeWithText("Unsubscribe").assertExists() }.isSuccess }
        onNodeWithText("Unsubscribe").performClick()
        waitUntil { runCatching { onNodeWithText("Unsubscribe?").assertExists() }.isSuccess }
        onAllNodesWithText("Unsubscribe").onLast().performClick()
        waitUntil { runBlocking { lib.subscriptions.of("s", "UC1").first() } == null }
        onNodeWithText("Subscribe").assertExists()
    }

    @Test fun aMultiChannelItemOpensTheChannelListFromItsControl() = runComposeUiTest {
        val multi = item.copy(creatorId = "UC1", creatorName = "Alice", creators = listOf(CreatorRef("UC1", "Alice"), CreatorRef("UC2", "Bob")))
        show(now = playing.copy(item = multi)) { Page(emptyList()) }
        onNodeWithText("Subscribe").performClick()
        waitUntil { runCatching { onNodeWithTag("channel-list-dialog").assertExists() }.isSuccess }
        onNodeWithTag("channel-list-dialog").assertExists()
    }

    @Test fun theSubscribeControlOpensTheSubscribeDialogAndFollows() = runComposeUiTest {
        val lib = testGraph()
        show(lib, now = playing.copy(item = item.copy(creatorId = "UC1", creatorName = "Alice"))) { Page(emptyList()) }
        waitUntil { runCatching { onNodeWithText("Subscribe").assertExists() }.isSuccess }
        onNodeWithText("Subscribe").performClick()
        waitUntil { runCatching { onNodeWithTag("subscribe-dialog").assertExists() }.isSuccess }
        onAllNodesWithText("Subscribe").onLast().performClick()
        waitUntil { runBlocking { lib.subscriptions.of("s", "UC1").first() } != null }
        onNodeWithText("Unsubscribe").assertExists()
    }

    @Test fun theDescriptionArrowTogglesWithTheSubscribeControlPresent() = runComposeUiTest {
        val lib = testGraph()
        runBlocking { lib.subscriptions.subscribe("s", CreatorRef("UC1", "Alice"), emptySet()) }
        show(lib, now = playing.copy(item = item.copy(creatorId = "UC1", creatorName = "Alice"))) { Page(emptyList()) }
        waitUntil { runCatching { onNodeWithText("Unsubscribe").assertExists() }.isSuccess }
        onNodeWithContentDescription("Show description").performClick()
        waitForText("The description text")
        onNodeWithText("Unsubscribe").assertExists()
        onNodeWithContentDescription("Hide description").performClick()
        waitUntil { runCatching { onNodeWithText("The description text").assertDoesNotExist() }.isSuccess }
    }
}
