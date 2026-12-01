package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import android.graphics.Bitmap.CompressFormat
import android.graphics.Bitmap.Config
import androidx.core.graphics.get
import coil3.Bitmap
import java.io.ByteArrayOutputStream

internal actual fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap = Bitmap.createBitmap(bitmap, left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))

internal actual fun bitmapWidth(bitmap: Bitmap): Int = bitmap.width

internal actual fun bitmapHeight(bitmap: Bitmap): Int = bitmap.height

internal actual fun bitmapOf(width: Int, height: Int, argb: IntArray): Bitmap = Bitmap.createBitmap(argb, width, height, Config.ARGB_8888)

internal actual fun bitmapPixels(bitmap: Bitmap): (x: Int, y: Int) -> Int = { x, y -> bitmap[x, y] }

internal actual fun encodePng(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().also { bitmap.compress(CompressFormat.PNG, 100, it) }.toByteArray()
