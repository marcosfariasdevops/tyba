package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.Ad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.FakeAd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAdBreaks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val WAIT = 10_000L

/** #1864: the ad over a video in fullscreen, where it sits and what its service hears of it. */
@OptIn(ExperimentalTestApi::class)
class VideoAdTest : UiTest() {
    private lateinit var ui: PlayerUi
    private val opened = mutableListOf<String>()
    private val keyboard = KeyboardMode()

    private fun open(ad: Ad, width: Int = 1280, height: Int = 720, fullscreen: Boolean = true, closesAfter: Duration = ZERO, goesAfter: Duration = 5.minutes, block: ComposeUiTest.() -> Unit) = runComposeUiTest(width, height) {
        val source = FakeBuiltInSources("@own").apply {
            ads = object : AdSource {
                override fun inChannel(creatorId: String): Flow<Ad?> = flowOf(null)

                override fun inVideo(itemId: String): Flow<VideoAdBreaks?> = flowOf(VideoAdBreaks(listOf(VideoAd(ad, closesAfter, goesAfter)), ZERO, 5.minutes))
            }
        }
        val graph = testGraph(builtInSources = listOf(source))
        val uri = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        setContent {
            keyboard.Capture()
            CompositionLocalProvider(LocalUriHandler provides uri) {
                PlayerTestHost(graph, desktop = true) { base ->
                    ui = base
                    DisposableEffect(base) {
                        base.controller.open(PlayItem("@own", "clip", ContentType.VIDEO, "Clip", "https://x/clip"))
                        engine(playing = true)
                        base.platform.windowMode.setFullscreen(fullscreen)
                        base.expanded = true
                        onDispose {}
                    }
                    ExpandedPlayer(base, titleBar = false, together = WatchControls.None)
                }
            }
        }
        waitForIdle()
        block()
    }

    private fun engine(playing: Boolean) = (ui.platform.engine as FakeEngine).state.update { it.copy(playing = playing, positionMillis = 90_000, durationMillis = 600_000) }

    private fun ComposeUiTest.awaitAd() = waitUntilAtLeastOneExists(hasTestTag("video-ad"), WAIT)

    // why: a tap hides controls that are still up from the start, and a paused video has them up either way
    private fun ComposeUiTest.controlsByTouch() {
        engine(playing = false)
        onNodeWithTag("player-video").performTouchInput { click(center) }
        waitUntilAtLeastOneExists(hasTestTag("player-hud-center-transport"), WAIT)
    }

    private fun ComposeUiTest.menu(row: String) {
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("video-ad"))).performClick()
        onNodeWithText(row).performClick()
        waitForIdle()
    }

    @Test fun itIsSeenOnceAndCloses() {
        val ad = FakeAd()
        open(ad) {
            awaitAd()
            onNodeWithText("Paper Press").assertExists()
            onNodeWithText("Shown by Telegram").assertExists()
            waitForIdle()
            assertEquals(listOf("seen"), ad.told)
            onNodeWithContentDescription("Close ad").performClick()
            waitUntilDoesNotExist(hasTestTag("video-ad"), WAIT)
        }
    }

    @Test fun itSaysWhenItCanBeClosed() = open(FakeAd(), closesAfter = 5.minutes) {
        awaitAd()
        onNodeWithContentDescription("This ad can be closed in 300 s").assertExists()
        onNodeWithContentDescription("Close ad").assertDoesNotExist()
    }

    @Test fun onlyAFullscreenVideoHasOne() = open(FakeAd(), fullscreen = false) {
        assertEquals(0, onAllNodesWithTag("video-ad").fetchSemanticsNodes().size)
        ui.platform.windowMode.setFullscreen(true)
        awaitAd()
        ui.platform.windowMode.setFullscreen(false)
        waitUntilDoesNotExist(hasTestTag("video-ad"), WAIT)
    }

    @Test fun aPausedVideoKeepsItClearOfTheControls() = open(FakeAd()) {
        awaitAd()
        engine(playing = false)
        waitUntilAtLeastOneExists(hasTestTag("player-hud-bottom"), WAIT)
        waitForIdle()
        val ad = onNodeWithTag("video-ad").fetchSemanticsNode().boundsInRoot
        val bar = onNodeWithTag("hud-time-current", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(ad.bottom < bar.top, "$ad is over $bar")
        assertEquals(24f, ad.left)
    }

    @Test fun onAPhoneOnItsSideItLeavesTheTransportFree() = open(FakeAd(), width = 844, height = 390) {
        awaitAd()
        controlsByTouch()
        waitForIdle()
        val ad = onNodeWithTag("video-ad").fetchSemanticsNode().boundsInRoot
        val transport = onNodeWithTag("player-hud-center-transport").fetchSemanticsNode().boundsInRoot
        assertTrue(ad.right < transport.left, "$ad is over $transport")
        onNodeWithText("Shown by Telegram").assertDoesNotExist()
    }

    @Test fun onANarrowPhoneOnItsSideItStillLeavesTheTransportFree() = open(FakeAd(text = "Small books about the sea, posted weekly. ".repeat(6)), width = 732, height = 360) {
        awaitAd()
        controlsByTouch()
        waitForIdle()
        val ad = bounds("video-ad")
        assertTrue(ad.right < bounds("player-hud-center-transport").left)
        assertTrue(bounds("ad-open").bottom < bounds("hud-time-current").top)
    }

    @Test fun onAnUprightPhoneItSitsOverTheBar() = open(FakeAd(), width = 390, height = 740) {
        awaitAd()
        engine(playing = false)
        waitUntilAtLeastOneExists(hasTestTag("player-hud-bottom"), WAIT)
        waitForIdle()
        assertTrue(bounds("video-ad").bottom <= bounds("player-hud-bottom").top)
    }

    @Test fun lockedControlsLeaveNothingOfItToPress() = open(FakeAd(), width = 390, height = 740) {
        awaitAd()
        onNodeWithTag("player-video").performTouchInput { click(topCenter + Offset(0f, 200f)) }
        waitUntilAtLeastOneExists(hasContentDescription("Lock controls"), WAIT)
        onNodeWithContentDescription("Lock controls").performClick()
        waitForIdle()
        onNodeWithText("Paper Press").assertExists()
        onNodeWithTag("ad-open").assertDoesNotExist()
        onNodeWithContentDescription("Close ad").assertDoesNotExist()
    }

    @Test fun unlockIsNotOverItsWords() = open(FakeAd(), width = 700, height = 900) {
        awaitAd()
        onNodeWithTag("player-video").performTouchInput { click(topCenter + Offset(0f, 200f)) }
        waitUntilAtLeastOneExists(hasContentDescription("Lock controls"), WAIT)
        onNodeWithContentDescription("Lock controls").performClick()
        waitUntilAtLeastOneExists(hasTestTag("hud-unlock"), WAIT)
        val unlock = bounds("hud-unlock")
        assertTrue(bounds("video-ad").bottom <= unlock.top, "$unlock is over ${bounds("video-ad")}")
    }

    @Test fun anUprightPhoneNamesWhoShowsIt() = open(FakeAd(), width = 360, height = 740) {
        awaitAd()
        onNodeWithText("Shown by Telegram").assertExists()
    }

    @Test fun itStaysWhileThePersonReadsOfIt() = open(FakeAd(), goesAfter = 2.seconds) {
        awaitAd()
        menu("About this ad")
        // why: the times are real here, and this is past the end of the ad
        Thread.sleep(3_000)
        waitForIdle()
        onNodeWithText("Close").performClick()
        waitUntilDoesNotExist(hasTestTag("video-ad"), WAIT)
    }

    @Test fun thePlayerHasTheKeysAgainOnceItCloses() = open(FakeAd()) {
        awaitAd()
        keyboard.use()
        onNodeWithContentDescription("Close ad").requestFocus()
        onNodeWithContentDescription("Close ad").performKeyInput { pressKey(Key.Enter) }
        waitUntilDoesNotExist(hasTestTag("video-ad"), WAIT)
        waitForIdle()
        onNode(isFocused()).assertExists()
    }

    private fun ComposeUiTest.bounds(tag: String) = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test fun itsButtonOpensTheChannel() {
        val ad = FakeAd(button = "")
        open(ad) {
            awaitAd()
            onNodeWithText("View channel").performClick()
            waitForIdle()
            assertEquals(listOf("https://t.me/paperpress"), opened)
            assertEquals(listOf("seen", "opened"), ad.told)
        }
    }

    @Test fun aLinkThatLeadsAwayAsksFirst() {
        val ad = FakeAd(button = "", url = "https://press.example.com/sea", ownPage = false)
        open(ad) {
            awaitAd()
            onNodeWithTag("ad-open").performClick()
            waitUntilAtLeastOneExists(hasText("press.example.com", substring = true), WAIT)
            assertEquals(emptyList(), opened)
            assertEquals(listOf("seen"), ad.told)
        }
    }

    @Test fun itsMenuTellsOfItAndReportsIt() {
        val ad = FakeAd(about = listOf("Paid by Paper Press Ltd"))
        open(ad) {
            awaitAd()
            menu("About this ad")
            onNodeWithText("Paid by Paper Press Ltd").assertExists()
            onNodeWithText("Close").performClick()
            menu("Report ad")
            onNodeWithText("Scam").performClick()
            waitUntilDoesNotExist(hasTestTag("video-ad"), WAIT)
            assertEquals(listOf("seen", "report", "report Scam"), ad.told)
            assertEquals(0, onAllNodesWithText("Scam").fetchSemanticsNodes().size)
        }
    }
}
