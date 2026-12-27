@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ComponentRegistry
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFRelease
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.ImageIO.CGImageSourceCreateImageAtIndex
import platform.ImageIO.CGImageSourceCreateWithData

// why: docs/reader.md, Skia decodes a GIF or WebP's first frame only and no AVIF or JPEG XL; these come before Coil's Skia decoder
actual fun ComponentRegistry.Builder.addPlatformDecoders(scope: CoroutineScope) {
    add(DescrambledPageDecoder)
    add(AnimatedSkiaDecoder.Factory(scope))
    add(ImageIoDecoder.Factory())
}

/** Decodes AVIF (iOS 16) and JPEG XL (iOS 17) with ImageIO at the image's own size; an older iOS says the format is unsupported. */
private class ImageIoDecoder(private val source: ImageSource, private val format: ImageFormat) : Decoder {
    override suspend fun decode(): DecodeResult = oneAtATime.withPermit {
        DecodeResult(decodeImageIo(source.source().readByteArray(), format, null).asImage(), isSampled = false)
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? = when (val format = result.source.source().imageFormat()) {
            ImageFormat.AVIF, ImageFormat.JXL -> ImageIoDecoder(result.source, format)
            else -> null
        }
    }
}

// why: a decoded page is tens of megabytes twice over (ImageIO's and Skia's), and iOS ends an app that takes too much
private val oneAtATime = Semaphore(1)

internal actual suspend fun decodeWithoutSkia(bytes: ByteArray, format: ImageFormat, spec: PageDescramble): Bitmap = oneAtATime.withPermit { decodeImageIo(bytes, format, spec) }

private fun decodeImageIo(bytes: ByteArray, format: ImageFormat, spec: PageDescramble?): Bitmap {
    if (bytes.isEmpty()) throw UnsupportedImageFormat(format)
    val data = bytes.usePinned { CFDataCreate(null, it.addressOf(0).reinterpret(), bytes.size.convert()) }
    val source = CGImageSourceCreateWithData(data, null)
    // why: made from the header alone; the pixels decode when bgraPixels draws the image, after it holds the size against the limit
    val image = source?.let { CGImageSourceCreateImageAtIndex(it, 0.convert(), null) }
    try {
        if (image == null) throw UnsupportedImageFormat(format)
        val width = CGImageGetWidth(image).toInt()
        val height = CGImageGetHeight(image).toInt()
        spec?.validateSource(width, height)
        return Bitmap().apply {
            check(installPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL), bgraPixels(image), width * Int.SIZE_BYTES)) { "the decoded image did not fit a bitmap" }
            setImmutable()
        }
    } finally {
        CGImageRelease(image)
        source?.let { CFRelease(it) }
        data?.let { CFRelease(it) }
    }
}
