package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.ReopenedPage
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** The bottom sheet of a page on one pane (docs/player.md): the comments from their card, or the panel, one in the other's place. */
@OptIn(ExperimentalTestApi::class)
class CommentsSheetTest : UiTest() {
    private lateinit var ui: PlayerUi
    private val page = ReopenedPage()
    private val keyboard = KeyboardMode()
    private val talked = PlayItem("tube", "v", ContentType.VIDEO, "Talked about", "https://tube.example.com/v")
    private val silent = PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Silent", "https://x/p.mp4")
    private val heard = PlayItem(RSS_SOURCE, "a", ContentType.PODCAST, "Heard", "https://x/a.mp3")

    private fun ComposeUiTest.open(item: PlayItem) {
        runOnIdle { ui.controller.open(item) }
        onNodeWithText(item.title).assertExists()
    }

    private fun ComposeUiTest.waitForTag(tag: String, shown: Boolean = true) = waitUntil(timeoutMillis = 5_000) {
        runCatching { onNodeWithTag(tag).run { if (shown) assertExists() else assertDoesNotExist() } }.isSuccess
    }

    private fun ComposeUiTest.openComments() {
        waitUntil(timeoutMillis = 5_000) { runCatching { onNodeWithText("First!").assertExists() }.isSuccess }
        // why: a touch click leaves keyboard mode on Android, where the sheet would take no focus
        onNodeWithTag("comments-card").performScrollTo()
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("comments-card"))).performSemanticsAction(SemanticsActions.OnClick)
        waitForTag("comments-sheet")
    }

    /** The player on [talked], whose source has comments, with [silent] and its related items at hand. */
    private fun player(height: Int = 1200, queued: List<PlayItem> = emptyList(), block: ComposeUiTest.() -> Unit) = runComposeUiTest(400, height) {
        val graph = testGraph()
        runBlocking {
            val manifest = """{"id":"tube","name":"Tube","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["tube.example.com"],"capabilities":["detail"]}"""
            val video = """{"id":"v","type":"video","title":"Talked about","url":"https://tube.example.com/v"}"""
            val related = """{"id":"r","type":"video","title":"Related one","url":"https://tube.example.com/r"}"""
            val code = """globalThis.extension = {
                async detail(id) { return {"item":$video,"chapters":[{"title":"Start","startSeconds":0},{"title":"Later","startSeconds":60}],"related":[$related]}; },
                async streams() { return {"streams":[{"url":"https://tube.example.com/v.mp4","kind":"progressive"}]}; },
                async comments() { return {"items":[{"id":"a","text":"First!"}]}; }
            };"""
            graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("tube.example.com"))
            queued.forEach { graph.queueRepository.enqueue(it) }
        }
        setContent {
            keyboard.Capture()
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                page.Content { ExpandedPlayer(player, titleBar = false, together = WatchControls.None) }
            }
        }
        runOnIdle { ui.expanded = true }
        open(talked)
        keyboard.use()
        block()
    }

    // why: Material gives the focus to the first control of a sheet that comes up, which is its handle
    private val focusInTheSheet = isFocused() and (hasContentDescription("Drag handle") or hasAnyAncestor(hasTestTag("comments-sheet")))
    private val focusOnTheCard = isFocused() and hasAnyAncestor(hasTestTag("comments-card"))

    @Test fun theCardOpensTheCommentsAndEscapeClosesThem() = player {
        openComments()
        onNodeWithText("Most liked").assertExists()
        onNode(focusInTheSheet).assertExists()
        onNode(focusInTheSheet).performKeyInput { pressKey(Key.Escape) }
        waitForTag("comments-sheet", shown = false)
        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithTag("comments-card").assertExists()
    }

    @Test fun theKeyboardsFocusGoesIntoTheCommentsAndBackToTheirCard() = player {
        waitUntil(timeoutMillis = 5_000) { runCatching { onNodeWithText("First!").assertExists() }.isSuccess }
        // why: a key press puts the page in keyboard mode, where a card takes the focus
        repeat(TABS) { if (runCatching { onNode(focusOnTheCard).assertExists() }.isFailure) onNode(isFocused()).performKeyInput { pressKey(Key.Tab) } }
        onNode(focusOnTheCard).performKeyInput { pressKey(Key.Enter) }
        waitForTag("comments-sheet")
        onNode(focusInTheSheet).assertExists()
        onNode(focusInTheSheet).performKeyInput { pressKey(Key.Escape) }
        waitForTag("comments-sheet", shown = false)
        onNode(focusOnTheCard).assertExists()
    }

    @Test fun thePanelButtonPutsThePanelInTheCommentsPlace() = player {
        openComments()
        onNodeWithContentDescription("Show panel").performClick()
        waitForTag("comments-sheet", shown = false)
        onNodeWithTag("player-panel").assertExists()
        onNodeWithContentDescription("Hide panel").performClick()
        waitForTag("player-panel", shown = false)
    }

    @Test fun anItemWithNoCommentsShowsThePanelInTheSheet() = player {
        openComments()
        open(silent)
        waitForTag("comments-sheet", shown = false)
        onNodeWithTag("player-panel").assertExists()
        panelTab("Queue").assertIsSelected()
        onNode(isFocused()).performKeyInput { pressKey(Key.Escape) }
        waitForTag("player-panel", shown = false)
    }

    @Test fun thePanelStaysOnceItTookTheCommentsPlace() = player {
        openComments()
        open(silent)
        waitForTag("comments-sheet", shown = false)
        open(talked)
        waitUntil(timeoutMillis = 5_000) { runCatching { onNodeWithTag("comments-card").assertExists() }.isSuccess }
        waitForIdle()
        onNodeWithTag("comments-sheet").assertDoesNotExist()
        onNodeWithTag("player-panel").assertExists()
    }

    @Test fun aControlKeepsTheFocusAsTheNextItemHasNoComments() = player {
        openComments()
        onNodeWithContentDescription("Fullscreen").requestFocus()
        open(silent)
        waitForTag("comments-sheet", shown = false)
        waitForIdle()
        onNode(isFocused() and hasContentDescription("Fullscreen")).assertExists()
    }

    @Test fun aControlKeepsTheFocusAsTheaterHidesTheComments() = player {
        openComments()
        onNodeWithContentDescription("Fullscreen").requestFocus()
        onNode(isFocused() and hasContentDescription("Fullscreen")).performKeyInput { pressKey(Key.T) }
        waitForTag("comments-sheet", shown = false)
        waitForIdle()
        onNode(isFocused() and hasContentDescription("Fullscreen")).assertExists().performKeyInput { pressKey(Key.T) }
        waitForTag("comments-sheet")
    }

    @Test fun escapeClosesTheSheetAfterTheFocusedCommentsWent() = player {
        openComments()
        onNodeWithTag("comments-order").requestFocus()
        onNode(isFocused() and hasTestTag("comments-order")).assertExists()
        open(silent)
        waitForTag("comments-sheet", shown = false)
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.Escape) }
        waitForTag("player-panel", shown = false)
    }

    @Test fun theSheetGoesWithTheVideoAndTheKeysReachTheAudioPage() = player {
        openComments()
        onNodeWithTag("comments-order").requestFocus()
        open(heard)
        waitForTag("audio-transport")
        waitForTag("comments-sheet", shown = false)
        onNode(isFocused()).performKeyInput { pressKey(Key.Escape) }
        waitUntil(timeoutMillis = 5_000) { !ui.expanded }
    }

    @Test fun theSheetComesBackWithTheComments() = player {
        openComments()
        runOnIdle { page.leave() }
        waitForTag("comments-sheet", shown = false)
        runOnIdle { page.reopen() }
        waitForTag("comments-sheet")
    }

    private fun ComposeUiTest.panelTab(label: String) = onNode(isSelectable() and hasContentDescription(label) and hasAnyAncestor(hasTestTag("player-panel")))

    @Test fun seeAllOpensTheListItEnds() = player(height = 2000) {
        // why: the panel stays on the tab it was left on, here one that is not the list of the page
        onNodeWithContentDescription("Show panel").performClick()
        waitUntil(timeoutMillis = 5_000) { runCatching { panelTab("Chapters").assertExists() }.isSuccess }
        panelTab("Chapters").performClick().assertIsSelected()
        onNodeWithContentDescription("Hide panel").performClick()
        waitForTag("player-panel", shown = false)
        onNodeWithText("See all").performScrollTo().performClick()
        waitForTag("player-panel")
        waitUntil { runCatching { panelTab("Up next").assertIsSelected() }.isSuccess }
    }

    private companion object {
        const val TABS = 40
    }
}
