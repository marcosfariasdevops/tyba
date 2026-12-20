package io.gitlab.marcosfariasdev.tyba.sharedui.core

internal const val ORIENTATION_NORMAL = 1
internal const val ORIENTATION_FLIP_HORIZONTAL = 2
internal const val ORIENTATION_ROTATE_180 = 3
internal const val ORIENTATION_FLIP_VERTICAL = 4
internal const val ORIENTATION_TRANSPOSE = 5
internal const val ORIENTATION_ROTATE_90 = 6
internal const val ORIENTATION_TRANSVERSE = 7
internal const val ORIENTATION_ROTATE_270 = 8

internal fun orientedDimensions(width: Int, height: Int, orientation: Int): Pair<Int, Int> = when (orientation) {
    ORIENTATION_TRANSPOSE, ORIENTATION_ROTATE_90, ORIENTATION_TRANSVERSE, ORIENTATION_ROTATE_270 -> height to width
    else -> width to height
}

/** EXIF orientation (1-8) in a JPEG, PNG or WebP header, or 1 when absent or unreadable. */
internal fun pageOrientation(bytes: ByteArray): Int = when {
    startsWith(bytes, 0, JPEG_SIGNATURE) -> jpegOrientation(bytes)
    startsWith(bytes, 0, PNG_SIGNATURE) -> pngOrientation(bytes)
    startsWith(bytes, 0, WEBP_RIFF) && asciiAt(bytes, 8, "WEBP") -> webpOrientation(bytes)
    else -> ORIENTATION_NORMAL
}

private val JPEG_SIGNATURE = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private val WEBP_RIFF = "RIFF".toByteArray(Charsets.US_ASCII)
private val EXIF_PREFIX = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII)

private fun jpegOrientation(bytes: ByteArray): Int {
    var at = 2
    while (at + 1 < bytes.size) {
        if (u8(bytes, at) != 0xFF) return ORIENTATION_NORMAL
        while (at < bytes.size && u8(bytes, at) == 0xFF) at++
        if (at >= bytes.size) break
        val marker = u8(bytes, at++)
        if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) continue
        if (marker == 0xDA || marker == 0xD9) break
        if (at + 1 >= bytes.size) break
        val length = u16be(bytes, at)
        if (length < 2 || at + length > bytes.size) break
        if (marker == 0xE1) {
            val start = at + 2
            val end = at + length
            if (startsWith(bytes, start, EXIF_PREFIX)) {
                val orientation = tiffOrientation(bytes, start + EXIF_PREFIX.size, end)
                if (orientation != ORIENTATION_NORMAL) return orientation
            }
        }
        at += length
    }
    return ORIENTATION_NORMAL
}

private fun pngOrientation(bytes: ByteArray): Int {
    var at = 8
    while (at + 12 <= bytes.size) {
        val length = u32be(bytes, at)
        if (length > bytes.size || at + 12L + length > bytes.size) break
        val end = at + 8 + length.toInt()
        if (asciiAt(bytes, at + 4, "eXIf")) {
            val dataStart = at + 8
            val start = if (startsWith(bytes, dataStart, EXIF_PREFIX)) dataStart + EXIF_PREFIX.size else dataStart
            val orientation = tiffOrientation(bytes, start, end)
            if (orientation != ORIENTATION_NORMAL) return orientation
        }
        if (asciiAt(bytes, at + 4, "IEND")) break
        at = end + 4
    }
    return ORIENTATION_NORMAL
}

private fun webpOrientation(bytes: ByteArray): Int {
    var at = 12
    while (at + 8 <= bytes.size) {
        val size = u32le(bytes, at + 4)
        if (size > bytes.size || at + 8L + size > bytes.size) break
        val dataStart = at + 8
        val end = dataStart + size.toInt()
        if (asciiAt(bytes, at, "EXIF")) {
            val start = if (startsWith(bytes, dataStart, EXIF_PREFIX)) dataStart + EXIF_PREFIX.size else dataStart
            val orientation = tiffOrientation(bytes, start, end)
            if (orientation != ORIENTATION_NORMAL) return orientation
        }
        at = end + (size.toInt() and 1)
    }
    return ORIENTATION_NORMAL
}

private fun tiffOrientation(bytes: ByteArray, start: Int, end: Int): Int {
    if (start < 0 || start >= end || end > bytes.size || end - start < 8) return ORIENTATION_NORMAL
    val little = when {
        u8(bytes, start) == 'I'.code && u8(bytes, start + 1) == 'I'.code -> true
        u8(bytes, start) == 'M'.code && u8(bytes, start + 1) == 'M'.code -> false
        else -> return ORIENTATION_NORMAL
    }
    fun u16(at: Int): Int = if (little) {
        u8(bytes, at) or (u8(bytes, at + 1) shl 8)
    } else {
        (u8(bytes, at) shl 8) or u8(bytes, at + 1)
    }
    fun u32(at: Int): Long = if (little) {
        u16(at).toLong() or (u16(at + 2).toLong() shl 16)
    } else {
        (u16(at).toLong() shl 16) or u16(at + 2).toLong()
    }
    if (u16(start + 2) != 42) return ORIENTATION_NORMAL
    val ifdOffset = u32(start + 4)
    if (ifdOffset > (end - start - 2).toLong()) return ORIENTATION_NORMAL
    val ifd = start + ifdOffset.toInt()
    val entries = u16(ifd)
    for (index in 0 until entries) {
        val entry = ifd + 2 + index * 12
        if (entry + 12 > end) break
        if (u16(entry) != 0x0112) continue
        if (u16(entry + 2) != 3 || u32(entry + 4) != 1L) return ORIENTATION_NORMAL
        val value = u16(entry + 8)
        return if (value in 1..8) value else ORIENTATION_NORMAL
    }
    return ORIENTATION_NORMAL
}

private fun startsWith(bytes: ByteArray, at: Int, prefix: ByteArray): Boolean = at >= 0 && at + prefix.size <= bytes.size && prefix.indices.all { bytes[at + it] == prefix[it] }

private fun asciiAt(bytes: ByteArray, at: Int, text: String): Boolean {
    if (at < 0 || at + text.length > bytes.size) return false
    return text.indices.all { bytes[at + it].toInt() and 0xFF == text[it].code }
}

private fun u8(bytes: ByteArray, at: Int): Int = bytes[at].toInt() and 0xFF

private fun u16be(bytes: ByteArray, at: Int): Int = (u8(bytes, at) shl 8) or u8(bytes, at + 1)

private fun u32be(bytes: ByteArray, at: Int): Long = (u8(bytes, at).toLong() shl 24) or (u8(bytes, at + 1).toLong() shl 16) or
    (u8(bytes, at + 2).toLong() shl 8) or u8(bytes, at + 3).toLong()

private fun u32le(bytes: ByteArray, at: Int): Long = u8(bytes, at).toLong() or (u8(bytes, at + 1).toLong() shl 8) or
    (u8(bytes, at + 2).toLong() shl 16) or (u8(bytes, at + 3).toLong() shl 24)
