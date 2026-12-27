package io.gitlab.marcosfariasdev.tyba.sharedui.player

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
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The video page under the video (docs/player.md): the title, where the item is from, the actions, the About and the comments. */
@OptIn(ExperimentalTestApi::class)
class PlayerDetailsTest : UiTest() {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "A video", "u")
    private val playing = NowPlaying(item, loading = false, detail = Detail(Item("v", ContentType.VIDEO, "A video", "u"), description = "The description text"))
    private val comment = Comment("a", "first comment", CreatorRef("UC1", "@alice"))

    @Composable
    private fun Details(graph: TestGraph, ui: (CommentThreads?) -> CommentsUi, fetch: (suspend (String?) -> Page<Comment>)?, now: NowPlaying, onComments: (() -> Unit)?) {
        val scope = rememberCoroutineScope()
        val threads = fetch?.let { f -> remember { CommentThreads(scope, graph.prefs.pref(autoloadPref(AutoloadList.COMMENTS)), fetch = f) } }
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
                VideoDetails(now, ui(threads), channel, {}, { _, _, _ -> }, {}, page, onComments = onComments)
            }
        }
    }

    private fun on(threads: CommentThreads?) = CommentsUi(false, false, CommentsMode.OFF, null, null, below = threads)

    private fun hearted(threads: CommentThreads?) = CommentsUi(false, false, CommentsMode.OFF, null, null, below = threads, order = CommentOrder.HEARTED)

    private fun ComposeUiTest.show(graph: TestGraph = testGraph(), ui: (CommentThreads?) -> CommentsUi = ::on, now: NowPlaying = playing, shell: Shell = testShell(), onComments: (() -> Unit)? = null, fetch: (suspend (String?) -> Page<Comment>)?) {
        setContent { TestHost(graph, shell = shell) { Details(graph, ui, fetch, now, onComments) } }
        waitForIdle()
    }

    private fun ComposeUiTest.waitForText(text: String) = waitUntil { runCatching { onNodeWithText(text).assertExists() }.isSuccess }

    @Test fun withCommentsTheyShowBelowAndTheDescriptionStartsCollapsed() = runComposeUiTest {
        show { Page(listOf(comment)) }
        waitForText("first comment")
        onNodeWithTag("details-description").assertDoesNotExist()
        onNodeWithText("The description text").assertExists()
        onNodeWithText("Show details").performClick()
        waitUntil { runCatching { onNodeWithTag("details-description").assertExists() }.isSuccess }
        onNodeWithText("Hide details").performClick()
        waitUntil { runCatching { onNodeWithTag("details-description").assertDoesNotExist() }.isSuccess }
    }

    @Test fun theClosedAboutOpensFromAnywhereOnItsCard() = runComposeUiTest {
        show { Page(listOf(comment)) }
        onNodeWithText("The description text").performClick()
        waitUntil { runCatching { onNodeWithTag("details-description").assertExists() }.isSuccess }
    }

    @Test fun onAPhoneTheAboutOpensFromTheTitlesArrow() = runComposeUiTest(390, 844) {
        show { Page(listOf(comment)) }
        onNodeWithText("The description text").assertDoesNotExist()
        onNodeWithTag("details-about").assertDoesNotExist()
        val title = onNodeWithText("A video").getBoundsInRoot()
        val arrow = onNodeWithTag("details-expand").getBoundsInRoot()
        assertTrue(arrow.left >= title.right && arrow.top < title.bottom, "the arrow ends the title's row")
        onNodeWithContentDescription("Show details").performClick()
        waitForText("The description text")
        onNodeWithContentDescription("Hide details").assertExists()
    }

    private val episode = playing.copy(
        item = item.copy(creatorId = "UC1", creatorName = "Alice"),
        entryRef = EntryRef("show", "The Show", "s2", 2, 5.0),
        detail = Detail(Item("v", ContentType.VIDEO, "A video", "u", publishedAtMillis = 0L), views = 1_200),
    )

    @Test fun anEpisodeNamesItsWorkAndSectionAndOpensTheWork() = runComposeUiTest {
        val stack = NavState()
        show(now = episode, shell = testShell(stack = stack)) { Page(emptyList()) }
        onNodeWithText("5. A video").assertExists()
        onNodeWithTag("details-channel").assertTextContains("The Show · Season 2 · ", substring = true).performClick()
        waitForIdle()
        assertEquals("show", stack.shown.filterIsInstance<SeriesRoute>().single().seriesId)
    }

    @Test fun anythingElseNamesItsChannelAndViewsAndOpensTheChannel() = runComposeUiTest {
        val stack = NavState()
        show(now = episode.copy(entryRef = null), shell = testShell(stack = stack)) { Page(emptyList()) }
        onNodeWithTag("details-channel").assertTextContains("Alice · 1.2K views", substring = true).performClick()
        waitForIdle()
        assertEquals("UC1", stack.channels.single().creatorId)
    }

    @Test fun anItemWithNoChannelHasNothingToOpen() = runComposeUiTest {
        show(now = episode.copy(item = item, entryRef = null)) { Page(emptyList()) }
        onNodeWithTag("details-channel").assertTextContains("1.2K views", substring = true).assertHasNoClickAction()
    }

    @Test fun withCommentsOffTheDescriptionOpensAndNothingIsBelow() = runComposeUiTest {
        show(ui = { CommentsUi(false, false, CommentsMode.OFF, null, null, belowOff = SurfaceOff.GLOBAL_SWITCH) }, fetch = null)
        onNodeWithText("The description text").assertExists()
        onNodeWithText("Hide details").assertExists()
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
        onNodeWithTag("details-description").assertDoesNotExist()
    }

    @Test fun aSubscribedChannelShowsUnsubscribeAndLeavesOnConfirmation() = runComposeUiTest {
        val lib = testGraph()
        runBlocking { lib.subscriptions.subscribe("s", CreatorRef("UC1", "Alice"), emptySet()) }
        show(lib, now = playing.copy(item = item.copy(creatorId = "UC1", creatorName = "Alice"))) { Page(emptyList()) }
        waitUntil { runCatching { onNodeWithText("Unfollow").assertExists() }.isSuccess }
        onNodeWithText("Unfollow").performClick()
        waitUntil { runCatching { onNodeWithText("Unfollow?").assertExists() }.isSuccess }
        onAllNodesWithText("Unfollow").onLast().performClick()
        waitUntil { runBlocking { lib.subscriptions.of("s", "UC1").first() } == null }
        onNodeWithText("Follow").assertExists()
    }

    @Test fun aMultiChannelItemOpensTheChannelListFromItsControl() = runComposeUiTest {
        val multi = item.copy(creatorId = "UC1", creatorName = "Alice", creators = listOf(CreatorRef("UC1", "Alice"), CreatorRef("UC2", "Bob")))
        show(now = playing.copy(item = multi)) { Page(emptyList()) }
        onNodeWithText("Follow").performClick()
        waitUntil { runCatching { onNodeWithTag("channel-list-dialog").assertExists() }.isSuccess }
        onNodeWithTag("channel-list-dialog").assertExists()
    }

    @Test fun theSubscribeControlOpensTheSubscribeDialogAndFollows() = runComposeUiTest {
        val lib = testGraph()
        show(lib, now = playing.copy(item = item.copy(creatorId = "UC1", creatorName = "Alice"))) { Page(emptyList()) }
        waitUntil { runCatching { onNodeWithText("Follow").assertExists() }.isSuccess }
        onNodeWithText("Follow").performClick()
        waitUntil { runCatching { onNodeWithTag("subscribe-dialog").assertExists() }.isSuccess }
        onAllNodesWithText("Follow").onLast().performClick()
        waitUntil { runBlocking { lib.subscriptions.of("s", "UC1").first() } != null }
        onNodeWithText("Unfollow").assertExists()
    }

    @Test fun aPageWithoutRoomShowsACardThatOpensTheComments() = runComposeUiTest(390, 844) {
        var opened = 0
        show(onComments = { opened++ }) { Page(listOf(comment)) }
        waitForText("first comment")
        onNodeWithTag("details-comments").assertDoesNotExist()
        onNodeWithTag("comments-card").performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test fun theCardOfAnItemWithNoCommentsOpensNothing() = runComposeUiTest(390, 844) {
        show(onComments = {}) { Page(emptyList()) }
        waitForText("No comments")
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("comments-card"))).assertDoesNotExist()
    }

    @Test fun theCardSaysWhenTheCommentsCouldNotBeLoaded() = runComposeUiTest(390, 844) {
        show(onComments = {}) { error("offline") }
        waitForText("Comments could not be loaded")
    }

    private val cardSpins = hasAnyAncestor(hasTestTag("comments-card")) and hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)

    @Test fun theCardSpinsWhileTheFirstPageLoads() = runComposeUiTest(390, 844) {
        show(onComments = {}) { awaitCancellation() }
        onNode(cardSpins, useUnmergedTree = true).assertExists()
    }

    @Test fun theCardOfAPageWithNoHeartedCommentOpensTheListWithoutSpinning() = runComposeUiTest(390, 844) {
        var opened = 0
        show(ui = ::hearted, onComments = { opened++ }) { Page(listOf(comment), "more") }
        waitUntil { runCatching { onNode(cardSpins, useUnmergedTree = true).assertDoesNotExist() }.isSuccess }
        onNodeWithText("first comment").assertDoesNotExist()
        onNodeWithTag("comments-card").performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test fun theCardSaysWhenNoCommentAtAllIsHearted() = runComposeUiTest(390, 844) {
        show(ui = ::hearted, onComments = {}) { Page(listOf(comment)) }
        waitForText("No comments hearted by the creator")
        onNode(cardSpins, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun theCardPassesOverABlankComment() = runComposeUiTest(390, 844) {
        show(onComments = {}) { Page(listOf(Comment("blank", " \n ", null), comment)) }
        waitForText("first comment")
    }

    @Test fun theCardOfBlankCommentsDoesNotSpin() = runComposeUiTest(390, 844) {
        show(onComments = {}) { Page(listOf(Comment("blank", " ", null))) }
        waitUntil { runCatching { onNode(cardSpins, useUnmergedTree = true).assertDoesNotExist() }.isSuccess }
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("comments-card"))).assertExists()
    }

    private fun ComposeUiTest.assertTheLineClearsTheArrow() {
        val (arrow, line) = listOf("details-expand", "details-channel").map { onNodeWithTag(it).fetchSemanticsNode().touchBoundsInRoot }
        listOf(arrow, line).forEach { assertTrue(it.width >= 47.5f && it.height >= 47.5f, "$it is under the touch target") }
        assertTrue(arrow.intersect(line).let { it.width <= 0.5f || it.height <= 0.5f }, "the line at $line covers the arrow at $arrow")
    }

    private val longWork = episode.copy(entryRef = EntryRef("show", "A work with a name that is much longer than the line it is given on a phone", "s2", 2, 5.0))

    @Test fun onAPhoneTheSourceLineLeavesTheArrowItsWholeTarget() = runComposeUiTest(390, 844) {
        show(now = longWork.copy(item = item)) { Page(listOf(comment)) }
        onNodeWithText("Follow").assertDoesNotExist()
        assertTheLineClearsTheArrow()
    }

    @Test fun onAPhoneTheSourceLineWithFollowLeavesTheArrowItsWholeTarget() = runComposeUiTest(390, 844) {
        show(now = longWork) { Page(listOf(comment)) }
        waitForText("Follow")
        assertTheLineClearsTheArrow()
    }
}
