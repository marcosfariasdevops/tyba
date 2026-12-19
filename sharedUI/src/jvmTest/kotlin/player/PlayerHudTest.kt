package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatEndsAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatRemainingTime
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
        block: ComposeUiTest.() -> Unit,
    ) = runComposeUiTest(widthDp, heightDp) {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { base ->
                val hostUi = if (withFrames) {
                    PlayerUi(graph.watchTogether, base.controller, PreviewPlatform(base.platform), base.downloads)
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
                ExpandedPlayer(hostUi, titleBar = false, together = WatchControls.None)
            }
        }
        waitForIdle()
        block()
    }

    @Test
    fun formatRemainingTimeAndEndsAtFormatCorrectly() {
        assertEquals("-8:30", formatRemainingTime(90_000L, 600_000L))
        assertEquals("-0:00", formatRemainingTime(600_000L, 600_000L))
        assertEquals("-0:00", formatRemainingTime(700_000L, 600_000L))
        assertEquals("-0:00", formatRemainingTime(10_000L, null))
        assertEquals("-1:05:00", formatRemainingTime(300_000L, 4_200_000L))

        // 12:00:00 UTC + 10 min remaining at 1x -> 12:10; at 2x -> 12:05
        val noonUtc = 12L * 3_600_000L
        assertEquals("12:10", formatEndsAt(0L, 600_000L, 1f, nowWallClockMillis = noonUtc, offsetMillis = 0))
        assertEquals("12:05", formatEndsAt(0L, 600_000L, 2f, nowWallClockMillis = noonUtc, offsetMillis = 0))
        assertNull(formatEndsAt(0L, null, 1f, nowWallClockMillis = noonUtc, offsetMillis = 0))
    }

    @Test
    fun edgeToEdgeScrimsSpanVideoAndFlankSeekBarWithTimestamps() = openPlayer(1300, 900) {
        val video = onNodeWithTag("player-video").fetchSemanticsNode().boundsInRoot
        val topHud = onNodeWithTag("player-hud-top").fetchSemanticsNode().boundsInRoot
        val bottomHud = onNodeWithTag("player-hud-bottom").fetchSemanticsNode().boundsInRoot

        assertEquals(video.left, topHud.left, 1f)
        assertEquals(video.right, topHud.right, 1f)
        assertEquals(video.left, bottomHud.left, 1f)
        assertEquals(video.right, bottomHud.right, 1f)

        val current = onNodeWithTag("hud-time-current").fetchSemanticsNode().boundsInRoot
        val seek = onNodeWithContentDescription("Seek bar").fetchSemanticsNode().boundsInRoot
        val end = onNodeWithTag("hud-time-end").fetchSemanticsNode().boundsInRoot

        onNodeWithText("1:30").assertExists()
        onNodeWithText("10:00").assertExists()
        assertTrue(current.right <= seek.left, "current time right ${current.right} should precede seek bar left ${seek.left}")
        assertTrue(seek.right <= end.left, "seek bar right ${seek.right} should precede end time left ${end.left}")
    }

    @Test
    fun clickingEndTimestampTogglesRemainingAndEndsAtTime() = openPlayer(1300, 900) {
        onNodeWithText("10:00").assertExists()
        onNodeWithTag("hud-time-end").performClick()
        waitForIdle()
        onNodeWithTag("hud-time-end").assertTextContains("-8:30", substring = true)
        onNodeWithTag("hud-time-end").assertTextContains("Ends at", substring = true)
        onNodeWithText("10:00").assertDoesNotExist()
        onNodeWithTag("hud-time-end").performClick()
        waitForIdle()
        onNodeWithText("10:00").assertExists()
    }

    @Test
    fun mediumAndExpandedBarsUseBalancedThreeZoneRowAndAspectCycle() = openPlayer(1300, 900) {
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
        onNodeWithTag("hud-skip-back").assertExists()
        onNodeWithTag("hud-skip-forward").assertExists()
        onNodeWithTag("hud-chapter-pill").assertExists().assertTextEquals("Deep Dive")

        onNodeWithTag("hud-aspect-ratio").performClick()
        waitForIdle()
        assertEquals(VideoScaleMode.CROP, ui.platform.engine.state.value.videoScaleMode)
        onNodeWithTag("hud-feedback").assertExists().assertTextEquals("Fill")
    }

    @Test
    fun compactWidthUsesCenterTransportWithQuickSkipsAndTopBarPickers() = openPlayer(400, 800) {
        onNodeWithTag("player-hud-center-transport").assertExists()
        onNodeWithTag("hud-skip-back").assertExists()
        onNodeWithTag("hud-skip-forward").assertExists()
        onNodeWithTag("hud-zone-center").assertDoesNotExist()
        val topHud = onNodeWithTag("player-hud-top").fetchSemanticsNode().boundsInRoot
        val settings = onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInRoot
        val bottomHud = onNodeWithTag("player-hud-bottom").fetchSemanticsNode().boundsInRoot
        assertTrue(settings.bottom <= bottomHud.top, "Settings on compact width should sit in top bar above bottom bar")
        assertTrue(settings.top >= topHud.top - 4f && settings.bottom <= topHud.bottom + 4f)
    }

    @Test
    fun fullscreenOpensAdaptiveM3SideSheetWithExpressiveControlsWithoutLeavingFullscreen() = openPlayer(1300, 900, fullscreen = true) {
        val video = onNodeWithTag("player-video").fetchSemanticsNode().boundsInRoot
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()

        onNodeWithContentDescription("Settings").performClick()
        waitForIdle()
        val drawer = onNodeWithTag("player-hud-drawer").fetchSemanticsNode().boundsInRoot
        assertTrue(ui.platform.windowMode.fullscreen.value, "opening side sheet must stay in fullscreen")
        assertTrue(drawer.left >= video.left + video.width / 2f, "side sheet left ${drawer.left} should sit on the right half without covering video center")
        onNodeWithText("Quality").assertExists()

        // Expressive Speed drill-in
        onNodeWithText("Speed").performClick()
        waitForIdle()
        onNodeWithTag("speed-slider").assertExists()
        onNodeWithTag("speed-chip-2×").performClick()
        waitForIdle()
        assertEquals(2f, ui.platform.engine.state.value.speed)
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()

        // Volume boost drill-in
        onNodeWithText("Volume boost").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("boost-chip-150").performClick()
        waitForIdle()
        waitUntil { ui.platform.engine.state.value.volumeBoost == 1.5f }
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()

        // A-B loop drill-in
        onNodeWithText("A–B loop").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("ab-set-a").performClick()
        waitForIdle()
        ui.platform.engine.seekTo(180_000L)
        waitForIdle()
        onNodeWithTag("ab-set-b").performClick()
        waitForIdle()
        assertEquals(AbLoop(90_000L, 180_000L), ui.controller.abLoop.value)
        onNodeWithTag("hud-ab-loop").assertExists()
        onNodeWithTag("ab-clear").performClick()
        waitForIdle()
        assertEquals(AbLoop(), ui.controller.abLoop.value)

        // Subtitles tab + tuning
        onNodeWithTag("hud-drawer-tab-subtitles").performClick()
        waitForIdle()
        onNodeWithText("English").assertExists()
        onNodeWithTag("sub-scale-150").performScrollTo().performClick()
        onNodeWithTag("sub-bg-100").performScrollTo().performClick()
        onNodeWithTag("sub-delay-plus").performScrollTo().performClick()
        waitForIdle()
        assertEquals(250L, ui.platform.engine.state.value.subtitleDelayMillis)

        onNodeWithTag("hud-drawer-tab-chapters").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Intro").assertExists()
        onNodeWithText("Wrap Up").assertExists()

        onNodeWithTag("hud-drawer-tab-queue").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Clear played").assertExists()

        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        assertTrue(ui.platform.windowMode.fullscreen.value, "closing side sheet must stay in fullscreen")

        // Opening via chapter pill opens Chapters tab directly, and Escape closes sheet before exiting fullscreen
        onNodeWithTag("hud-chapter-pill").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertExists()
        onNodeWithText("Intro").assertExists()

        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        assertTrue(ui.platform.windowMode.fullscreen.value, "Escape should close side sheet before leaving fullscreen")
    }

    @Test
    fun compactFullscreenOpensModalBottomSheetWithConnectedTabs() = openPlayer(400, 800, fullscreen = true) {
        onNodeWithContentDescription("Settings").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertExists()
        onNodeWithTag("hud-drawer-tab-subtitles").assertExists()
        onNodeWithTag("hud-drawer-tab-chapters").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Intro").assertExists()
    }

    @Test
    fun lockControlsHidesHudAndShowsUnlockButton() = openPlayer(1300, 900, fullscreen = true) {
        onNodeWithTag("hud-lock").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-top").assertDoesNotExist()
        onNodeWithTag("player-hud-bottom").assertDoesNotExist()
        onNodeWithTag("hud-unlock").assertExists().performClick()
        waitForIdle()
        onNodeWithTag("player-hud-top").assertExists()
        onNodeWithTag("player-hud-bottom").assertExists()
    }

    @Test
    fun theaterModeUsesOverlayPanelAndRestoresSidePanelWhenTurnedOff() = openPlayer(1300, 900) {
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
    fun seekFramePreviewStillRendersAboveBottomScrim() = openPlayer(1300, 900, withFrames = true) {
        val seekNode = onNodeWithContentDescription("Seek bar").fetchSemanticsNode()
        val seekBounds = seekNode.boundsInRoot
        val bufferedX = seekBounds.width * 0.2f
        onNodeWithContentDescription("Seek bar").performMouseInput {
            moveTo(Offset(bufferedX, seekBounds.height / 2f))
        }
        waitUntil { runCatching { onNodeWithTag("seek-frame").assertExists() }.isSuccess }
        val frame = onNodeWithTag("seek-frame-image", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(frame.bottom <= seekBounds.top, "frame preview bottom ${frame.bottom} should float above seek bar top ${seekBounds.top}")
        assertTrue(frame.height > 40f, "frame preview should not be clipped by bottom scrim")
    }
}
