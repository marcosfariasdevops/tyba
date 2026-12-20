package io.gitlab.marcosfariasdev.tyba.sharedui.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble

internal actual suspend fun decodeDescrambledPage(bytes: ByteArray, spec: PageDescramble, size: Pair<Int, Int>): Bitmap {
    val format = pageImageFormat(bytes)
    if (format != null && format in refusedAndroidFormats) throw UnsupportedImageFormat(format)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    spec.validateSource(bounds.outWidth, bounds.outHeight)

    // why: BitmapFactory leaves EXIF orientation unapplied, so tiles address the original raster
    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
    val source = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) { "Cannot decode page source" }
    check(source.width == bounds.outWidth && source.height == bounds.outHeight) { "Decoded page size differs from its header" }
    val page = if (spec.rects.isEmpty()) {
        source
    } else {
        try {
            val output = Bitmap.createBitmap(spec.width, spec.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            spec.rects.forEach { tile ->
                val from = Rect(tile.sx, tile.sy, tile.sx + tile.sw, tile.sy + tile.sh)
                val to = Rect(tile.dx, tile.dy, tile.dx + tile.sw, tile.dy + tile.sh)
                canvas.drawBitmap(source, from, to, null)
            }
            output
        } finally {
            source.recycle()
        }
    }
    val (width, height) = size
    if (page.width == width && page.height == height) return page
    return try {
        Bitmap.createScaledBitmap(page, width, height, true)
    } finally {
        page.recycle()
    }
}
