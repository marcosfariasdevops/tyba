package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** On a window under 480dp tall (a phone in landscape, #399) or under 600dp wide (a phone in portrait, #445) the player page drops its frame so the video spans the window width. */
@OptIn(ExperimentalTestApi::class)
class PlayerCompactWindowTest : UiTest() {
    private fun ComposeUiTest.player() {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { ui ->
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                    ui.platform.engine.pause()
                    ui.expanded = true
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.video() = onNodeWithTag("player-video").fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.mainPane() = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot

    @Test
    fun compactHeightIsUnderFourHundredEightyDp() {
        assertTrue(windowInfo(800, 360).compactHeight)
        assertFalse(windowInfo(800, 480).compactHeight)
        assertFalse(windowInfo(400, 800).compactHeight)
    }

    @Test
    fun onAPhoneInLandscapeTheVideoSpansTheWindowWidth() = runComposeUiTest(800, 360) {
        player()
        val video = video()
        assertEquals(0f, video.left, 0.5f)
        assertEquals(800f, video.right, 0.5f)
        assertTrue(video.height <= 360f)
        val pane = mainPane()
        assertEquals(0f, pane.left, 0.5f)
        assertEquals(800f, pane.right, 0.5f)
    }

    @Test
    fun onATallWindowTheFrameStays() = runComposeUiTest(800, 600) {
        player()
        val video = video()
        assertTrue(video.left > 0f)
        assertTrue(video.right < 800f)
        assertTrue(mainPane().left > 0f)
    }

    @Test
    fun onATwoPaneWindowTheFrameStays() = runComposeUiTest(1300, 900) {
        player()
        assertTrue(video().left > 0f)
        assertTrue(mainPane().left > 0f)
    }

    @Test
    fun compactWidthIsUnderSixHundredDp() {
        assertTrue(windowInfo(400, 800).compactWidth)
        assertFalse(windowInfo(600, 800).compactWidth)
    }

    @Test
    fun onAPhoneInPortraitTheVideoTouchesBothEdges() = runComposeUiTest(400, 800) {
        player()
        val video = video()
        assertEquals(0f, video.left, 0.5f)
        assertEquals(400f, video.right, 0.5f)
        assertEquals(400f * 9f / 16f, video.height, 0.5f)
        val pane = mainPane()
        assertEquals(0f, pane.left, 0.5f)
        assertEquals(400f, pane.right, 0.5f)
    }

    @Test
    fun onAMediumWindowInPortraitTheFrameStays() = runComposeUiTest(700, 1000) {
        player()
        assertTrue(video().left > 0f)
        assertTrue(mainPane().left > 0f)
    }
}
