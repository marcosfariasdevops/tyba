package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CACHE_KEEP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.DigestAlgorithm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.newDigest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.undoOnFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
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

/** A line of a local book's table of contents. [offset] is where it starts in the book's text, which is also where the reader opens. */
public data class BookContentsEntry(val title: String, val depth: Int, val offset: Int)

/** What the page of a local book shows: its [series] and the [contents] its file lists, empty when it lists none. */
public data class LocalBook(val series: Series, val contents: List<BookContentsEntry> = emptyList())

/**
 * Books opened from this device and the reader's files (docs/reader.md): the copies of local books in [BooksDir], the book file
 * cache, opening any book entry, and the fonts imported for the reader. A local book's work is a tracked row of [LOCAL_SOURCE].
 */
public interface LocalBookRepository {
    /**
     * Copies an EPUB, FB2, Markdown or text file into [BooksDir] named by the SHA-256 of its bytes with the extension of its format
     * (found from the content; [fileName] only settles text against Markdown), checks it opens, and adds its work to the library as a tracked
     * work (Planned) of [LOCAL_SOURCE] (docs/reader.md). The app keeps no reference to where it came from. Throws [BookRejected] for DRM, fixed
     * layout or a broken file, leaving nothing behind.
     */
    public suspend fun importBook(input: Source, fileName: String? = null): ImportedBook

    /** The page of a local book: from the copy when it is there, else from the tracked row's title with no sections and no contents. */
    public suspend fun work(hash: String): LocalBook

    /** The one entry of a local book. */
    public suspend fun entry(hash: String): Item

    /** Whether the copy of the local book [hash] is in app storage. */
    public fun hasCopy(hash: String): Boolean

    /** Deletes the copy of [hash]; the tracked row and the history stay. */
    public suspend fun removeCopy(hash: String)

    /**
     * Deletes the copies whose work left the library, the import leftovers older than a day and the reading copies of an earlier run, touching
     * nothing else in [BooksDir]; and the cached books of sources not opened for [CACHE_KEEP_MILLIS].
     */
    public suspend fun prune()

    /** The stored copy of the local book [hash], whatever its format; the path an EPUB copy would have when there is none. */
    public fun file(hash: String): Path

    /**
     * Opens the entry as a ready book: a finished download, for [LOCAL_SOURCE] the copy in app storage, the file cache, then the extension's book() (docs/reader.md).
     * [title] names a one-chapter HTML book when its markup has no heading.
     */
    public suspend fun open(source: String, itemId: String, title: String? = null): OpenedBook

    /** Where the imported fonts live: beside [BooksDir], never inside it, so pruning books cannot touch them. */
    public val fontsDir: Path

    /** The stored file of [ref], or null when [ref] is not a [customFontRef] or this device does not have the file (it was imported elsewhere). */
    public fun fontFile(ref: String): Path?

    /**
     * Copies [bytes] into [fontsDir] named by their SHA-256 and returns the [customFontRef]; the same file twice is stored once. [loads] is the
     * platform's check that the stored file really loads as a font; a file that fails it is removed again. Throws [InvalidFont] for either failure.
     */
    public suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String
}

private const val BOOK_CACHE_DIR = "books"
private const val PART_PREFIX = "import-"
private const val READING_PREFIX = "reading-"
private const val PART_SUFFIX = ".part"
private const val STALE_PART_MILLIS = 24L * 60 * 60 * 1000
private const val COPY_BUFFER = 64L * 1024
private const val FONT_SUFFIX = ".font"
private const val USED_SUFFIX = ".used"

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
    return Copied(digest.finish().toHexString(), head.readByteArray())
}

/**
 * [LocalBookRepository] over [booksDir], the book file cache in [cacheDir] and the tracked rows of [LOCAL_SOURCE]; a source's book comes from a
 * finished download ([streams]), else through [sourceCalls], fetched with [http] or the client of the paired device [relay] routes the source to.
 */
internal class RoomLocalBookRepository(
    private val tracked: TrackedDao,
    private val streams: StreamRepository,
    private val sourceCalls: SourceCalls,
    private val relay: SourceRelay,
    private val http: HttpClient,
    /** [BooksDir]. */
    private val booksDir: Path,
    /** [CacheDir]. */
    private val cacheDir: Path,
    /** [IoDispatcher]. */
    private val ioDispatcher: CoroutineDispatcher,
    /** [Clock]. */
    private val clock: () -> Long,
) : LocalBookRepository {
    private val startedAt = clock()

    override suspend fun importBook(input: Source, fileName: String?): ImportedBook = withContext(ioDispatcher) {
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
            if (tracked.get(LOCAL_SOURCE, hash) == null) {
                val now = clock()
                tracked.upsert(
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

    override suspend fun work(hash: String): LocalBook {
        val file = file(hash)
        val format = formatOfCopy(file)
        val doc = if (file.isFile() && format != null) withContext(ioDispatcher) { runCatching { openBookFile(file, format).use { it.document } }.getOrNull() } else null
        if (doc == null) return LocalBook(Series(id = hash, title = tracked.get(LOCAL_SOURCE, hash)?.title.orEmpty(), url = "", type = ContentType.BOOK, sections = emptyList()))
        val series = Series(
            id = hash,
            title = doc.title,
            url = "",
            poster = null,
            description = doc.description,
            creator = doc.authors.takeIf { it.isNotEmpty() }?.let { CreatorRef(id = "", name = it.joinToString()) },
            type = ContentType.BOOK,
            sections = listOf(Section(id = "book", title = doc.title, number = 1, entryCount = 1)),
        )
        return LocalBook(series, doc.toc.map { BookContentsEntry(it.title, it.depth, doc.offsetOf(BookPosition(it.chapter, it.block))) })
    }

    override suspend fun entry(hash: String): Item {
        val title = tracked.get(LOCAL_SOURCE, hash)?.title.orEmpty()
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
        withContext(ioDispatcher) { file(hash).deleteQuietly() }
    }

    override suspend fun prune(): Unit = withContext(ioDispatcher) {
        pruneCachedBooks()
        val files = booksDir.children()
        val cutoff = clock() - STALE_PART_MILLIS
        for (f in files) {
            if (!f.isFile()) continue
            val name = f.name
            val format = formatOfCopy(f)
            when {
                // why: .epub copies were the only kind before, so any name still counts; the other extensions are common, so only a hash-shaped name is ours
                format != null -> {
                    val hash = name.removeSuffix("." + format.extension)
                    if ((format == BookFormat.EPUB || copyHash.matches(hash)) && tracked.get(LOCAL_SOURCE, hash) == null) f.deleteQuietly()
                }

                // why: the book of an earlier run is closed, and one opened in this run is newer
                name.startsWith(READING_PREFIX) -> if (f.lastModifiedMillis() < startedAt) f.deleteQuietly()

                name.startsWith(PART_PREFIX) && name.endsWith(PART_SUFFIX) -> if (f.lastModifiedMillis() < cutoff) f.deleteQuietly()
            }
        }
    }

    // why: a cached book is several files named by its key (the parts of a download included), so it stays or goes with the newest of them
    private fun pruneCachedBooks() {
        val before = clock() - CACHE_KEEP_MILLIS
        (cacheDir / BOOK_CACHE_DIR).children().filter { it.isFile() }
            .groupBy { it.name.substringBefore('.') }
            .values
            .filter { files -> files.all { it.lastModifiedMillis() < before } }
            .forEach { files -> files.forEach { it.deleteQuietly() } }
    }

    override fun file(hash: String): Path = BookFormat.entries.map { booksDir / "$hash.${it.extension}" }.firstOrNull { it.isFile() } ?: (booksDir / "$hash.epub")

    override suspend fun open(source: String, itemId: String, title: String?): OpenedBook {
        streams.localBook(source, itemId)?.let { return it }
        return withContext(ioDispatcher) {
            if (source == LOCAL_SOURCE) {
                val file = file(itemId)
                if (!file.isFile()) throw BookNotOnDevice(itemId)
                return@withContext openBookFile(file, formatOfCopy(file) ?: BookFormat.EPUB)
            }
            val dir = (cacheDir / BOOK_CACHE_DIR).apply { mkdirs() }
            val key = cacheKey(source, itemId)
            // why: reading a cached book changes no file, so this one says when it was last opened
            (dir / "$key$USED_SUFFIX").writeText(clock().toString())
            cachedBook(dir, key, itemId, title) ?: openFromSource(source, itemId, title, dir, key)
        }
    }

    private suspend fun openFromSource(source: String, itemId: String, title: String?, dir: Path, key: String): OpenedBook {
        sourceCalls.file(source, itemId)?.let { return openSavedOnce(it) }
        val content = sourceCalls.callSource(source) { rt -> if (!rt.hasBook()) throw BookUnsupported(source) else rt.book(itemId) }
        val epubUrl = content.epub
        if (epubUrl != null) {
            val epub = dir / "$key.epub"
            val headers = sourceCalls.webViewHeaders(source, content.headers, listOf(epubUrl))
            fetchBookEpub(source, epubUrl, headers, epub)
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

    /** Opens the book [from] from a copy that goes when it closes: nobody asked to keep it. One a crash left behind goes with [prune]. */
    private suspend fun openSavedOnce(from: SourceFile): OpenedBook {
        val format = BookFormat.entries.firstOrNull { it.extension == from.extension } ?: throw BookRejected(BookRejection.NOT_EPUB, "not a book")
        if (from.size > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the book is larger than $MAX_EPUB_BYTES bytes")
        booksDir.mkdirs()
        val file = booksDir / "$READING_PREFIX${Uuid.random()}$PART_SUFFIX"
        return undoOnFailure({ file.deleteQuietly() }) {
            from.save(file) {}
            openBookFile(file, format).closing { file.deleteQuietly() }
        }
    }

    // why: the file is renamed into place only when whole, so a half download never reads as a cached book; a cancelled fetch keeps its part for the retry
    internal suspend fun fetchBookEpub(source: String, url: String, headers: Map<String, String>, target: Path, maxBytes: Long = MAX_EPUB_BYTES) {
        val part = (target.toString() + ".part").toPath()
        val client = relay.proxyFor(source)?.http ?: http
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

    override val fontsDir: Path get() = (booksDir.parent ?: booksDir) / "custom-fonts"

    override fun fontFile(ref: String): Path? = parseCustomFontRef(ref)?.let { fontsDir / (it + FONT_SUFFIX) }?.takeIf { it.isFile() }

    override suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String = withContext(ioDispatcher) {
        if (bytes.size > MAX_FONT_BYTES || !isFontData(bytes)) throw InvalidFont()
        val hash = sha256Of(bytes).toHexString()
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
