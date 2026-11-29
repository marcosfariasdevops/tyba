package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.compactHeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** On a window under 480dp tall (a phone in landscape) the player page drops its frame so the video spans the window width (#399). */
@OptIn(ExperimentalTestApi::class)
class PlayerCompactHeightTest {
    private fun SkikoComposeUiTest.player() {
        val library = testLibrary()
        setContent {
            TestHost(library, desktop = true) {
                val ui = LocalPlayerUi.current
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                    ui.platform.engine.pause()
                    ui.expanded = true
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false)
            }
        }
        waitForIdle()
    }

    private fun SkikoComposeUiTest.video() = onNodeWithTag("player-video").fetchSemanticsNode().boundsInRoot

    private fun SkikoComposeUiTest.mainPane() = onNodeWithTag("player-main-pane").fetchSemanticsNode().boundsInRoot

    @Test
    fun compactHeightIsUnderFourHundredEightyDp() {
        assertTrue(windowInfo(800, 360).compactHeight)
        assertFalse(windowInfo(800, 480).compactHeight)
        assertFalse(windowInfo(400, 800).compactHeight)
    }

    @Test
    fun onAPhoneInLandscapeTheVideoSpansTheWindowWidth() = runDesktopComposeUiTest(800, 360) {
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
    fun onATallWindowTheFrameStays() = runDesktopComposeUiTest(800, 600) {
        player()
        val video = video()
        assertTrue(video.left > 0f)
        assertTrue(video.right < 800f)
        assertTrue(mainPane().left > 0f)
    }

    @Test
    fun onATwoPaneWindowTheFrameStays() = runDesktopComposeUiTest(1300, 900) {
        player()
        assertTrue(video().left > 0f)
        assertTrue(mainPane().left > 0f)
    }
}
