package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ComponentRegistry
import coil3.Extras
import coil3.ImageLoader
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import kotlinx.coroutines.CoroutineScope
import okio.BufferedSource

/** The image formats the app tells apart by their first bytes, because a platform decodes them with its own code or cannot decode them (docs/reader.md). */
internal enum class ImageFormat { GIF, WEBP, ANIMATED_WEBP, AVIF, JXL }

/** How many bytes [imageFormat] needs to see. */
internal const val FORMAT_HEADER_BYTES = 64

/** The format [header] (the first bytes of a file) starts, or null for any other format. */
internal fun imageFormat(header: ByteArray): ImageFormat? = when {
    header.hasAscii(0, "GIF87a") || header.hasAscii(0, "GIF89a") -> ImageFormat.GIF
    header.hasAscii(0, "RIFF") && header.hasAscii(8, "WEBP") -> if (header.hasAscii(12, "VP8X") && header.size > VP8X_FLAGS && header[VP8X_FLAGS].toInt() and VP8X_ANIMATION != 0) ImageFormat.ANIMATED_WEBP else ImageFormat.WEBP
    header.startsWith(JXL_CODESTREAM) || header.startsWith(JXL_CONTAINER) -> ImageFormat.JXL
    header.hasAscii(4, "ftyp") && brands(header).any { it == "avif" || it == "avis" } -> ImageFormat.AVIF
    else -> null
}

/** The format of the image this source holds, read without consuming it. */
internal fun BufferedSource.imageFormat(): ImageFormat? {
    val peek = peek()
    peek.request(FORMAT_HEADER_BYTES.toLong())
    return imageFormat(peek.readByteArray(minOf(peek.buffer.size, FORMAT_HEADER_BYTES.toLong())))
}

/** Marks a request that cuts the image (a split half, a strip slice): it needs a bitmap, so an animated image decodes as its first frame (docs/reader.md). */
internal val StillFrame: Extras.Key<Boolean> = Extras.Key(default = false)

/** A page in a format this platform cannot decode; the reader says so instead of offering a retry. */
internal class UnsupportedImageFormat(val format: ImageFormat) : Exception("Unsupported image format: $format")

/** Fails every image in one of [refused] with [UnsupportedImageFormat], before the platform decoder turns it into a generic error. */
internal class RefuseFormats(private val refused: Set<ImageFormat>) : Decoder.Factory {
    override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
        val format = result.source.source().imageFormat()?.takeIf { it in refused } ?: return null
        return Decoder { throw UnsupportedImageFormat(format) }
    }
}

/** Adds the decoders this platform needs beyond Coil's own (docs/reader.md); an animation steps its frames in [scope]. */
internal expect fun ComponentRegistry.Builder.addPlatformDecoders(scope: CoroutineScope)

// why: the ISO base media file box "ftyp" lists the major brand at 8 and the compatible brands from 16 to the end of the box
private fun brands(header: ByteArray): List<String> {
    val boxEnd = minOf(header.size, header.int32(0))
    return (listOf(8) + (16 until boxEnd step 4)).filter { it + 4 <= boxEnd }.map { header.decodeToString(it, it + 4) }
}

private fun ByteArray.int32(at: Int): Int = if (size < at + 4) 0 else (0 until 4).fold(0) { acc, i -> (acc shl 8) or (this[at + i].toInt() and 0xff) }

private fun ByteArray.hasAscii(at: Int, text: String): Boolean = size >= at + text.length && text.indices.all { this[at + it] == text[it].code.toByte() }

private fun ByteArray.startsWith(prefix: ByteArray): Boolean = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

private val JXL_CODESTREAM = byteArrayOf(0xff.toByte(), 0x0a)
private val JXL_CONTAINER = byteArrayOf(0, 0, 0, 0x0c, 'J'.code.toByte(), 'X'.code.toByte(), 'L'.code.toByte(), ' '.code.toByte(), 0x0d, 0x0a, 0x87.toByte(), 0x0a)

// why: an extended WebP (VP8X chunk) keeps its feature flags in the chunk's first byte, at 20; bit 1 is animation
private const val VP8X_FLAGS = 20
private const val VP8X_ANIMATION = 0x02
