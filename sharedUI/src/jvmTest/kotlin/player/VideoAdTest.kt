package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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

private const val WAIT = 10_000L

/** #1864: the ad over a video in fullscreen, where it sits and what its service hears of it. */
@OptIn(ExperimentalTestApi::class)
class VideoAdTest {
    private lateinit var ui: PlayerUi
    private val opened = mutableListOf<String>()

    private fun open(ad: Ad, width: Int = 1280, height: Int = 720, fullscreen: Boolean = true, closesAfter: Duration = ZERO, block: ComposeUiTest.() -> Unit) = runComposeUiTest(width, height) {
        val source = FakeBuiltInSources("@own").apply {
            ads = object : AdSource {
                override fun inChannel(creatorId: String): Flow<Ad?> = flowOf(null)

                override fun inVideo(itemId: String): Flow<VideoAdBreaks?> = flowOf(VideoAdBreaks(listOf(VideoAd(ad, closesAfter, 5.minutes)), ZERO, 5.minutes))
            }
        }
        val graph = testGraph(builtInSources = listOf(source))
        val uri = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        setContent {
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

    @Test fun aPausedVideoWaitsWithItAndTheControlsAreClearOfIt() = open(FakeAd()) {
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
        onNodeWithTag("player-video").performTouchInput { click(center) }
        waitUntilAtLeastOneExists(hasTestTag("player-hud-center-transport"), WAIT)
        waitForIdle()
        val ad = onNodeWithTag("video-ad").fetchSemanticsNode().boundsInRoot
        val transport = onNodeWithTag("player-hud-center-transport").fetchSemanticsNode().boundsInRoot
        assertTrue(ad.right < transport.left, "$ad is over $transport")
        onNodeWithText("Shown by Telegram").assertDoesNotExist()
    }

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
