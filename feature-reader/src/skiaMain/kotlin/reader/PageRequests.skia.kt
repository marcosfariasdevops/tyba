package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.impl.use

actual fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap {
    val w = (right - left).coerceAtLeast(1)
    val h = (bottom - top).coerceAtLeast(1)
    val out = Bitmap()
    out.allocPixels(bitmap.imageInfo.withWidthHeight(w, h))
    Image.makeFromBitmap(bitmap).use { image ->
        Canvas(out).drawImageRect(image, Rect.makeLTRB(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()))
    }
    out.setImmutable()
    return out
}

actual fun encodePng(bitmap: Bitmap): ByteArray = Image.makeFromBitmap(bitmap).use { image -> checkNotNull(image.encodeToData(EncodedImageFormat.PNG)) { "the page did not encode as PNG" }.bytes }
