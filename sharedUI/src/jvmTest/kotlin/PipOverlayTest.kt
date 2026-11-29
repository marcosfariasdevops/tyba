package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PipOverlay
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.player.VideoDim
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PipOverlayTest {
    private class Platform : PlayerPlatform {
        override val engine = FakeEngine()
        override val levels = VideoDim()
        var surfaces = 0

        @Composable override fun VideoSurface(modifier: Modifier) {
            DisposableEffect(Unit) {
                surfaces++
                onDispose { surfaces-- }
            }
            Box(modifier)
        }
        override val windowMode = TestWindowMode()
        override val screenshots = Screenshots { null }
    }

    private fun play(platform: Platform, library: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library) = PlayerUi(library, PlayerController(library, platform.engine, CoroutineScope(UnconfinedTestDispatcher())), platform, DownloadManager(library, FakeDownloadHost(manifestsOn = true)))

    @Test fun overlayShowsOneSurfaceAndLeavesPip() = runComposeUiTest {
        val library = testLibrary()
        val platform = Platform()
        val ui = play(platform, library)
        platform.windowMode.enterPictureInPicture()
        assertTrue(platform.windowMode.inPictureInPicture.value)
        setContent {
            TestHost(library) {
                val p = remember { ui }
                CompositionLocalProvider(io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi provides p) { PipOverlay(p, null) }
            }
        }
        waitForIdle()
        assertEquals(1, platform.surfaces)
        onNodeWithContentDescription("Back to the app").performClick()
        waitForIdle()
        assertFalse(platform.windowMode.inPictureInPicture.value)
    }

    @Test fun overlayTogglesPlayback() = runComposeUiTest {
        val library = testLibrary()
        val platform = Platform()
        val ui = play(platform, library)
        setContent {
            TestHost(library) {
                val p = remember { ui }
                PipOverlay(p, null)
            }
        }
        waitForIdle()
        val before = platform.engine.state.value.playing
        onNodeWithContentDescription(if (before) "Pause" else "Play").performClick()
        waitForIdle()
        assertEquals(!before, platform.engine.state.value.playing)
    }
}
