package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OpenSubtitleGroupsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatEndsAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatRemainingTime
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class PlayerHudTest : UiTest() {
    private lateinit var ui: PlayerUi

    private class PreviewPlatform(private val base: PlayerPlatform) : PlayerPlatform by base {
        override val frames: FrameGrabber<ImageBitmap> = FrameGrabber { ImageBitmap(32, 18) }
    }

    private fun openPlayer(
        widthDp: Int,
        heightDp: Int,
        fullscreen: Boolean = false,
        withFrames: Boolean = false,
        durationMillis: Long = 600_000L,
        fontScale: Float = 1f,
        languages: String = "",
        tracks: List<Track> = listOf(Track("en", "English", "en"), Track("pt", "Portuguese", "pt")),
        openGroups: Boolean = true,
        block: ComposeUiTest.() -> Unit,
    ) = runComposeUiTest(widthDp, heightDp) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(KeptLanguagesPref, languages)
            graph.prefs.set(OpenSubtitleGroupsPref, openGroups)
        }
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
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
                                durationMillis = durationMillis,
                                bufferedMillis = 300_000L,
                                subtitleTracks = tracks,
                            )
                        }
                        if (fullscreen) hostUi.platform.windowMode.setFullscreen(true)
                        hostUi.expanded = true
                        onDispose {}
                    }
                    ExpandedPlayer(hostUi, titleBar = false, together = WatchControls.None)
                }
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

    private fun ComposeUiTest.bounds(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** Every test tag on screen in the order it is drawn, so a later one covers an earlier one. */
    private fun ComposeUiTest.drawnTags(): List<String> {
        fun walk(node: SemanticsNode): List<String> = listOfNotNull(node.config.getOrNull(SemanticsProperties.TestTag)) + node.children.flatMap(::walk)
        return walk(onRoot(useUnmergedTree = true).fetchSemanticsNode())
    }

    @Test
    fun theWaitingLogoPassesUnderTheControls() = openPlayer(1300, 900) {
        mainClock.autoAdvance = false
        (ui.platform.engine as FakeEngine).state.update { it.copy(buffering = true) }
        mainClock.advanceTimeBy(BOUNCE_AFTER_MILLIS + 500)
        val tags = drawnTags()
        assertTrue("player-bounce" in tags, "the logo should be bouncing: $tags")
        assertTrue(tags.indexOf("player-bounce") < tags.indexOf("player-hud-bottom"), "the controls should cover the logo: $tags")
    }

    @Test
    fun theBarFloatsOverTheVideoWithTheTimesAtTheEndsOfTheSeekBar() = openPlayer(1300, 900) {
        val video = bounds("player-video")
        val bar = bounds("player-hud-bottom")
        assertEquals(video.left + 12f, bar.left, 1f)
        assertEquals(video.right - 12f, bar.right, 1f)
        assertEquals(video.bottom - 12f, bar.bottom, 1f)

        val current = bounds("hud-time-current")
        val seek = onNodeWithContentDescription("Seek bar").fetchSemanticsNode().boundsInRoot
        val end = bounds("hud-time-end")
        onNodeWithText("1:30").assertExists()
        onNodeWithTag("hud-time-end").assertTextContains("-8:30", substring = true)
        assertTrue(current.right <= seek.left && seek.right <= end.left, "the seek bar at $seek should sit between the times at $current and $end")
        assertTrue(seek.bottom <= bounds("hud-play-pause").top + 1f, "the seek bar at $seek should sit over the transport")
    }

    @Test
    fun aBarOnAVeryWideVideoKeepsToTheMiddle() = openPlayer(1920, 1080, fullscreen = true) {
        val bar = bounds("player-hud-bottom")
        assertEquals(1040f, bar.width, 1f)
        assertEquals(960f, bar.center.x, 1f)
        assertEquals(1056f, bar.bottom, 1f)
    }

    @Test
    fun aPressOnTheTimeLeftShowsTheLengthAndWhenItEnds() = openPlayer(1300, 900) {
        onNodeWithTag("hud-time-end").performClick()
        waitForIdle()
        onNodeWithTag("hud-time-end").assertTextContains("10:00", substring = true)
        onNodeWithTag("hud-time-end").assertTextContains("Ends at", substring = true)
        onNodeWithTag("hud-time-end").performClick()
        waitForIdle()
        onNodeWithTag("hud-time-end").assertTextContains("-8:30", substring = true)
    }

    @Test
    fun aPhonesTimeShowsTheLengthAndAPressTheTimeLeft() = openPlayer(390, 844) {
        onNodeWithTag("hud-time-end").assertTextContains("10:00", substring = true)
        onNodeWithTag("hud-time-end").performClick()
        waitForIdle()
        onNodeWithTag("hud-time-end").assertTextContains("-8:30", substring = true)
    }

    @Test
    fun mediumAndExpandedBarsUseBalancedThreeZoneRow() = openPlayer(1300, 900) {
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

        onNodeWithTag("hud-aspect-ratio").assertDoesNotExist()
    }

    @Test
    fun fullscreenHasTheVideosScaleOnItsBar() = openPlayer(1300, 900, fullscreen = true) {
        onNodeWithTag("hud-aspect-ratio").performClick()
        waitForIdle()
        assertEquals(VideoScaleMode.CROP, ui.platform.engine.state.value.videoScaleMode)
        onNodeWithTag("hud-feedback").assertExists().assertTextEquals("Fill")
    }

    @Test
    fun theVolumeSliderComesOutUnderThePointer() = openPlayer(1300, 900) {
        onNodeWithTag("hud-volume-slider").assertDoesNotExist()
        onNodeWithTag("hud-volume").performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithTag("hud-volume-slider").assertExists()
        onAllNodesWithContentDescription("Volume").assertCountEquals(1)
    }

    /** A screen reader's cursor neither hovers nor takes the keyboard's focus. */
    @Test
    fun theVolumeIsReadAndSetWithoutThePointer() = openPlayer(1300, 900) {
        onNodeWithTag("hud-volume-slider").assertDoesNotExist()
        onNodeWithContentDescription("Volume").performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(0.25f) }
        waitForIdle()
        assertEquals(0.25f, ui.platform.engine.state.value.volume)
        assertEquals(0.25f, onNodeWithContentDescription("Volume").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current)
    }

    /** The time [text] at the end of the bar, whole and on a touch target: a cut text overflows the place it is given. */
    private fun ComposeUiTest.assertTimeIsWhole(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        onNode(hasText(text, substring = true) and hasAnyAncestor(hasTestTag("hud-time-end")), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { val _ = it(layouts) }
        val layout = layouts.single()
        assertTrue(!layout.didOverflowHeight && layout.multiParagraph.intrinsics.maxIntrinsicWidth <= layout.size.width + 1f, "'${layout.layoutInput.text}' is cut at ${layout.size}")
        val target = bounds("hud-time-end")
        assertTrue(target.width >= 47.5f && target.height >= 47.5f, "$target is under the touch target")
    }

    // why: the narrowest bar, on a video 600 dp wide
    @Test fun theNarrowestBarKeepsTheTimeLeftOfOverAnHour() = openPlayer(616, 1000, durationMillis = 36_090_000L) {
        assertEquals(576f, bounds("player-hud-bottom").width, 1f)
        assertTimeIsWhole("-10:00:00")
    }

    @Test fun textTwiceAsLargeKeepsTheTimeLeft() = openPlayer(656, 1000, durationMillis = 4_200_000L, fontScale = 2f) { assertTimeIsWhole("-1:08:30") }

    @Test fun aPhoneKeepsTheWholeTimeOfOverAnHour() = openPlayer(360, 640, durationMillis = 36_090_000L) { assertTimeIsWhole("10:01:30") }

    private fun ComposeUiTest.assertButtonsStandApart() {
        val buttons = onAllNodes(hasClickAction() and (hasAnyAncestor(hasTestTag("player-hud-top")) or hasAnyAncestor(hasTestTag("player-hud-bottom")) or hasAnyAncestor(hasTestTag("player-hud-center-transport"))))
            .fetchSemanticsNodes().map { it.touchBoundsInRoot }
        assertTrue(buttons.size > 5)
        buttons.forEach { assertTrue(it.width >= 47.5f && it.height >= 47.5f, "$it is under the touch target") }
        buttons.forEachIndexed { i, a -> buttons.drop(i + 1).forEach { b -> assertTrue(a.intersect(b).let { it.width <= 0.5f || it.height <= 0.5f }, "$a covers $b") } }
    }

    @Test fun onAPhoneNoButtonCoversAnother() = openPlayer(390, 844) { assertButtonsStandApart() }

    @Test fun onASmallPhoneNoButtonCoversAnother() = openPlayer(360, 640) { assertButtonsStandApart() }

    @Test fun onAMediumWindowNoButtonCoversAnother() = openPlayer(700, 1000) { assertButtonsStandApart() }

    @Test fun onAWideWindowNoButtonCoversAnother() = openPlayer(1280, 800) { assertButtonsStandApart() }

    @Test
    fun onAPhoneTheTitleIsUnderTheVideoOnly() = openPlayer(390, 844) {
        onAllNodes(isHeading() and hasText("Sample Video Title")).assertCountEquals(1)
    }

    @Test
    fun aPhoneHasPictureInPictureInItsOptions() = openPlayer(390, 844) {
        onNodeWithContentDescription("Picture-in-picture").assertDoesNotExist()
        onNodeWithContentDescription("Options").performClick()
        waitForIdle()
        onNodeWithText("Picture-in-picture").assertExists()
    }

    @Test
    fun compactWidthUsesCenterTransportWithQuickSkipsAndTopBarPickers() = openPlayer(400, 800) {
        onNodeWithTag("player-hud-center-transport").assertExists()
        onNodeWithTag("hud-skip-back").assertExists()
        onNodeWithTag("hud-skip-forward").assertExists()
        onNodeWithTag("hud-zone-center").assertDoesNotExist()
        val topHud = onNodeWithTag("player-hud-top").fetchSemanticsNode().boundsInRoot
        val settings = onNodeWithContentDescription("Options").fetchSemanticsNode().boundsInRoot
        val bottomHud = onNodeWithTag("player-hud-bottom").fetchSemanticsNode().boundsInRoot
        assertTrue(settings.bottom <= bottomHud.top, "Options on compact width should sit in top bar above bottom bar")
        assertTrue(settings.top >= topHud.top - 4f && settings.bottom <= topHud.bottom + 4f)
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.pressText(text: String) {
        onNodeWithText(text).performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.back() {
        onNode(hasContentDescription("Back") and hasAnyAncestor(hasTestTag("player-hud-drawer"))).performClick()
        waitForIdle()
    }

    @Test
    fun theOptionsFloatOverTheBarInFullscreen() = openPlayer(1300, 900, fullscreen = true) {
        press("hud-picker-options")
        val panel = bounds("player-hud-drawer")
        assertTrue(ui.platform.windowMode.fullscreen.value, "opening a panel must stay in fullscreen")
        assertTrue(panel.left >= 650f, "the panel at $panel should leave the middle of the picture free")
        assertTrue(panel.bottom <= bounds("player-hud-bottom").top, "the panel at $panel should end over the bar")
        listOf("Picture", "Sound", "Playback").forEach { onNode(isHeading() and hasText(it)).assertExists() }
        onNodeWithText("Quality").assertExists()

        pressText("Volume boost")
        press("boost-chip-150")
        waitUntil { ui.platform.engine.state.value.volumeBoost == 1.5f }
        back()

        pressText("A–B loop")
        press("ab-set-a")
        ui.platform.engine.seekTo(180_000L)
        waitForIdle()
        press("ab-set-b")
        assertEquals(AbLoop(90_000L, 180_000L), ui.controller.abLoop.value)
        onNodeWithTag("hud-ab-loop").assertExists()
        press("ab-clear")
        assertEquals(AbLoop(), ui.controller.abLoop.value)

        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        assertTrue(ui.platform.windowMode.fullscreen.value, "closing a panel must stay in fullscreen")
    }

    @Test
    fun theSpeedHasAPanelOfItsOwn() = openPlayer(1300, 900) {
        press("hud-picker-speed")
        onNodeWithTag("speed-slider").assertExists()
        press("speed-chip-2×")
        assertEquals(2f, ui.platform.engine.state.value.speed)
        press("hud-picker-speed")
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
    }

    @Test
    fun theSubtitlesStyleIsAPageOfTheirPanel() = openPlayer(1300, 900) {
        press("hud-picker-tracks")
        onNodeWithText("English").assertExists()
        press("hud-subtitle-style")
        onNodeWithTag("sub-preview").assertExists()
        press("sub-delay-plus")
        assertEquals(250L, ui.platform.engine.state.value.subtitleDelayMillis)
        press("sub-delay-reset")
        assertEquals(0L, ui.platform.engine.state.value.subtitleDelayMillis)
        onNodeWithTag("sub-bg").performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(1f) }
        waitUntil { onNodeWithTag("sub-bg").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current == 1f }
        back()
        onNodeWithText("English").performClick()
        waitForIdle()
        assertEquals("en", ui.platform.engine.state.value.selectedSubtitle)
    }

    @Test
    fun theListsPanelSwapsTheChaptersAndTheQueueAndEscapeClosesItFirst() = openPlayer(1300, 900, fullscreen = true) {
        press("hud-chapter-pill")
        onNodeWithText("Intro").assertExists()
        onNodeWithText("Wrap Up").assertExists()
        press("hud-drawer-tab-queue")
        onNodeWithText("Clear played").assertExists()

        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        assertTrue(ui.platform.windowMode.fullscreen.value, "Escape should close the panel before it leaves fullscreen")
    }

    @Test
    fun aPhonesPanelIsASheet() = openPlayer(400, 800, fullscreen = true) {
        press("hud-picker-options")
        onNodeWithTag("player-hud-drawer").assertExists()
        // why: a phone's controls have no button for the speed
        pressText("Speed")
        onNodeWithTag("speed-slider").assertExists()
    }

    @Test
    fun aPhoneOnItsSideHasItsTransportOverThePicture() = openPlayer(844, 390, fullscreen = true) {
        onNodeWithTag("player-video").performTouchInput { click(Offset(20f, 200f)) }
        // why: the video waits this long for a second tap, and only then is the first one done
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        val play = bounds("hud-play-pause")
        assertEquals(422f, play.center.x, 2f)
        assertTrue(play.bottom < bounds("player-hud-bottom").top, "Play at $play should be over the picture")
        onNodeWithTag("hud-zone-center").assertDoesNotExist()
        onNodeWithTag("hud-volume").assertDoesNotExist()
        onNodeWithTag("hud-picker-tracks").performTouchInput { click() }
        waitForIdle()
        val panel = bounds("player-hud-drawer")
        assertTrue(panel.top >= 0f && panel.bottom <= 390f, "the panel at $panel should fit the window")
    }

    /** The engine loads: a phone on its side then has the transport in the bar, as the picture's middle has the spinner. */
    @Test
    fun aPhoneOnItsSideKeepsItsTransportWhileTheVideoLoads() = openPlayer(844, 390, fullscreen = true) {
        onNodeWithTag("player-video").performTouchInput { click(Offset(20f, 200f)) }
        mainClock.advanceTimeBy(1_000)
        (ui.platform.engine as FakeEngine).state.update { it.copy(buffering = true) }
        waitForIdle()
        onNodeWithTag("player-hud-center-transport").assertDoesNotExist()
        onNodeWithTag("hud-zone-center").assertExists()
        onNodeWithTag("hud-next").assertExists()
    }

    @Test
    fun aTouchTabletIsNotAPhoneOnItsSide() = openPlayer(800, 1280) {
        onNodeWithTag("player-video").performTouchInput { click(Offset(20f, 200f)) }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        onNodeWithTag("hud-zone-center").assertExists()
        onNodeWithTag("hud-volume").assertExists()
        onNodeWithContentDescription("Picture-in-picture").assertExists()
        onNodeWithTag("player-hud-center-transport").assertDoesNotExist()
    }

    @Test
    fun theKeyboardSetsTheSubtitlesSizeAndTheVideoGetsItsKeysBackWhenThePanelCloses() = openPlayer(1300, 900) {
        press("hud-picker-tracks")
        press("hud-subtitle-style")
        onNodeWithTag("sub-scale").requestFocus()
        waitForIdle()
        onNodeWithTag("sub-scale").performKeyInput { pressKey(Key.DirectionRight) }
        waitUntil { onNodeWithTag("sub-scale").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current > 1.04f }
        assertEquals(90_000L, ui.platform.engine.state.value.positionMillis, "the arrow should not seek")

        onNodeWithTag("sub-scale").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("player-hud-drawer").assertDoesNotExist()
        onNodeWithTag("player-hud-bottom").performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        assertEquals(95_000L, ui.platform.engine.state.value.positionMillis, "the arrow should seek again")
    }

    @Test
    fun theTracksPanelKeepsItsListOverTheSubtitlesStyle() = openPlayer(400, 800, fullscreen = true) {
        (ui.platform.engine as FakeEngine).state.update { it.copy(audioTracks = listOf(Track("a1", null, "ja"), Track("a2", null, "en"))) }
        waitForIdle()
        press("hud-picker-tracks")
        onNodeWithText("Audio").performClick()
        waitForIdle()
        onNodeWithText("Japanese").assertExists()
        press("hud-subtitle-style")
        back()
        onNodeWithText("Japanese").assertExists()
        // the next episode has one audio, so the choice between the lists is gone
        (ui.platform.engine as FakeEngine).state.update { it.copy(audioTracks = emptyList()) }
        waitForIdle()
        onNodeWithText("Portuguese").assertExists()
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
    fun theaterHasTheListsOverTheVideoAndLeavingItBringsTheSidePanelBack() = openPlayer(1300, 900) {
        onNodeWithTag("player-panel").assertExists()
        press("hud-picker-options")
        pressText("Theater")
        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithTag("player-hud-drawer").assertExists()
        onNodeWithContentDescription("Show panel").performClick()
        waitForIdle()
        onNodeWithTag("hud-drawer-tab-queue").assertExists()
        press("hud-picker-options")
        pressText("Theater")
        onNodeWithTag("player-panel").assertExists()
        onNodeWithTag("hud-drawer-tab-queue").assertDoesNotExist()
    }

    @Test
    fun aSeekFrameStandsOverTheBarUncut() = openPlayer(1300, 900, withFrames = true) {
        val seekNode = onNodeWithContentDescription("Seek bar").fetchSemanticsNode()
        val seekBounds = seekNode.boundsInRoot
        val bufferedX = seekBounds.width * 0.2f
        onNodeWithContentDescription("Seek bar").performMouseInput {
            moveTo(Offset(bufferedX, seekBounds.height / 2f))
        }
        waitUntil { runCatching { onNodeWithTag("seek-frame").assertExists() }.isSuccess }
        val frame = onNodeWithTag("seek-frame-image", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(frame.bottom <= seekBounds.top, "frame preview bottom ${frame.bottom} should float above seek bar top ${seekBounds.top}")
        assertTrue(frame.height > 40f, "frame preview should not be clipped by the bar")
    }

    @Test fun theSubtitlesPanelHasFlagsAndTheLanguagesReadFirst() = openPlayer(1300, 900, languages = "pt") {
        press("hud-picker-tracks")
        waitUntil { onAllNodesWithText("Your languages").fetchSemanticsNodes().isNotEmpty() }
        val portuguese = onNodeWithText("Portuguese").fetchSemanticsNode().boundsInRoot
        val others = onNodeWithText("Other languages").fetchSemanticsNode().boundsInRoot
        val english = onNodeWithText("English").fetchSemanticsNode().boundsInRoot
        assertTrue(portuguese.bottom <= others.top + 1f && others.bottom <= english.top + 1f, "Portuguese at $portuguese, the others from $others, English at $english")
        val flag = onNode(hasTestTag("language-flag-BR") and hasAnyAncestor(hasTestTag("player-hud-drawer")), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(flag.top >= portuguese.top && flag.bottom <= portuguese.bottom, "the flag at $flag should be in the row at $portuguese")
        onNodeWithTag("language-flag-US", useUnmergedTree = true).assertExists()
    }

    @Test fun theSubtitlesButtonHasTheFlagOfTheTrackInUse() = openPlayer(1300, 900) {
        onNodeWithTag("language-flag-BR", useUnmergedTree = true).assertDoesNotExist()
        ui.controller.selectSubtitle("pt")
        waitForIdle()
        onNode(hasTestTag("language-flag-BR") and hasAnyAncestor(hasTestTag("hud-picker-tracks")), useUnmergedTree = true).assertExists()
    }

    private val twoPortuguese = listOf(Track("en", null, "en"), Track("p1", null, "pt"), Track("p2", "Signs", "pt"))

    private fun ComposeUiTest.openSubtitles() {
        press("hud-picker-tracks")
        waitUntil { onAllNodesWithText("Portuguese").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aLanguageWithSeveralSubtitlesIsAGroupThatCloses() = openPlayer(1300, 900, languages = "pt", tracks = twoPortuguese) {
        openSubtitles()
        onNodeWithText("2 subtitles").assertExists()
        onNodeWithText("Subtitle 1").assertExists()
        onNodeWithText("Signs").assertExists()
        pressText("Portuguese")
        onNodeWithText("Subtitle 1").assertDoesNotExist()
    }

    @Test fun aClosedGroupSaysWhichSubtitleIsInUse() = openPlayer(1300, 900, languages = "pt", tracks = twoPortuguese, openGroups = false) {
        ui.controller.selectSubtitle("p2")
        openSubtitles()
        onNodeWithText("Subtitle 1").assertDoesNotExist()
        onNodeWithText("2 subtitles · Signs in use").assertExists()
        pressText("Portuguese")
        onNodeWithText("Subtitle 1").assertExists()
    }

    @Test fun aGroupInALanguageNotReadStartsClosed() = openPlayer(1300, 900, languages = "en", tracks = twoPortuguese) {
        openSubtitles()
        onNodeWithText("2 subtitles").assertExists()
        onNodeWithText("Subtitle 1").assertDoesNotExist()
    }
}
