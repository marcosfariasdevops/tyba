@file:OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.CoreImage.CIContext
import platform.CoreImage.CIFilter
import platform.CoreImage.createCGImage
import platform.CoreImage.filterWithName
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Foundation.setValue

private const val DARK = 128

// why: the generator draws one pixel per cell and leaves a light margin; a code's corner squares touch all four of its sides, so the dark cells' bounds are the code
internal actual fun qrMatrix(text: String): Array<BooleanArray> {
    val filter = checkNotNull(CIFilter.filterWithName("CIQRCodeGenerator")) { "iOS has no QR code generator" }
    val bytes = text.encodeToByteArray()
    filter.setValue(bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.convert()) }, forKey = "inputMessage")
    filter.setValue("M", forKey = "inputCorrectionLevel")
    val drawn = checkNotNull(filter.outputImage) { "the text does not fit a QR code" }
    val image = checkNotNull(CIContext().createCGImage(drawn, fromRect = drawn.extent)) { "the QR code did not draw" }
    try {
        val width = CGImageGetWidth(image).toInt()
        val pixels = bgraPixels(image)
        val rows = pixels.toList().chunked(width * Int.SIZE_BYTES) { row -> BooleanArray(width) { x -> (row[x * Int.SIZE_BYTES].toInt() and 0xff) < DARK } }
        val inked = rows.filter { row -> row.any { it } }
        val left = inked.minOf { row -> row.indexOf(true) }
        val right = inked.maxOf { row -> row.lastIndexOf(true) }
        return Array(inked.size) { y -> inked[y].copyOfRange(left, right + 1) }
    } finally {
        CGImageRelease(image)
    }
}
