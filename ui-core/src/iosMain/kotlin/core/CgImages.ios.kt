@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateWithName
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreGraphics.kCGColorSpaceSRGB

private const val BITS = 8

/** [image] drawn in sRGB as rows of B, G, R, A bytes from the top, premultiplied: Skia's BGRA_8888. Throws for an image over the limit of [pictureBytes]. */
internal fun bgraPixels(image: CGImageRef): ByteArray {
    val pixels = ByteArray(pictureBytes(CGImageGetWidth(image).toLong(), CGImageGetHeight(image).toLong()))
    val width = CGImageGetWidth(image).toInt()
    val height = CGImageGetHeight(image).toInt()
    val space = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    try {
        pixels.usePinned { pinned ->
            val info = CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little
            val context = checkNotNull(CGBitmapContextCreate(pinned.addressOf(0), width.convert(), height.convert(), BITS.convert(), (width * Int.SIZE_BYTES).convert(), space, info)) { "no bitmap context for $width x $height" }
            CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
            CGContextRelease(context)
        }
    } finally {
        CGColorSpaceRelease(space)
    }
    return pixels
}
