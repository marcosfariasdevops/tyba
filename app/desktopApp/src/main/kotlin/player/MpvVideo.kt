package io.gitlab.marcosfariasdev.tyba.desktop.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import com.guyuuan.kmp.mpv.Mpv
import com.guyuuan.kmp.mpv.SoftwareRenderContextSupport
import com.sun.jna.Pointer
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

// why: mpv keeps one render context; freeing it (as each mpv_kmp view did on leaving) drops mpv's video chain and refetches it,
// so the context lives for the process and views only draw its frames
internal class MpvRenderer(private val mpv: Mpv) {
    private val support = mpv as? SoftwareRenderContextSupport
    private var created = false
    private val framePending = AtomicBoolean(false)
    val frameCount = mutableIntStateOf(0)
    var viewsOnScreen = 0
    private val offscreen = MpvFrame()

    // why: a file opened with no context gets no video
    fun ensureContext() {
        if (created || support == null) return
        created = support.createSoftwareRenderContext()
        if (!created) return
        support.setRenderCallback {
            if (framePending.compareAndSet(false, true)) {
                SwingUtilities.invokeLater {
                    framePending.set(false)
                    // why: mpv waits for each frame to be rendered, so with no view on screen it would stall the video
                    if (viewsOnScreen == 0) render(offscreen, 2, 2) else frameCount.intValue++
                }
            }
        }
    }

    fun render(frame: MpvFrame, width: Int, height: Int): ImageBitmap? {
        if (!created) return null
        val bitmap = frame.sized(width, height)
        val addr = bitmap.peekPixels()?.addr ?: return null
        support?.render(width, height, bitmap.rowBytes, "bgr0", Pointer(addr))
        bitmap.notifyPixelsChanged()
        return frame.image
    }

    fun release() {
        if (created) support?.freeRenderContext()
        created = false
        offscreen.close()
    }
}

internal class MpvFrame {
    private var bitmap: Bitmap? = null
    var image: ImageBitmap? = null
        private set

    // why: BGRA with opaque alpha is mpv's "bgr0" layout, so the unset fourth byte needs no fix-up pass
    fun sized(width: Int, height: Int): Bitmap {
        bitmap?.let { if (it.width == width && it.height == height) return it }
        close()
        return Bitmap().also {
            it.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE))
            bitmap = it
            image = it.asComposeImageBitmap()
        }
    }

    fun close() {
        bitmap?.close()
        bitmap = null
        image = null
    }
}

@Composable
internal fun MpvVideo(renderer: MpvRenderer, modifier: Modifier = Modifier) {
    val frame = remember { MpvFrame() }
    DisposableEffect(renderer) {
        renderer.viewsOnScreen++
        onDispose {
            renderer.viewsOnScreen--
            frame.close()
        }
    }
    Canvas(modifier) {
        renderer.frameCount.intValue
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w <= 0 || h <= 0) return@Canvas
        val image = renderer.render(frame, w, h) ?: return@Canvas
        drawImage(image, dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
    }
}
