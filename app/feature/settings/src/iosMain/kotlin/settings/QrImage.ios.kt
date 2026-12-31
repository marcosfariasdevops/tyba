@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreImage.CIDetector
import platform.CoreImage.CIDetectorAccuracy
import platform.CoreImage.CIDetectorAccuracyHigh
import platform.CoreImage.CIDetectorTypeQRCode
import platform.CoreImage.CIImage
import platform.CoreImage.CIQRCodeFeature

private const val BITS = 8

actual fun decodeQr(width: Int, height: Int, argb: IntArray): String? {
    if (argb.isEmpty()) return null
    val space = CGColorSpaceCreateDeviceRGB()
    val image = argb.usePinned { pinned ->
        // why: the alpha is skipped, as ZXing does on the other platforms
        val info = CGImageAlphaInfo.kCGImageAlphaNoneSkipFirst.value or kCGBitmapByteOrder32Little
        CGBitmapContextCreate(pinned.addressOf(0), width.convert(), height.convert(), BITS.convert(), (width * Int.SIZE_BYTES).convert(), space, info)?.let { context ->
            CGBitmapContextCreateImage(context).also { CGContextRelease(context) }
        }
    }
    CGColorSpaceRelease(space)
    if (image == null) return null
    val detector = CIDetector.detectorOfType(CIDetectorTypeQRCode, null, mapOf(CIDetectorAccuracy to CIDetectorAccuracyHigh))
    val found = detector?.featuresInImage(CIImage(cGImage = image))
    CGImageRelease(image)
    return found?.firstNotNullOfOrNull { (it as? CIQRCodeFeature)?.messageString }
}
