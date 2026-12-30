package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openZip
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.size
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.use
import kotlin.concurrent.Volatile

internal const val MAX_EPUB_BYTES: Long = 100L * 1024 * 1024

internal const val MAX_ENTRIES: Int = 10_000

private const val READ_CHUNK = 64L * 1024

private val ZIP_ROOT = "/".toPath()

/** Reads [source] whole; [BookRejected] with TOO_LARGE once it passes [max] bytes. */
private fun Source.readCapped(max: Long): ByteArray {
    val out = Buffer()
    while (true) {
        if (read(out, READ_CHUNK) < 0) return out.readByteArray()
        if (out.size > max) throw BookRejected(BookRejection.TOO_LARGE, "a resource is larger than $max bytes")
    }
}

/** The bytes of the entry [name] of this zip; [BookRejected] with TOO_LARGE past [max] and BROKEN when it cannot be read. */
internal fun FileSystem.readEntry(name: String, max: Long): ByteArray = try {
    source(ZIP_ROOT / name).use { it.readCapped(max) }
} catch (e: IOException) {
    throw BookRejected(BookRejection.BROKEN, "unreadable entry $name: ${e.message}", e)
} catch (e: IllegalStateException) {
    throw BookRejected(BookRejection.BROKEN, "unreadable entry $name: ${e.message}", e)
} catch (e: IllegalArgumentException) {
    // why: Okio 3.18 and later refuse an entry that claims a negative size this way
    throw BookRejected(BookRejection.BROKEN, "unreadable entry $name: ${e.message}", e)
}

internal fun missingEntry(name: String) = BookRejected(BookRejection.BROKEN, "missing entry $name")

// why: Okio reads a zip's central directory once and opens the file again for each entry, so the closed flag keeps the old contract that reads after close fail;
// it also means a copy deleted while its book is open fails the next chapter read as BROKEN (and an image read as null), where an open ZipFile read on
internal class FileZip(path: Path) : ZipSource {
    private val zip: FileSystem
    private val sizes: Map<String, Long?>

    @Volatile private var closed = false

    init {
        if (path.size() > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
        zip = try {
            if (fileZipEntryCount(path) > MAX_ENTRIES) throw BookRejected(BookRejection.TOO_LARGE, "more than $MAX_ENTRIES entries")
            path.openZip()
        } catch (e: IOException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        }
        val entries = try {
            zip.listRecursively(ZIP_ROOT).toList()
        } catch (e: IOException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        }
        sizes = entries.mapNotNull { p -> zip.metadataOrNull(p)?.takeIf { it.isRegularFile }?.let { p.relativeTo(ZIP_ROOT).toString() to it.size?.takeIf { s -> s >= 0 } } }.toMap()
    }

    override val names: Set<String> get() = sizes.keys

    override fun size(name: String): Long? {
        if (closed) throw BookRejected(BookRejection.BROKEN, "the archive is closed")
        return sizes[name]
    }

    override fun read(name: String, max: Long): ByteArray {
        if (closed) throw BookRejected(BookRejection.BROKEN, "the archive is closed")
        if (name !in sizes) throw missingEntry(name)
        return zip.readEntry(name, max)
    }

    override fun close() {
        closed = true
    }
}

/** Opens the EPUB at [path]; the package reads from the file until [EpubPackage.close]. Throws [BookRejected] for a file it refuses. */
public fun openEpubPackage(path: Path): EpubPackage = openZippedEpub(FileZip(path), path.name)
