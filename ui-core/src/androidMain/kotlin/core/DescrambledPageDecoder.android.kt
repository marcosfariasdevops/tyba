package io.gitlab.marcosfariasdev.tyba.sharedui.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import java.io.ByteArrayInputStream
import java.io.IOException

internal actual suspend fun decodeDescrambledPage(bytes: ByteArray, spec: PageDescramble, size: Pair<Int, Int>): Bitmap {
    val format = pageImageFormat(bytes)
    if (format != null && format in refusedAndroidFormats) throw UnsupportedImageFormat(format)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val orientation = readOrientation(bytes)
    val (sourceWidth, sourceHeight) = orientedSize(bounds.outWidth, bounds.outHeight, orientation)
    spec.validateSource(sourceWidth, sourceHeight)

    // why: BitmapFactory decodes the raw raster, so EXIF orientation is applied before source validation and tile placement
    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
    val decoded = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) { "Cannot decode page source" }
    check(decoded.width == bounds.outWidth && decoded.height == bounds.outHeight) { "Decoded page size differs from its header" }
    val source = applyOrientation(decoded, orientation)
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

private fun readOrientation(bytes: ByteArray): Int = try {
    ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
} catch (_: IOException) {
    ExifInterface.ORIENTATION_NORMAL
}

private fun orientedSize(width: Int, height: Int, orientation: Int): Pair<Int, Int> = when (orientation) {
    ExifInterface.ORIENTATION_TRANSPOSE,
    ExifInterface.ORIENTATION_ROTATE_90,
    ExifInterface.ORIENTATION_TRANSVERSE,
    ExifInterface.ORIENTATION_ROTATE_270,
    -> height to width

    else -> width to height
}

private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)

        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)

        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)

        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)

        else -> return bitmap
    }
    val oriented = checkNotNull(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)) {
        "Cannot orient page source"
    }
    if (oriented !== bitmap) bitmap.recycle()
    return oriented
}
