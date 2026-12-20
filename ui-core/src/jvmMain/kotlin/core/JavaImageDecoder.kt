package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.traneptora.jxlatte.JXLDecoder
import com.traneptora.jxlatte.JXLOptions
import com.traneptora.jxlatte.bundle.ImageHeader
import com.traneptora.jxlatte.color.ColorFlags
import com.traneptora.jxlatte.color.ColorManagement
import com.traneptora.jxlatte.io.Bitreader
import com.traneptora.jxlatte.io.Demuxer
import com.traneptora.jxlatte.io.Loggers
import com.traneptora.jxlatte.io.PushbackInputStream
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.glavo.avif.AvifImageReader
import org.glavo.avif.AvifImageReaderFactory
import org.glavo.avif.AvifPixelFormat
import org.glavo.avif.av1.Av1DecoderConfig
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.io.ByteArrayInputStream
import java.io.PrintWriter
import java.io.Writer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.function.Supplier

/**
 * Decodes AVIF (javif) and JPEG XL (jxlatte), which Skia cannot, in pure Java at the image's own size (docs/reader.md). One decode runs at a time:
 * a 1500x2200 JPEG XL page holds up to 250 MB of heap while it decodes, against the desktop's 768 MB cap.
 */
class JavaImageDecoder(private val source: ImageSource, private val format: ImageFormat) : Decoder {
    override suspend fun decode(): DecodeResult = oneAtATime.withPermit {
        val bytes = source.source().use { it.readByteArray() }
        val bitmap = if (format == ImageFormat.AVIF) decodeAvif(bytes) else decodeJxl(bytes)
        DecodeResult(bitmap.asImage(), isSampled = false)
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? = when (val format = result.source.source().imageFormat()) {
            ImageFormat.AVIF, ImageFormat.JXL -> JavaImageDecoder(result.source, format)
            else -> null
        }
    }
}

private val oneAtATime = Semaphore(1)

internal suspend fun decodeDescrambledJavaImage(bytes: ByteArray, format: ImageFormat, spec: PageDescramble): Bitmap = oneAtATime.withPermit {
    if (format == ImageFormat.AVIF) decodeAvif(bytes, spec) else decodeJxl(bytes, spec)
}

private val boundedAvif = AvifImageReaderFactory.DEFAULT
    .withAv1DecoderConfig(Av1DecoderConfig.DEFAULT.withFrameSizeLimit(MAX_DESCRAMBLE_PIXELS))

/** The first frame of an AVIF image. */
fun decodeAvif(bytes: ByteArray, spec: PageDescramble? = null): Bitmap = openAvif(bytes, spec).use { reader ->
    if (spec != null) {
        val info = reader.info()
        spec.validateSource(info.width(), info.height())
    }
    val frame = checkNotNull(reader.readFrame()) { "the AVIF image has no frame" }
    spec?.validateSource(frame.width(), frame.height())
    val argb = if (frame.pixelFormat() == AvifPixelFormat.ARGB_8888) {
        frame.intPixels()
    } else {
        // why: 10 and 12 bit images come as 16 bits a channel (A, R, G, B from the top); the top 8 bits of each make the 8 bit pixel
        frame.longPixels().let { wide -> IntArray(wide.size) { i -> narrow(wide[i]) } }
    }
    argbBitmap(frame.width(), frame.height(), argb, premultiplied = false)
}

private fun openAvif(bytes: ByteArray, spec: PageDescramble?): AvifImageReader = if (spec == null) AvifImageReader.open(bytes) else boundedAvif.open(bytes)

/** A JPEG XL image in sRGB at 8 bits, converted as jxlatte's own PNG writer does; one with an ICC profile keeps its values. */
fun decodeJxl(bytes: ByteArray, spec: PageDescramble? = null): Bitmap {
    if (spec != null) {
        val header = jxlHeader(bytes)
        require(boundedDimensions(header.size.width, header.size.height)) { "JPEG XL source exceeds the descramble dimension or pixel limit" }
        spec.validateSource(header.orientedSize.width, header.orientedSize.height)
    }
    // why: more threads did not decode a page faster (875 ms on one, 1087 ms on ten) and would take the CPU from the reader
    val options = JXLOptions().apply { threads = 1 }
    val decoded = JXLDecoder(ByteArrayInputStream(bytes), options).use { decoder ->
        decoder.decode()
    }
    spec?.validateSource(decoded.width, decoded.height)
    val image = if (decoded.hasICCProfile()) decoded else decoded.transform(ColorManagement.PRI_SRGB, ColorManagement.WP_D65, ColorFlags.TF_SRGB, JXLOptions.PEAK_DETECT_AUTO)
    val colors = image.colorChannelCount
    val buffers = image.getBuffer(false)
    val channels = (0 until colors) + listOfNotNull(image.alphaIndex.takeIf { it >= 0 }?.let { colors + it })
    val planes = channels.map { c ->
        val buffer = buffers[c]
        if (buffer.isInt && image.getTaggedBitDepth(c) != EIGHT_BITS) buffer.castToFloat(image.getTaggedBitDepth(c))
        buffer.castToIntWithMax(MAX_8_BIT)
        buffer.clamp(MAX_8_BIT)
        buffer.intBuffer
    }
    val width = image.width
    val (r, g, b) = if (colors == 1) Triple(planes[0], planes[0], planes[0]) else Triple(planes[0], planes[1], planes[2])
    val alpha = planes.getOrNull(colors)
    val argb = IntArray(width * image.height) { i ->
        val y = i / width
        val x = i % width
        ((alpha?.get(y)?.get(x) ?: MAX_8_BIT) shl 24) or (r[y][x] shl 16) or (g[y][x] shl 8) or b[y][x]
    }
    return argbBitmap(width, image.height, argb, premultiplied = image.isAlphaPremultiplied)
}

private fun jxlHeader(bytes: ByteArray): ImageHeader {
    val options = JXLOptions()
    val demuxer = Demuxer(ByteArrayInputStream(bytes))
    try {
        val bitreader = Bitreader(PushbackInputStream(Supplier { demuxer.supplyExceptionally() }))
        val loggers = Loggers(options, PrintWriter(Writer.nullWriter()))
        bitreader.showBits(16)
        return ImageHeader.read(loggers, bitreader, demuxer.getLevel())
    } finally {
        demuxer.close()
    }
}

/** A Skia bitmap of [argb] pixels (alpha in the top byte), premultiplied as Skia draws them. */
fun argbBitmap(width: Int, height: Int, argb: IntArray, premultiplied: Boolean): Bitmap {
    val pixels = ByteBuffer.allocate(argb.size * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
    // why: a little-endian ARGB int is the bytes B, G, R, A, Skia's BGRA_8888
    argb.forEach { pixels.putInt(if (premultiplied) it else premultiply(it)) }
    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
    return Bitmap().apply {
        check(installPixels(info, pixels.array(), width * Int.SIZE_BYTES)) { "the decoded image did not fit a bitmap" }
        setImmutable()
    }
}

/** A 16 bit a channel ARGB pixel at 8 bits a channel: the top byte of each channel. */
fun narrow(argb64: Long): Int = (0 until 4).fold(0) { acc, c -> (acc shl 8) or ((argb64 ushr (56 - 16 * c)).toInt() and MAX_8_BIT) }

private fun premultiply(argb: Int): Int {
    val a = argb ushr 24
    if (a == MAX_8_BIT) return argb
    val channel = { shift: Int -> ((argb ushr shift and MAX_8_BIT) * a + MAX_8_BIT / 2) / MAX_8_BIT shl shift }
    return (a shl 24) or channel(16) or channel(8) or channel(0)
}

private const val EIGHT_BITS = 8
private const val MAX_8_BIT = 255
