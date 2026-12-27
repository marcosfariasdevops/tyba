package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestWindowMode
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FloatingPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals

/** mpv has one render context per handle, so the player must keep one VideoSurface alive across fullscreen toggles. */
@OptIn(ExperimentalTestApi::class)
class VideoSurfaceIdentityTest : UiTest() {
    private class CountingPlatform : PlayerPlatform {
        override val engine = FakeEngine()
        override val levels = VideoDim()
        var enters = 0
        var disposals = 0
        var active = 0
        var maxActive = 0

        @Composable override fun VideoSurface(modifier: Modifier) {
            DisposableEffect(Unit) {
                enters++
                active++
                maxActive = maxOf(maxActive, active)
                onDispose {
                    disposals++
                    active--
                }
            }
            Box(modifier)
        }
        override val windowMode = TestWindowMode()
        override val screenshots = Screenshots { null }
    }

    @Test fun fullscreenToggleKeepsTheSameSurface() = runComposeUiTest {
        val graph = testGraph()
        val platform = CountingPlatform()
        val ui = PlayerUi(graph.watchTogether, PlayerController(graph, platform.engine, CoroutineScope(UnconfinedTestDispatcher())), platform, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
        setContent {
            TestHost(graph, player = ui) {
                val player = remember { ui }
                DisposableEffect(Unit) {
                    player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                    onDispose {}
                }
                ExpandedPlayer(player, titleBar = true, together = WatchControls.None)
            }
        }
        waitForIdle()
        assertEquals(1, platform.enters)
        repeat(3) {
            platform.windowMode.setFullscreen(true)
            waitForIdle()
            platform.engine.seekTo(5_000)
            platform.windowMode.setFullscreen(false)
            waitForIdle()
        }
        assertEquals(1, platform.enters)
        assertEquals(0, platform.disposals)
        assertEquals(1, platform.maxActive)
    }

    // why: the mini-player waited for video stats before drawing the surface, but mpv has no video stats without a surface, so it showed the thumbnail forever
    @Test fun miniPlayerDrawsTheVideoBeforeStatsArrive() = runComposeUiTest {
        val graph = testGraph()
        val platform = CountingPlatform()
        val ui = PlayerUi(graph.watchTogether, PlayerController(graph, platform.engine, CoroutineScope(UnconfinedTestDispatcher())), platform, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
        setContent {
            TestHost(graph, player = ui) {
                val player = remember { ui }
                DisposableEffect(Unit) {
                    player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                    onDispose {}
                }
                FloatingPlayer(player, MiniPlayerAnchor.BOTTOM_RIGHT, {}, Modifier)
            }
        }
        waitForIdle()
        assertEquals(null, platform.engine.state.value.stats.height)
        assertEquals(1, platform.enters)
    }
}
