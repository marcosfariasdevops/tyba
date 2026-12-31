package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom

/** The built-in source of books opened from this device (docs/reader.md); no extension id can take it. */
public const val LOCAL_SOURCE: String = "@device"

public class BookUnsupported(public val source: String) : IllegalStateException("$source cannot open books")

public class BookNotOnDevice(public val itemId: String) : IllegalStateException("this book is not on this device")

public sealed interface BookImage {
    public class Bytes(public val bytes: ByteArray) : BookImage {
        override fun equals(other: Any?): Boolean = other is Bytes && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    public data class Url(val url: String, val headers: Map<String, String>) : BookImage
}

/** A book ready to read; close it when done, which releases the file it reads from. */
public class OpenedBook internal constructor(
    public val document: BookDocument,
    private val images: (String) -> BookImage?,
    private val onClose: () -> Unit,
) : AutoCloseable {
    /** The image of a block's src, or null when it cannot be read; reads from the file on the caller's thread, so call it off the main thread. */
    public fun image(src: String): BookImage? = images(src)

    override fun close(): Unit = onClose()

    /** This book, with [then] run once it has closed. */
    internal fun closing(then: () -> Unit): OpenedBook = OpenedBook(document, images) {
        onClose()
        then()
    }
}

private val schemeRegex = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

/** [raw] as an http(s) URL: absolute as it is, relative against [baseUrl]; null for another scheme or without a base. */
internal fun webTarget(baseUrl: String?, raw: String): String? {
    val t = raw.trim()
    if (t.isWebUrl()) return t
    if (baseUrl == null || schemeRegex.containsMatchIn(t)) return null
    val url = runCatching { URLBuilder(baseUrl).takeFrom(t).buildString() }.getOrNull()
    return url?.takeIf { it.isWebUrl() }
}

/** A one-chapter book from an HTML fragment; images not found by [local] are fetched from their URL with [headers]. */
internal fun htmlBook(html: String, baseUrl: String?, headers: Map<String, String>, title: String?, itemId: String, local: (String) -> BookImage? = { null }): OpenedBook {
    val blocks = htmlBlocks(
        html,
        resolveLink = { raw -> raw.trim().takeIf { it.startsWith('#') } ?: webTarget(baseUrl, raw) },
        resolveImage = { raw -> raw.takeUnless { it.trimStart().startsWith('#') }?.let { webTarget(baseUrl, it) } },
    )
    val chapter = BookChapter(itemId, blocks.title, blocks.blocks, blocks.anchors, blocks.anchorEnds, blocks.noteAnchors)
    return OpenedBook(BookDocument(title ?: blocks.title ?: itemId, chapters = listOf(chapter)), { src -> local(src) ?: BookImage.Url(src, headers) }, {})
}
