package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.Bitmap

actual fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap = Bitmap.createBitmap(bitmap, left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))
