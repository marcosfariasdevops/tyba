package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.mutableIntStateOf
import coil3.Canvas
import coil3.Image
import coil3.ImageLoader
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.getExtra
import coil3.request.Options
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.AnimationDisposalMode
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource
import org.jetbrains.skia.Image as SkImage

private val ANIMATABLE = setOf(ImageFormat.GIF, ImageFormat.ANIMATED_WEBP)

/** Decodes an animated GIF or WebP into an [AnimatedSkiaImage]; a still one is left to Coil's Skia decoder, which also samples it to the size asked for. */
class AnimatedSkiaDecoder(private val source: ImageSource, private val scope: CoroutineScope) : Decoder {
    override suspend fun decode(): DecodeResult? {
        // why: peeked, so a still image's bytes are still there for the next decoder
        val codec = Codec.makeFromData(Data.makeFromBytes(source.source().peek().readByteArray()))
        if (codec.frameCount < 2) {
            codec.close()
            return null
        }
        return DecodeResult(AnimatedSkiaImage(codec, scope), isSampled = false)
    }

    class Factory(private val scope: CoroutineScope) : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? = when {
            // why: Coil cannot draw a non-bitmap image into a bitmap for a transformation outside Android, so a cut gets Skia's first frame
            options.getExtra(StillFrame) -> null

            result.source.source().imageFormat() in ANIMATABLE -> AnimatedSkiaDecoder(result.source, scope)

            else -> null
        }
    }
}

/**
 * A GIF or WebP animation from Skia's [codec], drawn at its own size (docs/reader.md). Each draw starts the next frame's decode in [scope] and its delay;
 * the frame then swaps in and the draw that read [tick] runs again. A page that is no longer drawn starts no next frame, so its animation stops.
 * The codec and bitmaps are freed by Skiko's cleaner once the image is unreachable: Coil gives an image no point at which it is done with it.
 */
class AnimatedSkiaImage(private val codec: Codec, private val scope: CoroutineScope) : Image {
    private val frames = codec.framesInfo

    // why: frames decode in turn into this bitmap, each over the one before it as the format composes them
    private val composed = Bitmap().apply { allocPixels(codec.imageInfo.withColorType(ColorType.N32).withColorAlphaType(ColorAlphaType.PREMUL)) }
    private val lock = newLock()
    private var shown: SkImage
    private var next: SkImage? = null
    private var decoded = 0
    private var passes = 0

    @Volatile private var done = false
    private var stepping = false
    private val tick = mutableIntStateOf(0)

    init {
        codec.readPixels(composed, 0)
        // why: a copy, since the bitmap is mutable; a drawn frame stays valid while the next decodes into the bitmap
        shown = SkImage.makeFromBitmap(composed)
    }

    val frameCount: Int get() = frames.size

    override val width: Int = codec.width
    override val height: Int = codec.height

    // why: the bitmap frames decode into, the frame drawn and the one waiting to be
    override val size: Long = 3L * width * height * Int.SIZE_BYTES

    // why: each draw steps the frames, so two targets drawing one image would step it twice as fast
    override val shareable: Boolean = false

    override fun draw(canvas: Canvas) {
        // why: read in the draw phase, so a new frame redraws only this image
        tick.intValue
        val bounds = Rect.makeWH(width.toFloat(), height.toFloat())
        lock.withLock {
            next?.let {
                shown.close()
                shown = it
                next = null
            }
            canvas.drawImageRect(shown, bounds, bounds, SamplingMode.LINEAR, null, true)
        }
        val step = lock.withLock { (!done && !stepping).also { if (it) stepping = true } }
        if (step) scope.launch { step() }
    }

    private suspend fun step() {
        val started = TimeSource.Monotonic.markNow()
        val from = decoded
        if (from == frames.lastIndex && ++passes > codec.repetitionCount && codec.repetitionCount != REPEAT_FOREVER) {
            done = true
            return
        }
        val to = (from + 1) % frames.size
        // why: a frame the codec cannot decode (a cut-off file) ends the animation on the frame shown, as browsers do
        val image = runCatching {
            codec.readPixels(composed, to, priorFrame(from, to))
            SkImage.makeFromBitmap(composed)
        }.getOrElse {
            done = true
            return
        }
        delay(frameMillis(frames[from].duration) - started.elapsedNow().inWholeMilliseconds)
        lock.withLock {
            next?.close()
            next = image
        }
        decoded = to
        lock.withLock { stepping = false }
        tick.intValue++
    }

    // why: Skia composes frame [to] over [from] when the bitmap still holds [from] and [to] builds on it; otherwise it decodes what [to] needs itself
    private fun priorFrame(from: Int, to: Int): Int {
        val required = frames[to].requiredFrame
        return if (required != NO_FRAME && from in required until to && frames[from].disposalMethod != AnimationDisposalMode.RESTORE_PREVIOUS) from else NO_FRAME
    }
}

// why: browsers show a GIF frame of 0 or 10 ms for 100 ms, and animations are made to that
fun frameMillis(duration: Int): Long = if (duration <= MIN_FRAME_MILLIS) DEFAULT_FRAME_MILLIS else duration.toLong()

private const val NO_FRAME = -1
private const val REPEAT_FOREVER = -1
private const val MIN_FRAME_MILLIS = 10
private const val DEFAULT_FRAME_MILLIS = 100L
