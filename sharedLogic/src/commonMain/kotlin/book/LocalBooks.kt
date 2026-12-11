package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID

/** An EPUB brought in from this device: its content [hash] (the series id), its [title], and whether the same bytes were already imported. */
public data class ImportedBook(val hash: String, val title: String, val alreadyThere: Boolean)

private const val PART_PREFIX = "import-"
private const val PART_SUFFIX = ".part"
private const val STALE_PART_MILLIS = 24L * 60 * 60 * 1000
private const val COPY_BUFFER = 64 * 1024

/**
 * Copies an EPUB into [Library.booksDir] named by the SHA-256 of its bytes, checks it opens, and adds its work to the library as a tracked
 * work (Planned) of [LOCAL_SOURCE] (docs/reader.md). The app keeps no reference to where it came from. Throws [BookRejected] for DRM, fixed
 * layout or a broken file, leaving nothing behind.
 */
public suspend fun Library.importLocalBook(input: InputStream): ImportedBook = withContext(ioDispatcher) {
    booksDir.mkdirs()
    val part = File(booksDir, "$PART_PREFIX${UUID.randomUUID()}$PART_SUFFIX")
    try {
        val hash = streamToPart(input, part)
        val doc = openEpubPackage(part).use { readEpub(it) }
        val target = localBookFile(hash)
        val alreadyThere = target.isFile
        if (alreadyThere) part.delete() else check(part.renameTo(target)) { "could not store the book" }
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
        part.delete()
    }
}

private fun streamToPart(input: InputStream, part: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    DigestInputStream(input, digest).use { stream ->
        part.outputStream().use { out ->
            val buffer = ByteArray(COPY_BUFFER)
            var total = 0L
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
                out.write(buffer, 0, n)
            }
        }
    }
    return digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}

/** The series page of a local book: from the copy when it is there, else from the tracked row's title with no sections. */
public suspend fun Library.localBookSeries(hash: String): Series {
    val file = localBookFile(hash)
    val doc = if (file.isFile) withContext(ioDispatcher) { runCatching { openEpubPackage(file).use { readEpub(it) } }.getOrNull() } else null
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
public fun Library.hasLocalCopy(hash: String): Boolean = localBookFile(hash).isFile

/** Deletes the copy of [hash]; the tracked row and the history stay. */
public suspend fun Library.removeLocalCopy(hash: String) {
    withContext(ioDispatcher) { localBookFile(hash).delete() }
}

/** Deletes the copies whose work left the library and the import leftovers older than a day; touches nothing else in [Library.booksDir]. */
public suspend fun Library.pruneLocalBooks(): Unit = withContext(ioDispatcher) {
    val files = booksDir.listFiles() ?: return@withContext
    val cutoff = clock() - STALE_PART_MILLIS
    for (f in files) {
        if (!f.isFile) continue
        val name = f.name
        when {
            name.endsWith(".epub") -> if (db.tracked().get(LOCAL_SOURCE, name.removeSuffix(".epub")) == null) f.delete()
            name.startsWith(PART_PREFIX) && name.endsWith(PART_SUFFIX) -> if (f.lastModified() < cutoff) f.delete()
        }
    }
}
