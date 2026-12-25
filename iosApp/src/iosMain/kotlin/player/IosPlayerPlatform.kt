package io.gitlab.marcosfariasdev.tyba.ios.player

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.AppMpvRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.BackgroundVideo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.CachedFrames
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.RoutedMpvEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.correctionCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.correctionName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.correctionShader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.mpvOptions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory

/** What libmpv starts with on iOS: the shared rules, and iOS's sound and picture. */
private fun iosOptions(): Map<String, String> {
    val simulator = "SIMULATOR_UDID" in NSProcessInfo.processInfo.environment
    return mpvOptions() + mapOf(
        "vo" to "libmpv",
        // why: the simulator has no video decoder of its own
        "hwdec" to if (simulator) "no" else "videotoolbox",
        // why: OpenGL ES on iOS takes no 10-bit frames from the decoder (mpv #7846), which can hand them over in 8 bits
        "hwdec-image-format" to "nv12",
        "ao" to "audiounit",
        // why: without it the sound mixes with other apps', and iOS sends no interruptions and shows no lock-screen controls
        "audio-exclusive" to "yes",
    )
}

/** iOS's half of the player UI, over libmpv inside the app. */
internal class IosPlayerPlatform(
    scope: CoroutineScope,
    network: AppNetwork,
    proxies: LoopbackProxies,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PlayerPlatform {
    private val mpv = LibMpv(::iosOptions)

    /** libmpv as [engine] reaches it. */
    val port = BackgroundVideo(mpv)
    private val pictures = PictureFrames { mpv.screen?.view }
    private var away = false

    private val routed = RoutedMpvEngine(scope, port, AppMpvRoute(network, proxies, ::obstacle))
    override val engine: PlayerEngine get() = routed

    // why: one clip and one hidden mpv, and one correction in force, so what runs here runs in order
    private val files = ioDispatcher.limitedParallelism(1)
    private val cached = CachedFrames(routed::dumpCache, HiddenMpv(), NSTemporaryDirectory().toPath() / "seek" / "clip.mkv", files)
    override val frames: FrameGrabber<ImageBitmap> = FrameGrabber { millis -> cached.grab(millis)?.image()?.toComposeImageBitmap() }

    init {
        // why: the hidden mpv takes a moment to start, which the first drag of the seek bar would wait for
        scope.launch {
            routed.state.first { it.rendered }
            cached.warm()
        }
    }

    /** How many frames reached the screen. */
    val drawn: Int get() = mpv.screen?.drawn ?: 0

    // why: starting makes a GL context, which iOS ends the app for in the background
    private fun obstacle(): String? = if (away && !mpv.started) "The player starts only while the app is open" else mpv.obstacle

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        // why: libmpv starts with the first load, which may come after this is on the screen
        val loaded by remember { engine.state.map { it.loaded }.distinctUntilChanged() }.collectAsState(engine.state.value.loaded)
        LaunchedEffect(loaded) { pictures.place() }
        // why: a filter of Compose would hide the picture, which is a view under a hole in the canvas, so mpv corrects it
        val matrix = LocalAccessibility.current.mediaMatrix
        LaunchedEffect(loaded, matrix) { if (loaded) correct(matrix) }
        UIKitView(
            factory = pictures::open,
            modifier = modifier.background(Color.Black),
            onRelease = pictures::leave,
            // why: the shared controls take the touches
            properties = UIKitInteropProperties(isInteractive = false, isNativeAccessibilityEnabled = false),
        )
    }

    private suspend fun correct(matrix: FloatArray?) = withContext(files) {
        val shader = matrix?.let { NSTemporaryDirectory().toPath() / correctionName(it) }
        if (shader != null) FileSystem.SYSTEM.write(shader) { writeUtf8(correctionShader(matrix)) }
        mpv.command(correctionCommand(shader?.toString()))
    }

    /** The app left the screen: the picture stops before iOS looks, the sound goes on. */
    fun away() {
        away = true
        if (!mpv.started) return
        mpv.screen?.hide()
        port.away()
    }

    fun back() {
        away = false
        if (!mpv.started) return
        port.back()
        mpv.screen?.show()
    }

    /** Opens the sound output again after iOS took it. */
    fun reopenSound() {
        if (mpv.started) mpv.command("ao-reload")
    }

    override val windowMode: WindowMode = OneWindow()

    override val screenshots: Screenshots = PhotoScreenshots(frame = mpv::picture)

    override val levels: Levels = VideoDim()
}

/** The one window an iPhone app has: the player's fullscreen is only its own layout, and mpv's picture cannot go to picture-in-picture. */
private class OneWindow : WindowMode {
    private val _fullscreen = MutableStateFlow(false)
    override val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()

    override fun setFullscreen(on: Boolean) {
        _fullscreen.value = on
    }

    override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    override fun enterPictureInPicture() = Unit
}
