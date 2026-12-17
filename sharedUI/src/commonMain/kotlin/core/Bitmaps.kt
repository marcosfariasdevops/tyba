package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap

internal expect fun bitmapWidth(bitmap: Bitmap): Int

internal expect fun bitmapHeight(bitmap: Bitmap): Int

/** A new [width] x [height] bitmap of the ARGB pixels [argb], row by row. */
internal expect fun bitmapOf(width: Int, height: Int, argb: IntArray): Bitmap

/** Reads the ARGB pixel at x, y of [bitmap]; slow per pixel, so the border scan samples. */
internal expect fun bitmapPixels(bitmap: Bitmap): (x: Int, y: Int) -> Int
