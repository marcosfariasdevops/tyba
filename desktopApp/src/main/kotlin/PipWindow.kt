package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import java.awt.Dimension
import java.awt.GraphicsEnvironment

private const val PIP_SCREEN_WIDTH_SHARE = 0.2f
private const val PIP_SCREEN_HEIGHT_SHARE = 0.25f

private class Bounds(val placement: WindowPlacement, val position: WindowPosition, val size: DpSize)

/**
 * Whether scripts/dev/hot.sh runs the app on a seeded library. Its rows stay as they are, off the network, and the window can shrink to a
 * phone's width, so a screenshot covers the compact layout too.
 */
internal val fixtureRun: Boolean = System.getenv("TYBA_FIXTURE") == "1"

/** Shrinks the window to a corner player while [pip] is on, and puts it back where it was after. */
@Composable
fun FrameWindowScope.PipGeometry(pip: Boolean, state: WindowState, platform: PlayerPlatform) {
    val saved = remember { arrayOfNulls<Bounds>(1) }
    DisposableEffect(pip) {
        if (pip) {
            saved[0] = Bounds(state.placement, state.position, state.size)
            // WHY: lower the minimum first, AWT clamps a smaller size to it
            window.minimumSize = Dimension(240, 135)
            val stats = platform.engine.state.value.stats
            val ratio = ((stats.width ?: 16).toFloat() / (stats.height ?: 9)).coerceIn(0.5f, 2.4f)
            // WHY: AWT's bounds are in the same scaled units Compose's dp map to on desktop
            val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            var w = (screen.width * PIP_SCREEN_WIDTH_SHARE).coerceAtLeast(240f)
            var h = w / ratio
            val maxH = (screen.height * PIP_SCREEN_HEIGHT_SHARE).coerceAtLeast(135f)
            if (h > maxH) {
                h = maxH
                w = h * ratio
            }
            state.placement = WindowPlacement.Floating
            state.size = DpSize(w.dp, h.dp)
            state.position = WindowPosition((screen.x + screen.width - w - 24).dp, (screen.y + screen.height - h - 24).dp)
        } else {
            saved[0]?.let {
                state.placement = WindowPlacement.Floating
                state.size = it.size
                state.position = it.position
                state.placement = it.placement
            }
            saved[0] = null
            window.minimumSize = if (fixtureRun) Dimension(360, 480) else Dimension(640, 480)
        }
        onDispose { }
    }
}
