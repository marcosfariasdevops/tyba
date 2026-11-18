package io.gitlab.marcosfariasdev.tyba.desktop.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        Box(modifier.background(Color.Black)) { MpvComposeView(Modifier.fillMaxSize(), player = mpv.player) {} }
        // why: each view owns mpv's one render context; moving between the player, the mini-player and back frees it and the video stays black
        LaunchedEffect(Unit) {
            delay(REVIVE_DELAY)
            withContext(Dispatchers.IO) { mpv.reviveVideo() }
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
