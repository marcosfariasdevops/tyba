package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PlayerClickTest : UiTest() {
    private lateinit var ui: PlayerUi

    // why: on the video (616 x 347 here, beside the side panel) and clear of the controls at its middle and its edges; a bare `center` inside performMouseInput is the root's, below the video
    private val onVideo = Offset(100f, 160f)

    private fun ComposeUiTest.player() {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem("rss", "i", ContentType.VIDEO, "t", "https://t.test/i.mp4"))
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
            }
        }
        // why: a click on an item that loads or failed asks for its start, so these need one that plays
        waitUntil(timeoutMillis = 10_000) { ui.controller.nowPlaying.value?.loading == false && playing }
        waitForIdle()
    }

    private val playing get() = ui.platform.engine.state.value.playing
    private val fullscreen get() = ui.platform.windowMode.fullscreen.value

    @Test fun aClickOnTheVideoPlaysOrPauses() = runComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performMouseInput { click(onVideo) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(!before, playing)
        assertEquals(false, fullscreen)
    }

    @Test fun aDoubleClickTogglesFullscreenAndLeavesPlaybackAlone() = runComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performMouseInput { doubleClick(onVideo) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(true, fullscreen)
        assertEquals(before, playing)
    }

    private val seeks get() = (ui.platform.engine as io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine).seeks

    @Test fun aDoubleTapOnTheRightHalfSkipsForwardAndOnTheLeftGoesBack() = runComposeUiTest(1000, 800) {
        player()
        ui.platform.engine.seekTo(60_000)
        onRoot().performTouchInput { doubleClick(Offset(500f, 200f)) }
        waitForIdle()
        onNodeWithText("+10 s").assertExists()
        onRoot().performTouchInput { doubleClick(Offset(100f, 200f)) }
        waitForIdle()
        assertEquals(listOf(60_000L, 70_000L, 60_000L), seeks)
        assertEquals(false, fullscreen)
    }

    @Test fun aMouseDoubleClickNeverSeeks() = runComposeUiTest(1000, 800) {
        player()
        onRoot().performMouseInput { doubleClick(Offset(500f, 200f)) }
        waitForIdle()
        assertEquals(emptyList(), seeks)
    }

    @Test fun aTapOnTouchLeavesPlaybackAlone() = runComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performTouchInput { click(onVideo) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(before, playing)
    }
}
