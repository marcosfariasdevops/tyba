package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.Bitmap

// why: Coil prepares only the image a request returns, and a slice cut for later is drawn from the memory cache
actual fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap = Bitmap.createBitmap(bitmap, left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1)).apply { prepareToDraw() }
