package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.formatRemainingTime
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class PlayerHudTest {
    private lateinit var ui: PlayerUi

    private class PreviewPlatform(private val base: PlayerPlatform) : PlayerPlatform by base {
        override val frames: FrameGrabber<ImageBitmap> = FrameGrabber { ImageBitmap(32, 18) }
    }

    private fun openPlayer(
        widthDp: Int,
        heightDp: Int,
        fullscreen: Boolean = false,
        withFrames: Boolean = false,
        block: SkikoComposeUiTest.() -> Unit,
    ) = runDesktopComposeUiTest(widthDp, heightDp) {
        val library = testLibrary()
        setContent {
            TestHost(library, desktop = true) {
                val base = LocalPlayerUi.current
                val hostUi = if (withFrames) {
                    PlayerUi(base.library, base.controller, PreviewPlatform(base.platform), base.downloads)
                } else {
                    base
                }
                ui = hostUi
                DisposableEffect(hostUi) {
                    hostUi.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Sample Video Title", "https://x/p.mp4"))
                    hostUi.controller.useCommentChapters(
                        "c1",
                        "Author",
                        listOf(
                            Chapter("Intro", 0.0),
                            Chapter("Deep Dive", 60.0),
                            Chapter("Wrap Up", 420.0),
                        ),
                    )
                    (hostUi.platform.engine as FakeEngine).state.update {
                        it.copy(
                            playing = false,
                            positionMillis = 90_000L,
                            durationMillis = 600_000L,
                            bufferedMillis = 300_000L,
                            subtitleTracks = listOf(Track("en", "English", "en"), Track("pt", "Portuguese", "pt")),
                        )
                    }
                    if (fullscreen) hostUi.platform.windowMode.setFullscreen(true)
                    hostUi.expanded = true
                    onDispose {}
                }
                CompositionLocalProvider(LocalPlayerUi provides hostUi) {
                    ExpandedPlayer(hostUi, titleBar = false)
                }
            }
        }
        waitForIdle()
        block()
    }

    @Test
    fun formatRemainingTimeFormatsNegativeDuration() {
        assertEquals("-8:30", formatRemainingTime(90_000L, 600_000L))
        assertEquals("-0:00", formatRemainingTime(600_000L, 600_000L))
        assertEquals("-0:00", formatRemainingTime(700_000L, 600_000L))
        assertEquals("-0:00", formatRemainingTime(10_000L, null))
        assertEquals("-1:05:00", formatRemainingTime(300_000L, 4_200_000L))
    }

    @Test
    fun floatingCapsulesAreInsetAndFlankSeekBarWithTimestamps() = openPlayer(1300, 900) {
        val video = onNodeWithTag("player-video").fetchSemanticsNode().boundsInRoot
        val topHud = onNodeWithTag("player-hud-top").fetchSemanticsNode().boundsInRoot
        val bottomHud = onNodeWithTag("player-hud-bottom").fetchSemanticsNode().boundsInRoot

        assertTrue(topHud.left > video.left, "top HUD left ${topHud.left} should be inset from video left ${video.left}")
        assertTrue(topHud.top > video.top, "top HUD top ${topHud.top} should be inset from video top ${video.top}")
        assertTrue(bottomHud.left > video.left, "bottom HUD left ${bottomHud.left} should be inset from video left ${video.left}")
        assertTrue(bottomHud.right < video.right, "bottom HUD right ${bottomHud.right} should be inset from video right ${video.right}")
        assertTrue(bottomHud.bottom < video.bottom, "bottom HUD bottom ${bottomHud.bottom} should be inset from video bottom ${video.bottom}")

        val current = onNodeWithTag("hud-time-current").fetchSemanticsNode().boundsInRoot
        val seek = onNodeWithContentDescription("Seek bar").fetchSemanticsNode().boundsInRoot
        val end = onNodeWithTag("hud-time-end").fetchSemanticsNode().boundsInRoot

        onNodeWithText("1:30").assertExists()
        onNodeWithText("10:00").assertExists()
        assertTrue(current.right <= seek.left, "current time right ${current.right} should precede seek bar left ${seek.left}")
        assertTrue(seek.right <= end.left, "seek bar right ${seek.right} should precede end time left ${end.left}")
    }

    @Test
    fun clickingEndTimestampTogglesRemainingTime() = openPlayer(1300, 900) {
        onNodeWithText("10:00").assertExists()
        onNodeWithTag("hud-time-end").performClick()
        waitForIdle()
        onNodeWithText("-8:30").assertExists()
        onNodeWithText("10:00").assertDoesNotExist()
        onNodeWithTag("hud-time-end").performClick()
        waitForIdle()
        onNodeWithText("10:00").assertExists()
    }

    @Test
    fun mediumAndExpandedBarsUseBalancedThreeZoneControlRow() = openPlayer(1300, 900) {
        val bottomHud = onNodeWithTag("player-hud-bottom").fetchSemanticsNode().boundsInRoot
        val left = onNodeWithTag("hud-zone-left").fetchSemanticsNode().boundsInRoot
        val center = onNodeWithTag("hud-zone-center").fetchSemanticsNode().boundsInRoot
        val right = onNodeWithTag("hud-zone-right").fetchSemanticsNode().boundsInRoot
        val play = onNodeWithTag("hud-play-pause").fetchSemanticsNode().boundsInRoot

        assertTrue(left.right <= center.left, "left zone right ${left.right} should sit left of center ${center.left}")
        assertTrue(center.right <= right.left, "center zone right ${center.right} should sit left of right zone ${right.left}")
        val hudMid = (bottomHud.left + bottomHud.right) / 2f
        val playMid = (play.left + play.right) / 2f
        assertTrue(abs(playMid - hudMid) <= 4f, "play button center $playMid expected near HUD center $hudMid")
        onNodeWithTag("hud-chapter-pill").assertExists().assertTextEquals("Deep Dive")
    }

    @Test
    fun compactWidthUsesCenterTransportAndCompactBottomPill() = openPlayer(400, 800) {
        onNodeWithTag("player-hud-center-transport").assertExists()
        onNodeWithTag("hud-zone-center").assertDoesNotExist()
        val topHud = onNodeWithTag("player-hud-top").fetchSemanticsNode().boundsInRoot
        val settings = onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInRoot
        val bottomHud = onNodeWithTag("player-hud-bottom").fetchSemanticsNode().boundsInRoot
        assertTrue(settings.bottom <= bottomHud.top, "Settings on compact width should sit in top chrome above bottom pill")
        assertTrue(settings.top >= topHud.top - 4f && settings.bottom <= topHud.bottom + 4f)
    }

    @Test
    fun fullscreenOpensTranslucentSideDrawerWithoutLeavingFullscreen() = openPlayer(1300, 900, fullscreen = true) {
        val video = onNodeWithTag("player-video").fetchSemanticsNode().boundsInRoot
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()

        onNodeWithContentDescription("Settings").performClick()
        waitForIdle()
        val drawer = onNodeWithTag("player-hud-drawer").fetchSemanticsNode().boundsInRoot
        assertTrue(ui.platform.windowMode.fullscreen.value, "opening drawer must stay in fullscreen")
        assertTrue(drawer.left >= video.left + video.width / 2f, "drawer left ${drawer.left} should sit on the right half without covering video center")
        onNodeWithText("Quality").assertExists()

        onNodeWithTag("hud-drawer-tab-subtitles").performClick()
        waitForIdle()
        onNodeWithText("English").assertExists()

        onNodeWithTag("hud-drawer-tab-chapters").performClick()
        waitForIdle()
        onNodeWithText("Intro").assertExists()
        onNodeWithText("Wrap Up").assertExists()

        onNodeWithTag("hud-drawer-tab-queue").performClick()
        waitForIdle()
        onNodeWithText("Clear played").assertExists()

        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        assertTrue(ui.platform.windowMode.fullscreen.value, "closing drawer must stay in fullscreen")

        // Opening via chapter pill opens Chapters tab directly, and Escape closes drawer without exiting fullscreen
        onNodeWithTag("hud-chapter-pill").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertExists()
        onNodeWithText("Intro").assertExists()

        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        assertTrue(ui.platform.windowMode.fullscreen.value, "Escape should close drawer before leaving fullscreen")
    }

    @Test
    fun theaterModeUsesOverlayDrawerAndRestoresSidePanelWhenTurnedOff() = openPlayer(1300, 900) {
        onNodeWithTag("player-panel").assertExists()
        onNodeWithContentDescription("Settings").performClick()
        waitForIdle()
        onNodeWithText("Theater").performClick()
        waitForIdle()

        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithContentDescription("Show panel").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertExists()

        onNodeWithTag("hud-drawer-tab-options").performClick()
        waitForIdle()
        onAllNodesWithText("Theater").let { nodes ->
            assertTrue(nodes.fetchSemanticsNodes().isNotEmpty())
            nodes[0].performClick()
        }
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        onNodeWithTag("player-panel").assertExists()
    }

    @Test
    fun seekFramePreviewStillRendersAboveFloatingHudCapsule() = openPlayer(1300, 900, withFrames = true) {
        val seekNode = onNodeWithContentDescription("Seek bar").fetchSemanticsNode()
        val seekBounds = seekNode.boundsInRoot
        val bufferedX = seekBounds.width * 0.2f
        onNodeWithContentDescription("Seek bar").performMouseInput {
            moveTo(Offset(bufferedX, seekBounds.height / 2f))
        }
        waitUntil { runCatching { onNodeWithTag("seek-frame").assertExists() }.isSuccess }
        val frame = onNodeWithTag("seek-frame-image", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(frame.bottom <= seekBounds.top, "frame preview bottom ${frame.bottom} should float above seek bar top ${seekBounds.top}")
        assertTrue(frame.height > 40f, "frame preview should not be clipped by bottom HUD capsule")
    }
}
