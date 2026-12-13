package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.renameOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.withContext
import okio.Path
import kotlin.uuid.Uuid

private const val CUSTOM_PREFIX = "custom:"
private const val HASH_LENGTH = 64
private const val MAGIC_LENGTH = 4
private const val FONT_SUFFIX = ".font"
private const val PART_SUFFIX = ".part"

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

/** Where the imported fonts live: beside [Library.booksDir], never inside it, so pruning books cannot touch them. */
public val Library.fontsDir: Path get() = (booksDir.parent ?: booksDir) / "custom-fonts"

/** The stored file of [ref], or null when [ref] is not a [customFontRef] or this device does not have the file (it was imported elsewhere). */
public fun Library.customFontFile(ref: String): Path? = parseCustomFontRef(ref)?.let { fontsDir / (it + FONT_SUFFIX) }?.takeIf { it.isFile() }

/**
 * Copies [bytes] into [fontsDir] named by their SHA-256 and returns the [customFontRef]; the same file twice is stored once. [loads] is the
 * platform's check that the stored file really loads as a font; a file that fails it is removed again. Throws [InvalidFont] for either failure.
 */
public suspend fun Library.importCustomFont(bytes: ByteArray, loads: (Path) -> Boolean): String = withContext(ioDispatcher) {
    if (bytes.size > MAX_FONT_BYTES || !isFontData(bytes)) throw InvalidFont()
    val hash = sha256Of(bytes).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    fontsDir.mkdirs()
    val target = fontsDir / (hash + FONT_SUFFIX)
    if (!target.isFile()) {
        val part = fontsDir / (Uuid.random().toString() + PART_SUFFIX)
        try {
            part.writeBytes(bytes)
            if (!loads(part)) throw InvalidFont()
            check(part.renameOver(target)) { "could not store the font" }
        } finally {
            part.deleteQuietly()
        }
    }
    customFontRef(hash)
}
