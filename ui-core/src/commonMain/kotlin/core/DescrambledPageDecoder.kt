package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap
import coil3.Extras
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.getExtra
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.maxBitmapSize
import coil3.size.Scale
import coil3.size.Size
import coil3.size.pxOrElse
import io.gitlab.marcosfariasdev.tyba.extensionapi.DescrambleRect
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8
import kotlin.math.roundToInt

private val DescrambleSpec = Extras.Key<PageDescramble?>(default = null)

private const val MAX_DIMENSION = 16_384
internal const val MAX_DESCRAMBLE_PIXELS = 16_777_216L
private const val MAX_RECTS = 1_024
private const val MAX_KEY_BYTES = 64
private const val MAX_ENCODED_KEY_LENGTH = 4 + MAX_KEY_BYTES * 2
private const val MAX_ENCODED_PAGE_BYTES = 32L * 1024 * 1024

private val pageDecodePermit = Semaphore(1)

fun ImageRequest.Builder.descramblePage(spec: PageDescramble) {
    // why: rejecting before the copy keeps an over-limit tile list out of the request and Coil's extras
    val boundedKey = (spec.xorKey?.length ?: 0) <= MAX_ENCODED_KEY_LENGTH
    val boundedRects = spec.rects.size <= MAX_RECTS
    val requestSpec = when {
        !boundedKey -> PageDescramble(0, 0, xorKey = spec.xorKey)
        !boundedRects -> PageDescramble(0, 0)
        else -> spec.copy(rects = spec.rects.toList())
    }
    extras[DescrambleSpec] = requestSpec
    // why: the URL still keys the raw disk entry, while the memory cache contains reconstructed pixels
    val key = if (boundedKey && boundedRects) Json.encodeToString(PageDescramble.serializer(), requestSpec).encodeUtf8().sha256().hex() else "invalid"
    memoryCacheKeyExtra("page-descramble", key)
}

val ImageRequest.isDescrambledPage: Boolean get() = getExtra(DescrambleSpec) != null

fun PageDescramble.hasBoundedCanvas(): Boolean = boundedDimensions(width, height)

internal fun boundedDimensions(width: Int, height: Int): Boolean = width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION &&
    width.toLong() * height <= MAX_DESCRAMBLE_PIXELS

internal fun pageImageFormat(bytes: ByteArray): ImageFormat? = imageFormat(bytes.copyOf(minOf(bytes.size, FORMAT_HEADER_BYTES)))

/** Only requests with page metadata enter this decoder. Coil owns and closes the original fetch source. */
internal object DescrambledPageDecoder : Decoder.Factory {
    override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
        val spec = options.getExtra(DescrambleSpec) ?: return null
        return Decoder {
            pageDecodePermit.withPermit {
                val key = spec.xorKey?.let(::decodePageKey)
                spec.validateCanvas()
                val source = result.source.source()
                require(!source.request(MAX_ENCODED_PAGE_BYTES + 1)) { "Encoded page exceeds the descramble byte limit" }
                val bytes = source.readByteArray()
                if (key != null) {
                    bytes.indices.forEach { index ->
                        bytes[index] = (bytes[index].toInt() xor key[index % key.size].toInt()).toByte()
                    }
                }
                val size = spec.outputSize(options)
                val image = decodeDescrambledPage(bytes, spec, size)
                DecodeResult(image.asImage(), isSampled = size.first < spec.width || size.second < spec.height)
            }
        }
    }
}

private fun decodePageKey(encoded: String): ByteArray {
    require(encoded.length <= MAX_ENCODED_KEY_LENGTH) { "Page XOR key is too long" }
    val bytes = if (encoded.startsWith("base64:")) {
        val value = encoded.removePrefix("base64:")
        val decoded = value.decodeBase64()
        require(decoded != null && decoded.base64() == value) { "Expected standard padded base64 for page XOR key" }
        decoded
    } else {
        val value = encoded.removePrefix("hex:")
        require(value.length % 2 == 0 && value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "Expected an even number of hexadecimal digits for page XOR key"
        }
        value.decodeHex()
    }
    require(bytes.size in 1..MAX_KEY_BYTES) { "Page XOR key must contain 1 to 64 bytes" }
    return bytes.toByteArray()
}

private fun PageDescramble.validateCanvas() {
    require(hasBoundedCanvas() && rects.size <= MAX_RECTS) { "Page descramble canvas or tile count exceeds the limit" }
    if (rects.isEmpty()) return

    require(rects.all { fits(it.dx, it.dy, it, width, height) }) { "Page descramble tile is outside the canvas" }
    require(rects.sumOf { it.sw.toLong() * it.sh } == width.toLong() * height) { "Page descramble tiles must cover the canvas" }
    rects.forEachIndexed { index, tile ->
        for (otherIndex in 0 until index) {
            require(!tile.overlaps(rects[otherIndex])) { "Page descramble destination tiles overlap" }
        }
    }
}

private fun fits(x: Int, y: Int, tile: DescrambleRect, width: Int, height: Int): Boolean = x >= 0 && y >= 0 &&
    tile.sw > 0 && tile.sh > 0 && x.toLong() + tile.sw <= width && y.toLong() + tile.sh <= height

private fun DescrambleRect.overlaps(other: DescrambleRect): Boolean = dx < other.dx + other.sw && other.dx < dx + sw &&
    dy < other.dy + other.sh && other.dy < dy + sh

internal fun PageDescramble.validateSource(width: Int, height: Int) {
    require(boundedDimensions(width, height)) { "Page source exceeds the descramble dimension or pixel limit" }
    if (rects.isEmpty()) {
        require(this.width == width && this.height == height) { "Page source size differs from the descramble canvas" }
    } else {
        require(rects.all { fits(it.sx, it.sy, it, width, height) }) { "Page descramble tile is outside the source" }
    }
}

private fun PageDescramble.outputSize(options: Options): Pair<Int, Int> {
    val undefined = if (options.scale == Scale.FIT) Int.MAX_VALUE else 0
    val size = options.size
    val multiplier = DecodeUtils.computeSizeMultiplier(
        width,
        height,
        if (size == Size.ORIGINAL) width else size.width.pxOrElse { undefined },
        if (size == Size.ORIGINAL) height else size.height.pxOrElse { undefined },
        options.scale,
        options.maxBitmapSize,
    ).coerceAtMost(1.0)
    return (width * multiplier).roundToInt().coerceAtLeast(1) to (height * multiplier).roundToInt().coerceAtLeast(1)
}

internal expect suspend fun decodeDescrambledPage(bytes: ByteArray, spec: PageDescramble, size: Pair<Int, Int>): Bitmap
