package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** The kinds of book file the reader opens; [extension] is the one the stored copy keeps (docs/reader.md). */
public enum class BookFormat(public val extension: String) { EPUB("epub"), FB2("fb2"), MARKDOWN("md"), TEXT("txt") }

/** Bytes of a file [detectBookFormat] looks at. */
internal const val DETECT_BYTES: Int = 8192

internal const val MAX_TEXT_BYTES: Long = 20L * 1024 * 1024

// why: binary data without a NUL byte (a compressed stream, say) is still mostly control bytes; text has tab, line breaks and form feed and little else
private const val CONTROL_RATIO = 20

private fun Byte.isControl(): Boolean = (this in 0..31 && this.toInt() !in setOf(9, 10, 12, 13, 27)) || this.toInt() == 127

private val markdownNames = setOf("md", "markdown", "mdown", "mkd")
private val markdownLine = Regex("""^ {0,3}(#{1,6}[ \t]+\S|```|~~~)""")

/**
 * The format of a file from the first bytes of its content: a zip is an EPUB, a FictionBook document is FB2, anything else readable is text,
 * Markdown when it has a heading or a code fence. [fileName], when known, settles text against Markdown by its extension. Throws [BookRejected]
 * for binary data.
 */
public fun detectBookFormat(head: ByteArray, fileName: String? = null): BookFormat {
    if (head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() && head[2] == 3.toByte() && head[3] == 4.toByte()) return BookFormat.EPUB
    val sample = if (head.size > DETECT_BYTES) head.copyOf(DETECT_BYTES) else head
    val utf16 = sample.size >= 2 && ((sample[0] == 0xFE.toByte() && sample[1] == 0xFF.toByte()) || (sample[0] == 0xFF.toByte() && sample[1] == 0xFE.toByte()))
    if (!utf16 && (sample.any { it == 0.toByte() } || sample.count { it.isControl() } * CONTROL_RATIO > sample.size)) throw BookRejected(BookRejection.NOT_EPUB, "not a text, FB2 or EPUB file")
    val text = decodeText(sample).trimStart()
    if (text.startsWith("<FictionBook") || (text.startsWith("<?xml") && "<FictionBook" in text.take(2048))) return BookFormat.FB2
    return when (fileName?.substringAfterLast('.', "")?.lowercase()) {
        in markdownNames -> BookFormat.MARKDOWN
        "txt" -> BookFormat.TEXT
        else -> if (text.lineSequence().any { markdownLine.containsMatchIn(it) }) BookFormat.MARKDOWN else BookFormat.TEXT
    }
}

// why: files from older systems are not UTF-8 and any byte string is valid windows-1252, so a strict UTF-8 attempt decides which one this is
internal fun decodeText(bytes: ByteArray): String {
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    val body = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
    return try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, body, bytes.size - body)).toString()
    } catch (ignored: CharacterCodingException) {
        String(bytes, body, bytes.size - body, Charset.forName("windows-1252"))
    }
}
