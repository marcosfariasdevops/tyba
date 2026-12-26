package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sha256
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path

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

private val bookJson = Json { ignoreUnknownKeys = true }

private val schemeRegex = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

@Serializable
internal data class CachedHtmlBook(val baseUrl: String? = null, val headers: Map<String, String> = emptyMap())

internal fun cacheKey(source: String, itemId: String): String = sha256("$source\u0000$itemId".encodeToByteArray()).toHexString()

/** Opens an EPUB file as a book; the book closes the file. Throws [BookRejected] for a file it refuses. */
internal fun openEpubFile(path: Path): OpenedBook {
    val pkg = openEpubPackage(path)
    var ok = false
    try {
        val book = OpenedBook(
            readEpub(pkg),
            { src ->
                try {
                    BookImage.Bytes(pkg.bytes(src))
                } catch (ignored: BookRejected) {
                    null
                }
            },
            pkg::close,
        )
        ok = true
        return book
    } finally {
        if (!ok) pkg.close()
    }
}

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

internal fun cachedBook(dir: Path, key: String, itemId: String, title: String?): OpenedBook? {
    val epub = dir / "$key.epub"
    if (epub.isFile()) return openEpubFile(epub)
    val html = dir / "$key.html"
    val meta = dir / "$key.json"
    if (!html.isFile() || !meta.isFile()) return null
    val cached = runCatching { bookJson.decodeFromString(CachedHtmlBook.serializer(), meta.readText()) }.getOrNull() ?: return null
    return htmlBook(html.readText(), cached.baseUrl, cached.headers, title, itemId)
}

/** Caches an HTML book from a source in [dir] under [key], the way [cachedBook] reads it back. */
internal fun writeHtmlBook(dir: Path, key: String, html: String, baseUrl: String?, headers: Map<String, String>) {
    (dir / "$key.json").writeText(bookJson.encodeToString(CachedHtmlBook.serializer(), CachedHtmlBook(baseUrl, headers)))
    (dir / "$key.html").writeText(html)
}
