package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import android.graphics.Bitmap.CompressFormat
import coil3.Bitmap
import java.io.ByteArrayOutputStream

internal actual fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap = Bitmap.createBitmap(bitmap, left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))

internal actual fun encodePng(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().also { bitmap.compress(CompressFormat.PNG, 100, it) }.toByteArray()
