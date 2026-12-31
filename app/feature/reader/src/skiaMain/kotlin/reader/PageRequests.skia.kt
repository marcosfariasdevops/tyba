package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.use

actual fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap {
    val w = (right - left).coerceAtLeast(1)
    val h = (bottom - top).coerceAtLeast(1)
    val out = Bitmap()
    out.allocPixels(bitmap.imageInfo.withWidthHeight(w, h))
    // why: a copy of the pixels takes 2 ms for a slice of a strip where drawing it on a canvas takes 15, and each decode cuts several
    Image.makeFromBitmap(bitmap).use { check(it.readPixels(out, left, top)) { "no pixels at $left, $top" } }
    out.setImmutable()
    return out
}
