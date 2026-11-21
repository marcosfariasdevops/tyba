package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PlayerClickTest {
    private lateinit var ui: PlayerUi
    private val center = Offset(500f, 250f)

    private fun SkikoComposeUiTest.player() {
        val library = testLibrary()
        setContent {
            TestHost(library, desktop = true) {
                ui = LocalPlayerUi.current
                LaunchedEffect(Unit) { ui.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u")) }
                ExpandedPlayer(ui, titleBar = false)
            }
        }
        waitForIdle()
    }

    private val playing get() = ui.platform.engine.state.value.playing
    private val fullscreen get() = ui.platform.windowMode.fullscreen.value

    @Test fun aClickOnTheVideoPlaysOrPauses() = runDesktopComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performMouseInput { click(center) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(!before, playing)
        assertEquals(false, fullscreen)
    }

    @Test fun aDoubleClickTogglesFullscreenAndLeavesPlaybackAlone() = runDesktopComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performMouseInput { doubleClick(center) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(true, fullscreen)
        assertEquals(before, playing)
    }

    private val seeks get() = (ui.platform.engine as io.gitlab.marcosfariasdev.tyba.core.player.FakeEngine).seeks

    @Test fun aDoubleTapOnTheRightHalfSkipsForwardAndOnTheLeftGoesBack() = runDesktopComposeUiTest(1000, 800) {
        player()
        ui.platform.engine.seekTo(60_000)
        onRoot().performTouchInput { doubleClick(Offset(800f, 250f)) }
        waitForIdle()
        onNodeWithText("+10 s").assertExists()
        onRoot().performTouchInput { doubleClick(Offset(200f, 250f)) }
        waitForIdle()
        assertEquals(listOf(60_000L, 70_000L, 60_000L), seeks)
        assertEquals(false, fullscreen)
    }

    @Test fun aMouseDoubleClickNeverSeeks() = runDesktopComposeUiTest(1000, 800) {
        player()
        onRoot().performMouseInput { doubleClick(Offset(800f, 250f)) }
        waitForIdle()
        assertEquals(emptyList(), seeks)
    }

    @Test fun aTapOnTouchLeavesPlaybackAlone() = runDesktopComposeUiTest(1000, 800) {
        player()
        val before = playing
        onRoot().performTouchInput { click(center) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(before, playing)
    }
}
