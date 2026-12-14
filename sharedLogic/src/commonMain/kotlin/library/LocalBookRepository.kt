package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookNotOnDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.DETECT_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.InvalidFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MAX_EPUB_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MAX_FONT_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MAX_TEXT_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.cacheKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.cachedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.customFontRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.detectBookFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.formatOfCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.htmlBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.isFontData
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openBookFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openEpubFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.parseCustomFontRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.writeHtmlBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.DigestAlgorithm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.newDigest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fetchTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.lastModifiedMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openSink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.renameOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.size
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.totalFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.use
import kotlin.uuid.Uuid

/** A book file brought in from this device: its content [hash] (the series id), its [title], and whether the same bytes were already imported. */
public data class ImportedBook(val hash: String, val title: String, val alreadyThere: Boolean)

/**
 * Books opened from this device and the reader's files (docs/reader.md): the copies of local books in [Library.booksDir], the book file
 * cache, opening any book entry, and the fonts imported for the reader. A local book's work is a tracked row of [LOCAL_SOURCE].
 */
public interface LocalBookRepository {
    /**
     * Copies an EPUB, FB2, Markdown or text file into [Library.booksDir] named by the SHA-256 of its bytes with the extension of its format
     * (found from the content; [fileName] only settles text against Markdown), checks it opens, and adds its work to the library as a tracked
     * work (Planned) of [LOCAL_SOURCE] (docs/reader.md). The app keeps no reference to where it came from. Throws [BookRejected] for DRM, fixed
     * layout or a broken file, leaving nothing behind.
     */
    public suspend fun importBook(input: Source, fileName: String? = null): ImportedBook

    /** The series page of a local book: from the copy when it is there, else from the tracked row's title with no sections. */
    public suspend fun series(hash: String): Series

    /** The one entry of a local book. */
    public suspend fun entry(hash: String): Item

    /** Whether the copy of the local book [hash] is in app storage. */
    public fun hasCopy(hash: String): Boolean

    /** Deletes the copy of [hash]; the tracked row and the history stay. */
    public suspend fun removeCopy(hash: String)

    /** Deletes the copies whose work left the library and the import leftovers older than a day; touches nothing else in [Library.booksDir]. */
    public suspend fun prune()

    /** The stored copy of the local book [hash], whatever its format; the path an EPUB copy would have when there is none. */
    public fun file(hash: String): Path

    /**
     * Opens the entry as a ready book: a finished download, for [LOCAL_SOURCE] the copy in app storage, the file cache, then the extension's book() (docs/reader.md).
     * [title] names a one-chapter HTML book when its markup has no heading.
     */
    public suspend fun open(source: String, itemId: String, title: String? = null): OpenedBook

    /** Where the imported fonts live: beside [Library.booksDir], never inside it, so pruning books cannot touch them. */
    public val fontsDir: Path

    /** The stored file of [ref], or null when [ref] is not a [customFontRef] or this device does not have the file (it was imported elsewhere). */
    public fun fontFile(ref: String): Path?

    /**
     * Copies [bytes] into [fontsDir] named by their SHA-256 and returns the [customFontRef]; the same file twice is stored once. [loads] is the
     * platform's check that the stored file really loads as a font; a file that fails it is removed again. Throws [InvalidFont] for either failure.
     */
    public suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String
}

private const val PART_PREFIX = "import-"
private const val PART_SUFFIX = ".part"
private const val STALE_PART_MILLIS = 24L * 60 * 60 * 1000
private const val COPY_BUFFER = 64L * 1024
private const val FONT_SUFFIX = ".font"

private val copyHash = Regex("[0-9a-f]{64}")

private class Copied(val hash: String, val head: ByteArray)

private fun streamToPart(input: Source, part: Path): Copied {
    val head = Buffer()
    val digest = newDigest(DigestAlgorithm.SHA256)
    input.use { stream ->
        part.openSink(append = false).buffer().use { out ->
            val chunk = Buffer()
            var total = 0L
            while (true) {
                if (stream.read(chunk, COPY_BUFFER) < 0) break
                val buffer = chunk.readByteArray()
                val n = buffer.size
                if (head.size < DETECT_BYTES) head.write(buffer, 0, minOf(n, DETECT_BYTES - head.size.toInt()))
                digest.update(buffer, 0, n)
                total += n
                if (total > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
                out.write(buffer, 0, n)
            }
        }
    }
    return Copied(digest.finish().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }, head.readByteArray())
}

/** [LocalBookRepository] over [Library.booksDir], the book file cache and the tracked rows of [LOCAL_SOURCE]. */
// why: takes Library for its directories, dispatcher, clock, the downloads, the extension calls and the HTTP clients a source's book is fetched with, which are not local book state
internal class RoomLocalBookRepository(private val library: Library) : LocalBookRepository {
    private val db get() = library.db
    private val booksDir get() = library.booksDir

    override suspend fun importBook(input: Source, fileName: String?): ImportedBook = withContext(library.ioDispatcher) {
        booksDir.mkdirs()
        val part = booksDir / "$PART_PREFIX${Uuid.random()}$PART_SUFFIX"
        try {
            val copied = streamToPart(input, part)
            val hash = copied.hash
            val format = detectBookFormat(copied.head, fileName)
            if (format != BookFormat.EPUB && part.size() > MAX_TEXT_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 20 MB")
            val doc = openBookFile(part, format).use { it.document }
            val existing = BookFormat.entries.map { booksDir / "$hash.${it.extension}" }.firstOrNull { it.isFile() }
            val alreadyThere = existing != null
            if (existing != null) part.deleteQuietly() else check(part.renameOver(booksDir / "$hash.${format.extension}")) { "could not store the book" }
            if (db.tracked().get(LOCAL_SOURCE, hash) == null) {
                val now = library.clock()
                db.tracked().upsert(
                    TrackedWork(
                        source = LOCAL_SOURCE, seriesId = hash, type = ContentType.BOOK, title = doc.title, url = "", poster = null,
                        status = TrackStatus.PLANNED, addedAtMillis = now, updatedAtMillis = now,
                    ),
                )
            }
            ImportedBook(hash, doc.title, alreadyThere)
        } finally {
            part.deleteQuietly()
        }
    }

    override suspend fun series(hash: String): Series {
        val file = file(hash)
        val format = formatOfCopy(file)
        val doc = if (file.isFile() && format != null) withContext(library.ioDispatcher) { runCatching { openBookFile(file, format).use { it.document } }.getOrNull() } else null
        if (doc == null) return Series(id = hash, title = db.tracked().get(LOCAL_SOURCE, hash)?.title.orEmpty(), url = "", type = ContentType.BOOK, sections = emptyList())
        return Series(
            id = hash,
            title = doc.title,
            url = "",
            poster = null,
            description = doc.description,
            creator = doc.authors.takeIf { it.isNotEmpty() }?.let { CreatorRef(id = "", name = it.joinToString()) },
            type = ContentType.BOOK,
            sections = listOf(Section(id = "book", title = doc.title, number = 1, entryCount = 1)),
        )
    }

    override suspend fun entry(hash: String): Item {
        val title = db.tracked().get(LOCAL_SOURCE, hash)?.title.orEmpty()
        return Item(
            id = hash,
            type = ContentType.BOOK,
            title = title,
            url = "",
            entry = EntryRef(seriesId = hash, seriesTitle = title, sectionId = "book", section = 1, number = 1.0),
        )
    }

    override fun hasCopy(hash: String): Boolean = file(hash).isFile()

    override suspend fun removeCopy(hash: String) {
        withContext(library.ioDispatcher) { file(hash).deleteQuietly() }
    }

    override suspend fun prune(): Unit = withContext(library.ioDispatcher) {
        val files = booksDir.children()
        val cutoff = library.clock() - STALE_PART_MILLIS
        for (f in files) {
            if (!f.isFile()) continue
            val name = f.name
            val format = formatOfCopy(f)
            when {
                // why: .epub copies were the only kind before, so any name still counts; the other extensions are common, so only a hash-shaped name is ours
                format != null -> {
                    val hash = name.removeSuffix("." + format.extension)
                    if ((format == BookFormat.EPUB || copyHash.matches(hash)) && db.tracked().get(LOCAL_SOURCE, hash) == null) f.deleteQuietly()
                }

                name.startsWith(PART_PREFIX) && name.endsWith(PART_SUFFIX) -> if (f.lastModifiedMillis() < cutoff) f.deleteQuietly()
            }
        }
    }

    override fun file(hash: String): Path = BookFormat.entries.map { booksDir / "$hash.${it.extension}" }.firstOrNull { it.isFile() } ?: (booksDir / "$hash.epub")

    override suspend fun open(source: String, itemId: String, title: String?): OpenedBook {
        library.streams.localBook(source, itemId)?.let { return it }
        return withContext(library.ioDispatcher) {
            if (source == LOCAL_SOURCE) {
                val file = file(itemId)
                if (!file.isFile()) throw BookNotOnDevice(itemId)
                return@withContext openBookFile(file, formatOfCopy(file) ?: BookFormat.EPUB)
            }
            val dir = (library.cacheDir / "books").apply { mkdirs() }
            val key = cacheKey(source, itemId)
            cachedBook(dir, key, itemId, title) ?: openFromSource(source, itemId, title, dir, key)
        }
    }

    private suspend fun openFromSource(source: String, itemId: String, title: String?, dir: Path, key: String): OpenedBook {
        val content = library.sourceCalls.callSource(source) { rt -> if (!rt.hasBook()) throw BookUnsupported(source) else rt.book(itemId) }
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
        writeHtmlBook(dir, key, html, content.baseUrl, content.headers)
        return htmlBook(html, content.baseUrl, content.headers, title, itemId)
    }

    // why: the file is renamed into place only when whole, so a half download never reads as a cached book; a cancelled fetch keeps its part for the retry
    internal suspend fun fetchBookEpub(source: String, url: String, headers: Map<String, String>, target: Path, maxBytes: Long = MAX_EPUB_BYTES) {
        val part = (target.toString() + ".part").toPath()
        val client = library.sourceRelay.proxyFor(source)?.http ?: library.http
        try {
            fetchTo(client, url, headers, part, library.ioDispatcher) { done, total ->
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

    override val fontsDir: Path get() = (booksDir.parent ?: booksDir) / "custom-fonts"

    override fun fontFile(ref: String): Path? = parseCustomFontRef(ref)?.let { fontsDir / (it + FONT_SUFFIX) }?.takeIf { it.isFile() }

    override suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String = withContext(library.ioDispatcher) {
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
}
