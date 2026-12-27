package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap

expect fun bitmapWidth(bitmap: Bitmap): Int

expect fun bitmapHeight(bitmap: Bitmap): Int

/** A new [width] x [height] bitmap of the ARGB pixels [argb], row by row. */
expect fun bitmapOf(width: Int, height: Int, argb: IntArray): Bitmap

/** Reads the ARGB pixel at x, y of [bitmap]; slow per pixel, so the border scan samples. */
expect fun bitmapPixels(bitmap: Bitmap): (x: Int, y: Int) -> Int

/** [bitmap] as PNG bytes, for saving, sharing and copying a picture. */
expect fun encodePng(bitmap: Bitmap): ByteArray
