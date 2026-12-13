package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.DigestAlgorithm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.newDigest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.lastModifiedMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openSink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.renameOver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.size
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.Path
import okio.Source
import okio.buffer
import okio.use
import kotlin.uuid.Uuid

/** A book file brought in from this device: its content [hash] (the series id), its [title], and whether the same bytes were already imported. */
public data class ImportedBook(val hash: String, val title: String, val alreadyThere: Boolean)

private const val PART_PREFIX = "import-"
private const val PART_SUFFIX = ".part"
private const val STALE_PART_MILLIS = 24L * 60 * 60 * 1000
private const val COPY_BUFFER = 64L * 1024

/**
 * Copies an EPUB, FB2, Markdown or text file into [Library.booksDir] named by the SHA-256 of its bytes with the extension of its format
 * (found from the content; [fileName] only settles text against Markdown), checks it opens, and adds its work to the library as a tracked
 * work (Planned) of [LOCAL_SOURCE] (docs/reader.md). The app keeps no reference to where it came from. Throws [BookRejected] for DRM, fixed
 * layout or a broken file, leaving nothing behind.
 */
public suspend fun Library.importLocalBook(input: Source, fileName: String? = null): ImportedBook = withContext(ioDispatcher) {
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
            val now = clock()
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

/** The series page of a local book: from the copy when it is there, else from the tracked row's title with no sections. */
public suspend fun Library.localBookSeries(hash: String): Series {
    val file = localBookFile(hash)
    val format = formatOfCopy(file)
    val doc = if (file.isFile() && format != null) withContext(ioDispatcher) { runCatching { openBookFile(file, format).use { it.document } }.getOrNull() } else null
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

/** The one entry of a local book. */
public suspend fun Library.localBookEntry(hash: String): Item {
    val title = db.tracked().get(LOCAL_SOURCE, hash)?.title.orEmpty()
    return Item(
        id = hash,
        type = ContentType.BOOK,
        title = title,
        url = "",
        entry = EntryRef(seriesId = hash, seriesTitle = title, sectionId = "book", section = 1, number = 1.0),
    )
}

/** Whether the copy of the local book [hash] is in app storage. */
public fun Library.hasLocalCopy(hash: String): Boolean = localBookFile(hash).isFile()

/** Deletes the copy of [hash]; the tracked row and the history stay. */
public suspend fun Library.removeLocalCopy(hash: String) {
    withContext(ioDispatcher) { localBookFile(hash).deleteQuietly() }
}

private val copyHash = Regex("[0-9a-f]{64}")

/** Deletes the copies whose work left the library and the import leftovers older than a day; touches nothing else in [Library.booksDir]. */
public suspend fun Library.pruneLocalBooks(): Unit = withContext(ioDispatcher) {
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
                if ((format == BookFormat.EPUB || copyHash.matches(hash)) && db.tracked().get(LOCAL_SOURCE, hash) == null) f.deleteQuietly()
            }

            name.startsWith(PART_PREFIX) && name.endsWith(PART_SUFFIX) -> if (f.lastModifiedMillis() < cutoff) f.deleteQuietly()
        }
    }
}
