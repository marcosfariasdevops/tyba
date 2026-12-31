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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.MpvCorrection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.RoutedMpvEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.VideoPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.mpvOptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.openGlEsOptions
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
import okio.Path.Companion.toPath
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory

/** The decoder for a picture that is drawn at [place]. */
private fun decoder(place: VideoPlace): String = when {
    // why: the simulator has no video decoder of its own
    "SIMULATOR_UDID" in NSProcessInfo.processInfo.environment -> "no"

    // why: the processor draws there, and it cannot reach the decoder's own memory
    place == VideoPlace.FLOATING -> "videotoolbox-copy"

    else -> "videotoolbox"
}

/** What libmpv starts with on iOS: the shared rules, and iOS's sound and picture. */
private fun iosOptions(): Map<String, String> = mpvOptions() + openGlEsOptions() + mapOf(
    "vo" to "libmpv",
    "hwdec" to decoder(VideoPlace.APP),
    // why: OpenGL ES on iOS takes no 10-bit frames from the decoder (mpv #7846), which can hand them over in 8 bits
    "hwdec-image-format" to "nv12",
    "ao" to "audiounit",
    // why: without it the sound mixes with other apps', and iOS sends no interruptions and shows no lock-screen controls
    "audio-exclusive" to "yes",
)

/** iOS's half of the player UI, over libmpv inside the app. */
internal class IosPlayerPlatform(
    scope: CoroutineScope,
    network: AppNetwork,
    proxies: LoopbackProxies,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PlayerPlatform {
    private val mpv = LibMpv(::iosOptions)

    /** libmpv as [engine] reaches it. */
    val port = BackgroundVideo(mpv, ::move)
    private val pictures = PictureFrames { if (mpv.screen == null) null else stage }

    /** The app's picture over the one that iOS lifts into the picture-in-picture window, which has to be on the screen for that. */
    private val stage by lazy { PictureFrame().apply { listOfNotNull(mpv.floating?.view, mpv.screen?.view).forEach(::addSubview) } }

    /** What draws for the picture-in-picture window; null until libmpv started. */
    val floating: FloatingScreen? get() = mpv.floating

    /** The picture-in-picture window; null until something says what its buttons do. */
    var window: FloatingWindow? = null
    private var away = false

    private val routed = RoutedMpvEngine(scope, port, AppMpvRoute(network, proxies, ::obstacle))
    override val engine: PlayerEngine get() = routed

    // why: one clip and one hidden mpv, and one correction in force, so what runs here runs in order
    private val files = ioDispatcher.limitedParallelism(1)
    private val folder = NSTemporaryDirectory().toPath()
    private val cached = CachedFrames(routed::dumpCache, HiddenMpv(), folder / "seek" / "clip.mkv", files)
    private val correction = MpvCorrection(port, folder, files)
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
        LaunchedEffect(loaded, matrix) { if (loaded) correction.use(matrix) }
        UIKitView(
            factory = pictures::open,
            modifier = modifier.background(Color.Black),
            onRelease = pictures::leave,
            // why: the shared controls take the touches
            properties = UIKitInteropProperties(isInteractive = false, isNativeAccessibilityEnabled = false),
        )
    }

    /** Changes what draws. One stops before the other starts, since mpv takes one renderer at a time. */
    private fun move(place: VideoPlace) {
        val (inline, floating) = (mpv.screen ?: return) to (mpv.floating ?: return)
        inline.view.hidden = place == VideoPlace.FLOATING
        inline.hide()
        floating.hide()
        mpv.set("hwdec", decoder(place))
        when (place) {
            VideoPlace.APP -> inline.show()
            VideoPlace.FLOATING -> floating.show()
            VideoPlace.NOWHERE -> Unit
        }
    }

    /** The app left the screen: the picture stops before iOS looks, unless it floats, and the sound goes on. */
    fun away() {
        away = true
        if (mpv.started) port.away()
    }

    fun back() {
        away = false
        if (mpv.started) port.back()
    }

    /** Opens the sound output again after iOS took it. */
    fun reopenSound() {
        if (mpv.started) mpv.command("ao-reload")
    }

    override val windowMode: WindowMode = OneWindow { window?.toggle() }

    override val screenshots: Screenshots = PhotoScreenshots(frame = mpv::picture)

    override val levels: Levels = VideoDim()
}

/** The one window an iPhone app has: the player's fullscreen is only its own layout. */
private class OneWindow(private val float: () -> Unit) : WindowMode {
    private val _fullscreen = MutableStateFlow(false)
    override val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()

    override fun setFullscreen(on: Boolean) {
        _fullscreen.value = on
    }

    // why: the app keeps its own screens while the picture floats; this is for a window that shrinks to the picture alone
    override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    override fun enterPictureInPicture() = float()
}
