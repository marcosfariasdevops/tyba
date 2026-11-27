package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect

internal actual fun cropRows(bitmap: Bitmap, top: Int, bottom: Int): Bitmap {
    val h = (bottom - top).coerceAtLeast(1)
    val out = Bitmap()
    out.allocPixels(bitmap.imageInfo.withWidthHeight(bitmap.width, h))
    Image.makeFromBitmap(bitmap).use { image ->
        Canvas(out).drawImageRect(image, Rect.makeLTRB(0f, top.toFloat(), bitmap.width.toFloat(), bottom.toFloat()), Rect.makeWH(bitmap.width.toFloat(), h.toFloat()))
    }
    out.setImmutable()
    return out
}

internal actual fun bitmapHeight(bitmap: Bitmap): Int = bitmap.height
