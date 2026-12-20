package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

internal actual suspend fun decodeDescrambledPage(bytes: ByteArray, spec: PageDescramble, size: Pair<Int, Int>): Bitmap {
    val source = when (val format = pageImageFormat(bytes)) {
        ImageFormat.AVIF, ImageFormat.JXL -> decodeDescrambledJavaImage(bytes, format, spec)
        else -> decodePageRaster(bytes, spec)
    }
    val page = if (spec.rects.isEmpty()) source else source.use { copyPageTiles(it, spec) }
    val (width, height) = size
    if (page.width == width && page.height == height) return page
    return page.use { scalePage(it, width, height) }
}

private fun decodePageRaster(bytes: ByteArray, spec: PageDescramble): Bitmap = Data.makeFromBytes(bytes).use { data ->
    Codec.makeFromData(data).use { codec ->
        spec.validateSource(codec.width, codec.height)
        val info = codec.imageInfo.withColorType(ColorType.N32).withColorAlphaType(ColorAlphaType.PREMUL)
        drawPageBitmap(info) { codec.readPixels(it, 0) }
    }
}

private fun copyPageTiles(source: Bitmap, spec: PageDescramble): Bitmap = drawPageBitmap(source.imageInfo.withWidthHeight(spec.width, spec.height)) { output ->
    Image.makeFromBitmap(source).use { image ->
        Canvas(output).use { canvas ->
            spec.rects.forEach { tile ->
                val from = Rect.makeXYWH(tile.sx.toFloat(), tile.sy.toFloat(), tile.sw.toFloat(), tile.sh.toFloat())
                val to = Rect.makeXYWH(tile.dx.toFloat(), tile.dy.toFloat(), tile.sw.toFloat(), tile.sh.toFloat())
                canvas.drawImageRect(image, from, to, SamplingMode.DEFAULT, null, true)
            }
        }
    }
}

private fun scalePage(source: Bitmap, width: Int, height: Int): Bitmap = drawPageBitmap(source.imageInfo.withWidthHeight(width, height)) { output ->
    Image.makeFromBitmap(source).use { image ->
        Canvas(output).use { canvas ->
            val from = Rect.makeWH(source.width.toFloat(), source.height.toFloat())
            val to = Rect.makeWH(width.toFloat(), height.toFloat())
            canvas.drawImageRect(image, from, to, SamplingMode.LINEAR, null, true)
        }
    }
}

private inline fun drawPageBitmap(info: ImageInfo, draw: (Bitmap) -> Unit): Bitmap {
    val bitmap = Bitmap()
    var complete = false
    try {
        check(bitmap.allocPixels(info)) { "Cannot allocate page bitmap" }
        draw(bitmap)
        bitmap.setImmutable()
        complete = true
        return bitmap
    } finally {
        if (!complete) bitmap.close()
    }
}
