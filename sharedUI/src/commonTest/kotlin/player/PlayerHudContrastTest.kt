package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastRatio
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertTrue

/** docs/player.md: the controls are readable over any picture, so over a white one, the worst for white text. */
@OptIn(ExperimentalTestApi::class)
class PlayerHudContrastTest : UiTest() {
    private class White(private val base: PlayerPlatform) : PlayerPlatform by base {
        @Composable override fun VideoSurface(modifier: Modifier) = Box(modifier.background(Color.White))
    }

    private fun ComposeUiTest.player() {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { base ->
                val ui = PlayerUi(graph.watchTogether, base.controller, White(base.platform), base.downloads)
                DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4"))
                    ui.platform.engine.pause()
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false, together = WatchControls.None)
            }
        }
        waitForIdle()
    }

    /** The lightest ground white is drawn on around [bounds]' left edge, where a letter or an icon never is. */
    private fun ComposeUiTest.assertReadable(name: String, bounds: Rect, ratio: Double) = assertGround(name, (bounds.left - 1f).toInt().coerceAtLeast(0), bounds.top.toInt()..bounds.bottom.toInt(), ratio)

    /** The same for a round button, just inside its left edge at the height of its icon. */
    private fun ComposeUiTest.assertButtonReadable(name: String, bounds: Rect) = bounds.center.y.toInt().let { assertGround(name, bounds.left.toInt() + 6, it - 8..it + 8, 3.0) }

    private fun ComposeUiTest.assertGround(name: String, x: Int, rows: IntRange, ratio: Double) {
        val pixels = onRoot().captureToImage().toPixelMap()
        val worst = rows.minOf { contrastRatio(Color.White, pixels[x, it]) }
        assertTrue(worst >= ratio, "$name is at $worst:1 over a white picture, expected $ratio:1")
    }

    private fun ComposeUiTest.tag(name: String) = onNodeWithTag(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.label(name: String) = onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot

    @Test fun onAWideWindowTheBarsHoldUpOverAWhitePicture() = runComposeUiTest(1280, 800) {
        player()
        assertReadable("the time", tag("hud-time-current"), 4.5)
        assertReadable("the seek bar", label("Seek bar"), 4.5)
        assertButtonReadable("the back arrow", label("Back"))
    }

    @Test fun onAPhoneTheBarsHoldUpOverAWhitePicture() = runComposeUiTest(390, 844) {
        player()
        assertReadable("the time", tag("hud-time-current"), 4.5)
        assertReadable("the seek bar", label("Seek bar"), 4.5)
        assertButtonReadable("the options", label("Options"))
    }
}
