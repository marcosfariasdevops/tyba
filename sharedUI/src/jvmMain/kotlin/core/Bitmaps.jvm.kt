package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

internal actual fun bitmapWidth(bitmap: Bitmap): Int = bitmap.width

internal actual fun bitmapHeight(bitmap: Bitmap): Int = bitmap.height

internal actual fun bitmapOf(width: Int, height: Int, argb: IntArray): Bitmap {
    val bytes = ByteArray(argb.size * 4)
    argb.forEachIndexed { i, c ->
        // why: BGRA in memory, so an ARGB int's bytes go low to high
        bytes[i * 4] = c.toByte()
        bytes[i * 4 + 1] = (c shr 8).toByte()
        bytes[i * 4 + 2] = (c shr 16).toByte()
        bytes[i * 4 + 3] = (c ushr 24).toByte()
    }
    val out = Bitmap()
    out.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    out.installPixels(bytes)
    out.setImmutable()
    return out
}

internal actual fun bitmapPixels(bitmap: Bitmap): (x: Int, y: Int) -> Int = { x, y -> bitmap.getColor(x, y) }
