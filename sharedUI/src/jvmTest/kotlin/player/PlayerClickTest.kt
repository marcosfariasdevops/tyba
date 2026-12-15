package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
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
import io.gitlab.marcosfariasdev.tyba.sharedui.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchControls
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PlayerClickTest {
    private lateinit var ui: PlayerUi

    // why: on the video (616 x 347 here, beside the side panel) and clear of the Retry button; a bare `center` inside performMouseInput is the root's, below the video
    private val onVideo = Offset(100f, 300f)

    private fun SkikoComposeUiTest.player() {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
            }
        }
        waitForIdle()
    }

    private val playing get() = ui.platform.engine.state.value.playing
    private val fullscreen get() = ui.platform.windowMode.fullscreen.value

    @Test fun aClickOnTheVideoPlaysOrPauses() = runDesktopComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performMouseInput { click(onVideo) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(!before, playing)
        assertEquals(false, fullscreen)
    }

    @Test fun aDoubleClickTogglesFullscreenAndLeavesPlaybackAlone() = runDesktopComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performMouseInput { doubleClick(onVideo) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(true, fullscreen)
        assertEquals(before, playing)
    }

    private val seeks get() = (ui.platform.engine as io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine).seeks

    @Test fun aDoubleTapOnTheRightHalfSkipsForwardAndOnTheLeftGoesBack() = runDesktopComposeUiTest(1000, 800) {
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

    @Test fun aMouseDoubleClickNeverSeeks() = runDesktopComposeUiTest(1000, 800) {
        player()
        onRoot().performMouseInput { doubleClick(Offset(500f, 200f)) }
        waitForIdle()
        assertEquals(emptyList(), seeks)
    }

    @Test fun aTapOnTouchLeavesPlaybackAlone() = runDesktopComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performTouchInput { click(onVideo) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(before, playing)
    }
}
