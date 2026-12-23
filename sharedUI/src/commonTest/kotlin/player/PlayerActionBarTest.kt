package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/player.md: Like, Dislike, Save, Download and More by the title; the menu has what the bar has no button for. */
@OptIn(ExperimentalTestApi::class)
class PlayerActionBarTest : UiTest() {
    private fun ComposeUiTest.player() {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { ui ->
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                    ui.platform.engine.pause()
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
            }
        }
        waitForIdle()
    }

    @Test fun theBarHasItsFiveActionsAndNoOther() = runComposeUiTest(1300, 900) {
        player()
        listOf("Like", "Dislike", "Save", "Download", "More options").forEach { onNodeWithContentDescription(it).assertExists() }
        onNodeWithContentDescription("Save to Watch later").assertDoesNotExist()
        listOf("Like", "Dislike", "Save", "Download", "More options").map { onNodeWithContentDescription(it).getBoundsInRoot() }.let { all ->
            all.forEach { assertTrue(it.height >= 48.dp && it.width >= 48.dp, "$it is under the touch target") }
            all.zipWithNext().forEach { (a, b) -> assertTrue(a.right <= b.left, "$a covers $b") }
        }
    }

    @Test fun likeTogglesOnItsOwn() = runComposeUiTest(1300, 900) {
        player()
        onNodeWithContentDescription("Like").performClick()
        waitForIdle()
        onNodeWithContentDescription("Liked").assertExists()
    }

    @Test fun saveOpensThePlaylistPicker() = runComposeUiTest(1300, 900) {
        player()
        onNodeWithContentDescription("Save").performClick()
        waitForIdle()
        onNodeWithText("New playlist").assertExists()
    }

    @Test fun watchLaterTogglesInTheMenu() = runComposeUiTest(700, 900) {
        player()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithContentDescription("Save to Watch later").assertExists()
    }

    @Test fun onAWidePageTheActionsAreBesideTheTitle() = runComposeUiTest(1300, 900) {
        player()
        val title = onAllNodes(isHeading() and hasText("Tp")).fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot
        val actions = onNodeWithTag("details-actions").fetchSemanticsNode().boundsInRoot
        assertTrue(actions.left >= title.right && actions.top < title.bottom, "the actions at $actions, expected beside the title at $title")
    }

    /** The bar of a video whose download is [offer], of its sound alone when [audioOnly], while it plays with its picture or [played] as audio; what the bar and its menu do goes to [done]. */
    private fun ComposeUiTest.bar(offer: DownloadOffer, done: MutableList<ItemAction>, audioOnly: Boolean = false, played: Boolean = false) {
        val graph = testGraph()
        val n = NowPlaying(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"), loading = false, audioOnly = played)
        val inPlayer = { context: ItemContext -> if (context is ItemContext.Player) listOf(ItemAction.Download(offer, audioOnly)) else emptyList() }
        val menu = ItemMenuEvents({ _, c -> flowOf(inPlayer(c)) }, { _, c -> inPlayer(c) }, { _, a -> null.also { done += a } }, { _, _ -> })
        setContent {
            TestHost(graph, desktop = true) {
                val host = PlayerActionsHost({}, { 0L }, { WatchControls.None }, rememberCoroutineScope(), LocalNotices.current, menu, remember { testLinkEvents(graph) }, { ItemContext.Player(it.live, it.offline, it.audioOnly, null) })
                CompositionLocalProvider(LocalPlayerActions provides host) { PlayerActions(n, compact = false) }
            }
        }
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
    }

    @Test fun afterAFailedDownloadTheMenuTriesItsAudioAlone() = runComposeUiTest(700, 900) {
        val done = mutableListOf<ItemAction>()
        bar(DownloadOffer.RETRY, done)
        onNodeWithText("Download audio only").performClick()
        waitForIdle()
        assertEquals(listOf<ItemAction>(ItemAction.Download(DownloadOffer.RETRY, audioOnly = true)), done)
    }

    @Test fun onlyAFailedDownloadHasTheOtherFormat() = runComposeUiTest(700, 900) {
        bar(DownloadOffer.QUEUED, mutableListOf())
        onNodeWithText("Download audio only").assertDoesNotExist()
    }

    @Test fun aVideoPlayedAsAudioHasTheAudioRetryToo() = runComposeUiTest(700, 900) {
        val done = mutableListOf<ItemAction>()
        bar(DownloadOffer.RETRY, done, played = true)
        onNodeWithText("Download audio only").performClick()
        waitForIdle()
        assertEquals(listOf<ItemAction>(ItemAction.Download(DownloadOffer.RETRY, audioOnly = true)), done)
    }

    @Test fun afterAFailedAudioDownloadTheMenuTriesTheVideo() = runComposeUiTest(700, 900) {
        val done = mutableListOf<ItemAction>()
        bar(DownloadOffer.RETRY, done, audioOnly = true)
        onNodeWithText("Download audio only").assertDoesNotExist()
        onNodeWithText("Download video").performClick()
        waitForIdle()
        assertEquals(listOf<ItemAction>(ItemAction.Download(DownloadOffer.RETRY, audioOnly = false)), done)
    }
}
