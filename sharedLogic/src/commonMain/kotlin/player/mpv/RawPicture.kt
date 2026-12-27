package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

private const val PIXEL_BYTES = 4
private const val OPAQUE: Byte = -1

/** A picture as pixels: rows from the top with no padding, each pixel blue, green, red and an alpha that is always full. */
public class RawPicture internal constructor(public val width: Int, public val height: Int, public val bgra: ByteArray)

/** What mpv's `screenshot-raw` answered in its `bgr0` format: the numbers `w`, `h` and `stride`, and the rows in [data]; null when they do not fit. */
public fun rawPicture(numbers: Map<String, Long>, data: ByteArray?): RawPicture? {
    val width = numbers["w"] ?: return null
    val height = numbers["h"] ?: return null
    val stride = numbers["stride"] ?: return null
    val row = width * PIXEL_BYTES
    // why: the last row may come without its padding; divided, so that no number is too large to multiply
    val fits = data != null && width in 1..data.size && stride >= row && data.size >= row && height in 1..(data.size - row) / stride + 1
    if (!fits) return null
    val pixels = ByteArray((row * height).toInt())
    for (y in 0 until height.toInt()) data.copyInto(pixels, y * row.toInt(), (y * stride).toInt(), (y * stride + row).toInt())
    for (at in PIXEL_BYTES - 1 until pixels.size step PIXEL_BYTES) pixels[at] = OPAQUE
    return RawPicture(width.toInt(), height.toInt(), pixels)
}
