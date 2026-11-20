package io.gitlab.marcosfariasdev.tyba.player

import android.app.PictureInPictureParams
import android.content.ContentValues
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Rational
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.gitlab.marcosfariasdev.tyba.core.player.EngineState
import io.gitlab.marcosfariasdev.tyba.core.player.screenshotName
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.player.Screenshots
import io.gitlab.marcosfariasdev.tyba.ui.player.WindowMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

class AndroidPlayerPlatform private constructor(private val context: Context) : PlayerPlatform {
    val media3 = Media3Engine(context)
    override val engine = media3

    private val androidWindow = AndroidWindowMode()
    override val windowMode: WindowMode = androidWindow

    private var surface: SurfaceView? = null

    init {
        media3.connect(context)
    }

    @Composable
    override fun VideoSurface(modifier: Modifier) {
        val stats = engine.state.collectAsState().value.stats
        val w = stats.width
        val h = stats.height
        Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { SurfaceView(it).also { v -> media3.exo.setVideoSurfaceView(v); surface = v } },
                modifier = if (w != null && h != null) Modifier.aspectRatio(w.toFloat() / h) else Modifier.fillMaxSize(),
                onRelease = { v -> media3.exo.clearVideoSurfaceView(v); if (surface === v) surface = null },
            )
        }
    }

    fun attach(activity: ComponentActivity) = androidWindow.attach(activity)

    override val screenshots = Screenshots { saveFrame() }

    private suspend fun saveFrame(): String? {
        val v = surface ?: return null
        if (v.width == 0 || v.height == 0) return null
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val ok = suspendCancellableCoroutine { k ->
            PixelCopy.request(v, bmp, { k.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
        }
        if (!ok) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val name = screenshotName(System.currentTimeMillis())
                val png = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                if (Build.VERSION.SDK_INT >= 29) {
                    val r = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/tyba")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
                    r.openOutputStream(uri)!!.use { it.write(png) }
                    r.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                    "Pictures/tyba/$name"
                } else {
                    // shortcut: pre-Android-10 screenshots stay in app storage, add WRITE_EXTERNAL_STORAGE if users ask
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "tyba").apply { mkdirs() }
                    File(dir, name).also { it.writeBytes(png) }.path
                }
            }.getOrNull()
        }
    }

    private inner class AndroidWindowMode : WindowMode {
        private val _fullscreen = MutableStateFlow(false)
        override val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()
        private val _inPip = MutableStateFlow(false)
        override val inPictureInPicture: StateFlow<Boolean> = _inPip.asStateFlow()
        private var activity = WeakReference<ComponentActivity>(null)

        private fun videoPlaying(s: EngineState) = s.playing && s.stats.height != null && !(media3.exo.trackSelectionParameters.disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_VIDEO))

        private fun pipParams(s: EngineState): PictureInPictureParams {
            val w = s.stats.width ?: 16
            val h = s.stats.height ?: 9
            val ratio = Rational(w, h).toFloat().coerceIn(1f / 2.39f, 2.39f)
            val b = PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(videoPlaying(s))
            return b.build()
        }

        fun attach(activity: ComponentActivity) {
            this.activity = WeakReference(activity)
            activity.addOnPictureInPictureModeChangedListener { _inPip.value = it.isInPictureInPictureMode }
            if (Build.VERSION.SDK_INT < 31) {
                activity.addOnUserLeaveHintListener {
                    val s = engine.state.value
                    if (videoPlaying(s)) activity.enterPictureInPictureMode(pipParams(s))
                }
            }
            CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
                engine.state.collect { s ->
                    if (Build.VERSION.SDK_INT >= 31) this@AndroidWindowMode.activity.get()?.setPictureInPictureParams(pipParams(s))
                }
            }
        }

        override fun enterPictureInPicture() {
            activity.get()?.enterPictureInPictureMode(pipParams(engine.state.value))
        }

        override fun setFullscreen(on: Boolean) {
            _fullscreen.value = on
            val a = activity.get() ?: return
            a.requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val c = WindowCompat.getInsetsController(a.window, a.window.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        @Volatile private var instance: AndroidPlayerPlatform? = null
        fun get(context: Context): AndroidPlayerPlatform =
            instance ?: synchronized(this) {
                instance ?: AndroidPlayerPlatform(context.applicationContext).also { instance = it }
            }
    }
}
