package io.gitlab.marcosfariasdev.tyba.desktop.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.freeScreenshotName
import io.gitlab.marcosfariasdev.tyba.sharedui.player.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.player.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.player.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.player.WindowMode
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.PageActions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image
import java.io.File

/** The desktop's player: mpv over [network], its own connections through [proxy] (the loopback bridge) while it is set. */
class DesktopPlayerPlatform(
    scope: CoroutineScope,
    io: CoroutineDispatcher = Dispatchers.IO,
    window: () -> WindowState?,
    network: AppNetwork,
    proxy: () -> String?,
) : PlayerPlatform {
    val mpv = MpvEngine(scope, network, proxy)
    override val engine: PlayerEngine get() = mpv

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        val rendered = mpv.state.collectAsState().value.rendered
        Box(modifier.background(Color.Black)) {
            MpvVideo(mpv.renderer, Modifier.fillMaxSize())
            // why: the renderer keeps drawing the previous item's last frame until mpv decodes the new item's first
            if (!rendered) Box(Modifier.matchParentSize().background(Color.Black))
        }
    }

    override val windowMode: WindowMode = DesktopWindowMode(window)

    private val mpvFrames = MpvFrames(
        mpv::dumpCache,
        LibMpvPreviewDecoder(),
        File(System.getProperty("java.io.tmpdir"), "tyba-seek-${ProcessHandle.current().pid()}"),
        // why: one clip, one frame file and one preview mpv, so grabs run one at a time
        io.limitedParallelism(1),
    )

    init {
        // why: the hidden mpv starts when the first video opens, off the main thread, so the first hover gets its frame within ~200 ms
        scope.launch {
            mpv.state.first { it.loaded }
            mpvFrames.warm()
        }
    }

    override val frames = FrameGrabber<ImageBitmap> { ms -> mpvFrames.grab(ms)?.let { runCatching { Image.makeFromEncoded(it).toComposeImageBitmap() }.getOrNull() } }

    // why: mpv draws into the app's window and the desktop has no portable screen brightness, so the drag can only dim the video
    override val levels: Levels = VideoDim()

    override val pageActions: PageActions = DesktopPageActions()

    override val screenshots = Screenshots {
        // shortcut: assumes ~/Pictures; a localized XDG_PICTURES_DIR is not read, upgrade if users ask
        val dir = File(System.getProperty("user.home"), "Pictures/tyba").apply { mkdirs() }
        val file = File(dir, freeScreenshotName(System.currentTimeMillis()) { File(dir, it).exists() })
        if (mpv.screenshot(file)) file.absolutePath else null
    }
}

private class DesktopWindowMode(private val window: () -> WindowState?) : WindowMode {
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

    // WHY: Main.kt moves and resizes the window on this flag; mpv draws into one surface, so PiP is the main window, not a second one
    private val _inPictureInPicture = MutableStateFlow(false)
    override val inPictureInPicture: StateFlow<Boolean> = _inPictureInPicture
    override fun enterPictureInPicture() {
        if (_fullscreen.value) setFullscreen(false)
        _inPictureInPicture.value = true
    }
    override fun exitPictureInPicture() {
        _inPictureInPicture.value = false
    }
}
