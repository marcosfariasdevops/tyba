package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** mpv has one render context per handle, so the player must keep one VideoSurface alive across fullscreen toggles. */
@OptIn(ExperimentalTestApi::class)
class VideoSurfaceIdentityTest {
    private class CountingPlatform : PlayerPlatform {
        override val engine = FakeEngine()
        var enters = 0
        var disposals = 0
        var active = 0
        var maxActive = 0
        @Composable override fun VideoSurface(modifier: Modifier) {
            DisposableEffect(Unit) {
                enters++; active++; maxActive = maxOf(maxActive, active)
                onDispose { disposals++; active-- }
            }
            Box(modifier)
        }
        private val _fullscreen = MutableStateFlow(false)
        override val fullscreen: StateFlow<Boolean> = _fullscreen
        override fun setFullscreen(on: Boolean) { _fullscreen.value = on }
        override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false)
        override suspend fun screenshot(): String? = null
    }

    @Test fun fullscreenToggleKeepsTheSameSurface() = runComposeUiTest {
        val library = testLibrary()
        val platform = CountingPlatform()
        val ui = PlayerUi(library, PlayerController(library, platform.engine, CoroutineScope(Dispatchers.Unconfined)), platform, DownloadManager(library, FakeHost()))
        setContent {
            TestHost(library) {
                val player = remember { ui }
                androidx.compose.runtime.CompositionLocalProvider(LocalPlayerUi provides player) {
                    LaunchedEffect(Unit) { player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u")) }
                    ExpandedPlayer(player, titleBar = true)
                }
            }
        }
        waitForIdle()
        assertEquals(1, platform.enters)
        repeat(3) {
            platform.setFullscreen(true); waitForIdle()
            platform.engine.seekTo(5_000)
            platform.setFullscreen(false); waitForIdle()
        }
        assertEquals(1, platform.enters)
        assertEquals(0, platform.disposals)
        assertEquals(1, platform.maxActive)
    }

    // why: the mini-player waited for video stats before drawing the surface, but mpv has no video stats without a surface, so it showed the thumbnail forever
    @Test fun miniPlayerDrawsTheVideoBeforeStatsArrive() = runComposeUiTest {
        val library = testLibrary()
        val platform = CountingPlatform()
        val ui = PlayerUi(library, PlayerController(library, platform.engine, CoroutineScope(Dispatchers.Unconfined)), platform, DownloadManager(library, FakeHost()))
        setContent {
            TestHost(library) {
                val player = remember { ui }
                androidx.compose.runtime.CompositionLocalProvider(LocalPlayerUi provides player) {
                    LaunchedEffect(Unit) { player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u")) }
                    FloatingPlayer(player, Modifier)
                }
            }
        }
        waitForIdle()
        assertEquals(null, platform.engine.state.value.stats.height)
        assertEquals(1, platform.enters)
    }
}
