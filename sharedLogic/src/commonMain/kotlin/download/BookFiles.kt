package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.BookContent
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.htmlBlocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.htmlBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openEpubFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.webTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.ktor.client.HttpClient
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

internal const val BOOK_INDEX = "book.json" // marks a downloaded HTML-chapter folder (docs/reader.md)
internal const val BOOK_HTML = "chapter.html"

/** The index of a downloaded HTML book folder: its HTML file, the base URL of its links and image URL -> file name. */
@Serializable
internal data class BookIndex(val html: String = BOOK_HTML, val baseUrl: String? = null, val images: Map<String, String> = emptyMap())

private val bookIndexJson = Json { ignoreUnknownKeys = true }

internal fun File.isBookDir(): Boolean = isDirectory && File(this, BOOK_INDEX).isFile

internal fun File.isBookFile(): Boolean = isFile && name.endsWith(".epub")

internal fun readBookIndex(dir: File): BookIndex? = try {
    bookIndexJson.decodeFromString(BookIndex.serializer(), File(dir, BOOK_INDEX).readText())
} catch (ignored: Exception) {
    null
}

internal fun writeBookIndex(dir: File, index: BookIndex) {
    File(dir, BOOK_INDEX).writeText(bookIndexJson.encodeToString(BookIndex.serializer(), index))
}

// why: the index comes from a folder a restored backup may have filled, so a name that is not one plain file name is never opened
private fun File.child(name: String): File? = if (name.isNotEmpty() && File(name).name == name) File(this, name) else null

/** A finished book download opened from disk, or null unless the row is DONE, of type BOOK and its file or folder is there. */
public suspend fun Library.localBook(source: String, itemId: String): OpenedBook? {
    val e = db.downloads().get(source, itemId) ?: return null
    if (e.type != ContentType.BOOK || e.status != DownloadStatus.DONE) return null
    val path = e.path?.let(::File) ?: return null
    return withContext(ioDispatcher) {
        when {
            path.isBookFile() -> openEpubFile(path)
            path.isBookDir() -> openBookFolder(path, e.title, itemId)
            else -> null
        }
    }
}

private fun openBookFolder(dir: File, title: String, itemId: String): OpenedBook? {
    val index = readBookIndex(dir) ?: return null
    val html = dir.child(index.html)?.takeIf { it.isFile }?.readText() ?: return null
    return htmlBook(html, index.baseUrl, emptyMap(), title, itemId) { src ->
        val file = index.images[src]?.let { dir.child(it) }?.takeIf { it.isFile }
        file?.let { runCatching { BookImage.Bytes(it.readBytes()) }.getOrNull() }
    }
}

internal fun bookTempDir(location: File, base: String): File = File(location, "$base.book.part")

/** The entry's book content from its source; [BookUnsupported] when the source has no `book`. */
internal suspend fun Library.bookContent(source: String, itemId: String): BookContent = callSource(source) { rt -> if (!rt.hasBook()) throw BookUnsupported(source) else rt.book(itemId) }

/**
 * Writes an HTML book into [temp]: `chapter.html`, each web image as `img-NNN.<ext>` and `book.json`; returns the folder's size in bytes.
 * An image already there is kept (a resume); [onImage] reports the images done and the count.
 */
internal suspend fun fetchBook(http: HttpClient, content: BookContent, temp: File, onImage: suspend (done: Int, count: Int) -> Unit = { _, _ -> }): Long {
    val html = content.html.orEmpty()
    temp.mkdirs()
    File(temp, BOOK_HTML).writeText(html)
    val srcs = htmlBlocks(html) { raw -> webTarget(content.baseUrl, raw) }.blocks.filterIsInstance<Block.Image>().map { it.src }.filter { it.startsWith("http", ignoreCase = true) }.distinct()
    val names = LinkedHashMap<String, String>()
    srcs.forEachIndexed { i, url ->
        val name = pageFileName(i, srcs.size, url).let { "img-$it" }
        val file = File(temp, name)
        if (!file.exists()) {
            val part = File(temp, "$name.part")
            fetchTo(http, url, content.headers, part)
            totalFile(part).delete()
            check(part.renameTo(file)) { "cannot write ${file.name}" }
        }
        names[url] = name
        onImage(i + 1, srcs.size)
    }
    writeBookIndex(temp, BookIndex(baseUrl = content.baseUrl, images = names))
    return temp.listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() }
}
