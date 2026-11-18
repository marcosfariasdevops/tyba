package io.gitlab.marcosfariasdev.tyba.desktop.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.guyuuan.kmp.mpv.MpvComposeView
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

// why: the old view's render context is freed and mpv's video chain torn down a moment after the new view appears
private val REVIVE_DELAY = 300.milliseconds

class DesktopPlayerPlatform(scope: CoroutineScope, private val window: () -> WindowState?) : PlayerPlatform {
    val mpv = MpvEngine(scope)
    override val engine: PlayerEngine get() = mpv

    private var surfaces = 0
    private var generation by mutableIntStateOf(0)

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        // why: mpv has one render context. The mini-player's view can appear before the player's view frees it, and is then left without one;
        // a view that goes away while another is shown makes that one start over and create a fresh context
        DisposableEffect(Unit) {
            surfaces++
            onDispose { if (--surfaces > 0) generation++ }
        }
        Box(modifier.background(Color.Black)) {
            key(generation) {
                MpvComposeView(Modifier.fillMaxSize(), player = mpv.player) {}
                // why: freeing the context tears mpv's video chain down, and mpv does not rebuild it for the new one
                LaunchedEffect(Unit) {
                    delay(REVIVE_DELAY)
                    withContext(Dispatchers.IO) { mpv.reviveVideo() }
                }
            }
        }
    }

    private val _fullscreen = MutableStateFlow(false)
    override val fullscreen: StateFlow<Boolean> = _fullscreen
    private var placementBeforeFullscreen = WindowPlacement.Floating
    override fun setFullscreen(on: Boolean) {
        window()?.let { w ->
            if (on && w.placement != WindowPlacement.Fullscreen) placementBeforeFullscreen = w.placement
            w.placement = if (on) WindowPlacement.Fullscreen else placementBeforeFullscreen
        }
        _fullscreen.value = on
    }

    override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false)

    override suspend fun screenshot(): String? {
        // shortcut: assumes ~/Pictures; a localized XDG_PICTURES_DIR is not read, upgrade if users ask
        val dir = File(System.getProperty("user.home"), "Pictures/tyba").apply { mkdirs() }
        val file = File(dir, "tyba-${SimpleDateFormat("yyyyMMdd-HHmmss").format(Date())}.png")
        return if (mpv.screenshot(file)) file.absolutePath else null
    }
}
