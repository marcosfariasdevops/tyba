package io.gitlab.marcosfariasdev.tyba.player

import android.app.PictureInPictureParams
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Rational
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.gitlab.marcosfariasdev.tyba.book.AndroidBookReadAloud
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.screenshotName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookReadAloud
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PICTURE_WIDTH
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.levelToSteps
import io.gitlab.marcosfariasdev.tyba.sharedui.core.stepsToLevel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

private const val PICTURE_QUALITY = 85

class AndroidPlayerPlatform internal constructor(
    private val context: Context,
    network: AppNetwork,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PlayerPlatform {
    val media3 = Media3Engine(context, network)
    override val engine = media3
    internal val speech by lazy { AndroidBookReadAloud(context) }
    override val bookReadAloud: BookReadAloud get() = speech

    /** Keeps what the app says outside itself (the media session, the lock screen, the read-aloud notification) to what [gate] lets it name; [playing] is what the player has on. */
    internal fun follow(gate: ContentGate, playing: NowPlaying?) {
        media3.follow(gate, playing)
        speech.follow(gate)
    }

    private val androidWindow = AndroidWindowMode()
    override val windowMode: WindowMode = androidWindow

    private var surface: TextureView? = null

    // why: one retriever and one cache reader, so grabs run one at a time
    override val frames: FrameGrabber<ImageBitmap> = Media3Frames(context, media3, ioDispatcher.limitedParallelism(1))

    init {
        media3.connect(context)
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        val state = engine.state.collectAsStateWithLifecycle().value
        val cues = media3.cues.collectAsStateWithLifecycle().value
        val appearance = media3.subtitleAppearance.collectAsStateWithLifecycle().value
        val stats = state.stats
        val w = stats.width
        val h = stats.height
        val viewModifier = when (state.videoScaleMode) {
            VideoScaleMode.FIT -> if (w != null && h != null) Modifier.aspectRatio(w.toFloat() / h) else Modifier.fillMaxSize()

            VideoScaleMode.CROP -> if (w != null && h != null) {
                Modifier.layout { measurable, constraints ->
                    val maxW = constraints.maxWidth
                    val maxH = constraints.maxHeight
                    if (maxW == Constraints.Infinity || maxH == Constraints.Infinity || maxW == 0 || maxH == 0) {
                        val p = measurable.measure(constraints)
                        layout(p.width, p.height) { p.place(0, 0) }
                    } else {
                        val videoRatio = w.toFloat() / h
                        val boxRatio = maxW.toFloat() / maxH
                        val targetW = if (videoRatio > boxRatio) (maxH * videoRatio).roundToInt() else maxW
                        val targetH = if (videoRatio > boxRatio) maxH else (maxW / videoRatio).roundToInt()
                        val p = measurable.measure(Constraints.fixed(targetW, targetH))
                        layout(maxW, maxH) { p.place((maxW - targetW) / 2, (maxH - targetH) / 2) }
                    }
                }
            } else {
                Modifier.fillMaxSize()
            }

            VideoScaleMode.STRETCH -> Modifier.fillMaxSize()
        }
        Box(modifier.background(Color.Black).clipToBounds(), contentAlignment = Alignment.Center) {
            // why: a SurfaceView's picture is a separate window layer that can keep its old bounds when fullscreen rotates and moves the view (#75); a TextureView draws in the view tree, so the video always fills the view's current bounds
            AndroidView(
                factory = {
                    TextureView(it).also { v ->
                        media3.exo.setVideoTextureView(v)
                        surface = v
                    }
                },
                modifier = viewModifier,
                onRelease = { v ->
                    media3.exo.clearVideoTextureView(v)
                    if (surface === v) surface = null
                },
            )
            // why: the TextureView keeps the previous item's last frame until the new item draws its first
            if (!state.rendered) Box(Modifier.matchParentSize().background(Color.Black))
            if (state.selectedSubtitle != null && cues.isNotEmpty()) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                        .background(Color.Black.copy(alpha = appearance.backgroundAlpha), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    BasicText(
                        text = cues.joinToString("\n"),
                        style = TextStyle(
                            color = Color.White,
                            fontSize = (16f * appearance.scale).sp,
                            lineHeight = (22f * appearance.scale).sp,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
        }
    }

    fun attach(activity: ComponentActivity) = androidWindow.attach(activity)

    override val levels: Levels = AndroidLevels()

    private inner class AndroidLevels : Levels {
        private val audio = context.getSystemService(AudioManager::class.java)
        private val resolver = context.contentResolver

        // why: held in memory only, so an app-only brightness lasts the session and the next video starts at it
        private var session: Float? = null

        override val offersSystem = true

        private fun mayWrite() = Settings.System.canWrite(context)

        private fun screenBrightness() = stepsToLevel(Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, BRIGHTNESS_MAX / 2), BRIGHTNESS_MAX)

        private fun window(level: Float) {
            val w = androidWindow.activity.get()?.window ?: return
            w.attributes = w.attributes.apply { screenBrightness = level }
        }

        override fun brightness(system: Boolean): Float = session ?: screenBrightness()

        override fun setBrightness(level: Float, system: Boolean) {
            session = level
            if (system && mayWrite()) {
                Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, levelToSteps(level, BRIGHTNESS_MAX))
                window(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
            } else {
                window(level.coerceAtLeast(MIN_WINDOW_BRIGHTNESS))
            }
        }

        override fun playerShown(shown: Boolean, system: Boolean) {
            val s = session
            window(if (shown && s != null && !(system && mayWrite())) s.coerceAtLeast(MIN_WINDOW_BRIGHTNESS) else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        }

        override fun systemVolume(): Float = stepsToLevel(audio.getStreamVolume(AudioManager.STREAM_MUSIC), audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))

        override fun setSystemVolume(level: Float) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, levelToSteps(level, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0)
        }

        override fun requestSystemBrightness(): Boolean {
            if (mayWrite()) return true
            val _ = runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, ("package:" + context.packageName).toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return false
        }
    }

    override val screenshots = object : Screenshots {
        override suspend fun save(): String? = saveFrame()

        override suspend fun picture(): ByteArray? {
            val frame = withContext(Dispatchers.Main) {
                surface?.takeIf { it.isAvailable && it.width > 0 && it.height > 0 }?.let { v ->
                    val width = v.width.coerceAtMost(PICTURE_WIDTH)
                    v.getBitmap(width, (v.height.toLong() * width / v.width).toInt().coerceAtLeast(1))
                }
            } ?: return null
            return withContext(ioDispatcher) { ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.JPEG, PICTURE_QUALITY, it) }.toByteArray() }
        }
    }

    override val pageActions: PageActions = AndroidPageActions(context, ioDispatcher)

    private suspend fun saveFrame(): String? {
        val bmp = withContext(Dispatchers.Main) { surface?.takeIf { it.isAvailable && it.width > 0 && it.height > 0 }?.bitmap } ?: return null
        return withContext(ioDispatcher) {
            runCatching {
                val now = System.currentTimeMillis()
                val name = screenshotName(now)
                val png = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                val r = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/tyba")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
                checkNotNull(r.openOutputStream(uri)) { "no output stream for $uri" }.use { it.write(png) }
                r.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                "Pictures/tyba/$name"
            }.getOrNull()
        }
    }

    private inner class AndroidWindowMode : WindowMode {
        private val _fullscreen = MutableStateFlow(false)
        override val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()
        private val _inPictureInPicture = MutableStateFlow(false)
        override val inPictureInPicture: StateFlow<Boolean> = _inPictureInPicture.asStateFlow()
        var activity = WeakReference<ComponentActivity>(null)
            private set

        private fun videoPlaying(s: EngineState) = s.playing && s.stats.height != null && !(media3.exo.trackSelectionParameters.disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_VIDEO))

        private fun pipParams(s: EngineState): PictureInPictureParams {
            val w = s.stats.width ?: 16
            val h = s.stats.height ?: 9
            val ratio = Rational(w, h).toFloat().coerceIn(1f / 2.39f, 2.39f)
            val b = PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            activity.get()?.window?.decorView?.let { v -> b.setSourceRectHint(Rect().also { v.getGlobalVisibleRect(it) }) }
            if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(videoPlaying(s))
            return b.build()
        }

        fun attach(activity: ComponentActivity) {
            this.activity = WeakReference(activity)
            activity.addOnPictureInPictureModeChangedListener { _inPictureInPicture.value = it.isInPictureInPictureMode }
            if (Build.VERSION.SDK_INT < 31) {
                activity.addOnUserLeaveHintListener {
                    val s = engine.state.value
                    if (videoPlaying(s)) activity.enterPictureInPictureMode(pipParams(s))
                }
            } else {
                activity.lifecycleScope.launch {
                    activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        engine.state.collect { s ->
                            activity.setPictureInPictureParams(pipParams(s))
                        }
                    }
                }
            }
        }

        override fun enterPictureInPicture() {
            activity.get()?.enterPictureInPictureMode(pipParams(engine.state.value))
        }

        override fun setImmersive(on: Boolean) {
            val a = activity.get() ?: return
            val c = WindowCompat.getInsetsController(a.window, a.window.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        }

        // why: the player's fullscreen and the reader both ask for an orientation; the activity gets the one [requestedOrientation] picks from both
        private var readerOrientation: ReaderOrientation? = null

        private fun applyOrientation() {
            activity.get()?.requestedOrientation = requestedOrientation(_fullscreen.value, readerOrientation)
        }

        override fun setReaderOrientation(orientation: ReaderOrientation?) {
            readerOrientation = orientation
            applyOrientation()
        }

        override fun setFullscreen(on: Boolean) {
            _fullscreen.value = on
            val a = activity.get() ?: return
            applyOrientation()
            val c = WindowCompat.getInsetsController(a.window, a.window.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        private const val BRIGHTNESS_MAX = 255

        // why: a window brightness of 0 turns some screens fully off
        private const val MIN_WINDOW_BRIGHTNESS = 0.01f
    }
}
