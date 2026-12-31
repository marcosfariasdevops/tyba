package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestWindowMode
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PipOverlayTest : UiTest() {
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

    private fun play(platform: Platform, graph: TestGraph) = PlayerUi(graph.watchTogether, PlayerController(graph, platform.engine, CoroutineScope(UnconfinedTestDispatcher())), platform, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))

    @Test fun overlayShowsOneSurfaceAndLeavesPip() = runComposeUiTest {
        val graph = testGraph()
        val platform = Platform()
        val ui = play(platform, graph)
        platform.windowMode.enterPictureInPicture()
        assertTrue(platform.windowMode.inPictureInPicture.value)
        setContent {
            TestHost(graph) {
                val p = remember { ui }
                PipOverlay(p, null)
            }
        }
        waitForIdle()
        assertEquals(1, platform.surfaces)
        onNodeWithContentDescription("Back to the app").performClick()
        waitForIdle()
        assertFalse(platform.windowMode.inPictureInPicture.value)
    }

    @Test fun overlayTogglesPlayback() = runComposeUiTest {
        val graph = testGraph()
        val platform = Platform()
        val ui = play(platform, graph)
        setContent {
            TestHost(graph) {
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
