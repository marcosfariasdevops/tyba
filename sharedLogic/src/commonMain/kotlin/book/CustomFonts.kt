package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

private const val CUSTOM_PREFIX = "custom:"
private const val HASH_LENGTH = 64
private const val MAGIC_LENGTH = 4

/** The largest font file accepted, checked before the file is read (an imported font is held in memory while it is copied). */
public const val MAX_FONT_BYTES: Long = 20L * 1024 * 1024
private val TRUETYPE_MAGIC = byteArrayOf(0, 1, 0, 0)
private val TAGS = listOf("OTTO", "true", "ttcf")

/** A font file the reader cannot use: not TrueType, OpenType or a collection, or one the platform fails to load. */
public class InvalidFont : Exception("not a usable font file")

/** The value [BookCustomFontPref] holds for the imported font stored under [hash]. */
public fun customFontRef(hash: String): String = CUSTOM_PREFIX + hash

/** The hash inside a [customFontRef], or null for anything else (an empty value, a path, a short or non-hex hash). */
public fun parseCustomFontRef(raw: String): String? = raw.removePrefix(CUSTOM_PREFIX).takeIf { raw.startsWith(CUSTOM_PREFIX) && it.length == HASH_LENGTH && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }

/** Whether [bytes] start like a TrueType (0x00010000, `true`), OpenType (`OTTO`) or collection (`ttcf`) file. */
public fun isFontData(bytes: ByteArray): Boolean {
    if (bytes.size < MAGIC_LENGTH) return false
    val head = bytes.copyOf(MAGIC_LENGTH)
    return head.contentEquals(TRUETYPE_MAGIC) || head.decodeToString() in TAGS
}
