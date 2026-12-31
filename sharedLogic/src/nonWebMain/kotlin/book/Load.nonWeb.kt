package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sha256
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path

private val bookJson = Json { ignoreUnknownKeys = true }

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
