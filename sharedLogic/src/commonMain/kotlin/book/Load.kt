package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fetchTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.localBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.renameOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.totalFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sha256
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path
import okio.Path.Companion.toPath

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
}

/** The stored copy of the local book [hash], whatever its format; the path an EPUB copy would have when there is none. */
public fun Library.localBookFile(hash: String): Path = BookFormat.entries.map { booksDir / "$hash.${it.extension}" }.firstOrNull { it.isFile() } ?: (booksDir / "$hash.epub")

private val bookJson = Json { ignoreUnknownKeys = true }

private val schemeRegex = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

@Serializable
internal data class CachedHtmlBook(val baseUrl: String? = null, val headers: Map<String, String> = emptyMap())

private fun cacheKey(source: String, itemId: String): String = sha256("$source\u0000$itemId".encodeToByteArray()).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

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

/**
 * Opens the entry as a ready book: a finished download, for [LOCAL_SOURCE] the copy in app storage, the file cache, then the extension's book() (docs/reader.md).
 * [title] names a one-chapter HTML book when its markup has no heading.
 */
public suspend fun Library.openBook(source: String, itemId: String, title: String? = null): OpenedBook {
    localBook(source, itemId)?.let { return it }
    return withContext(ioDispatcher) {
        if (source == LOCAL_SOURCE) {
            val file = localBookFile(itemId)
            if (!file.isFile()) throw BookNotOnDevice(itemId)
            return@withContext openBookFile(file, formatOfCopy(file) ?: BookFormat.EPUB)
        }
        val dir = (cacheDir / "books").apply { mkdirs() }
        val key = cacheKey(source, itemId)
        cachedBook(dir, key, itemId, title) ?: openFromSource(source, itemId, title, dir, key)
    }
}

private fun cachedBook(dir: Path, key: String, itemId: String, title: String?): OpenedBook? {
    val epub = dir / "$key.epub"
    if (epub.isFile()) return openEpubFile(epub)
    val html = dir / "$key.html"
    val meta = dir / "$key.json"
    if (!html.isFile() || !meta.isFile()) return null
    val cached = runCatching { bookJson.decodeFromString(CachedHtmlBook.serializer(), meta.readText()) }.getOrNull() ?: return null
    return htmlBook(html.readText(), cached.baseUrl, cached.headers, title, itemId)
}

private suspend fun Library.openFromSource(source: String, itemId: String, title: String?, dir: Path, key: String): OpenedBook {
    val content = callSource(source) { rt -> if (!rt.hasBook()) throw BookUnsupported(source) else rt.book(itemId) }
    val epubUrl = content.epub
    if (epubUrl != null) {
        val epub = dir / "$key.epub"
        fetchBookEpub(source, epubUrl, content.headers, epub)
        return try {
            openEpubFile(epub)
        } catch (e: BookRejected) {
            epub.deleteQuietly()
            throw e
        }
    }
    val html = content.html.orEmpty()
    (dir / "$key.json").writeText(bookJson.encodeToString(CachedHtmlBook.serializer(), CachedHtmlBook(content.baseUrl, content.headers)))
    (dir / "$key.html").writeText(html)
    return htmlBook(html, content.baseUrl, content.headers, title, itemId)
}

// why: the file is renamed into place only when whole, so a half download never reads as a cached book; a cancelled fetch keeps its part for the retry
internal suspend fun Library.fetchBookEpub(source: String, url: String, headers: Map<String, String>, target: Path, maxBytes: Long = MAX_EPUB_BYTES) {
    val part = (target.toString() + ".part").toPath()
    val client = sourceRelay.proxyFor(source)?.http ?: http
    try {
        fetchTo(client, url, headers, part, ioDispatcher) { done, total ->
            if (done > maxBytes || (total ?: 0L) > maxBytes) throw BookRejected(BookRejection.TOO_LARGE, "the book is larger than $maxBytes bytes")
        }
    } catch (e: BookRejected) {
        part.deleteQuietly()
        totalFile(part).deleteQuietly()
        throw e
    }
    totalFile(part).deleteQuietly()
    check(part.renameOver(target)) { "cannot move ${part.name} to ${target.name}" }
}
