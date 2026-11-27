package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.Bitmap

internal actual fun cropRows(bitmap: Bitmap, top: Int, bottom: Int): Bitmap =
    Bitmap.createBitmap(bitmap, 0, top, bitmap.width, (bottom - top).coerceAtLeast(1))

internal actual fun bitmapHeight(bitmap: Bitmap): Int = bitmap.height
