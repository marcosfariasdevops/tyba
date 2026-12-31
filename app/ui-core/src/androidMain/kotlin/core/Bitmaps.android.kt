package io.gitlab.marcosfariasdev.tyba.sharedui.core

import android.graphics.Bitmap.CompressFormat
import android.graphics.Bitmap.Config
import androidx.core.graphics.get
import coil3.Bitmap
import java.io.ByteArrayOutputStream

actual fun bitmapWidth(bitmap: Bitmap): Int = bitmap.width

actual fun bitmapHeight(bitmap: Bitmap): Int = bitmap.height

actual fun bitmapOf(width: Int, height: Int, argb: IntArray): Bitmap = Bitmap.createBitmap(argb, width, height, Config.ARGB_8888)

actual fun bitmapPixels(bitmap: Bitmap): (x: Int, y: Int) -> Int = { x, y -> bitmap[x, y] }

actual fun encodePng(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().also { bitmap.compress(CompressFormat.PNG, 100, it) }.toByteArray()
