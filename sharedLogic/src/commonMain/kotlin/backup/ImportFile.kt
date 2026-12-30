package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.Buffer
import okio.FileSystem
import okio.GzipSource
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import okio.buffer
import okio.openZip
import okio.use
import kotlin.random.Random

/** The largest SQLite database an import opens; it stays on the disk, so this is more than a text may have. */
internal const val IMPORT_MAX_DATABASE_BYTES: Long = 256L * 1024 * 1024

private const val HEAD_BYTES = 8 * 1024
private const val COPY_BYTES = 64L * 1024
private const val BYTES_PER_MB = 1024L * 1024
private val zipHeader = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)
private val databaseHeader = "SQLite format 3\u0000".encodeToByteArray()
private val zipRoot = "/".toPath()

/**
 * A file of another app as an [ImportFormat] sees it: what it is, by its first bytes, and its text, zip entries and databases, never more
 * than the limits. The file is untrusted, so whatever is wrong with it is one of two refusals: [BackupRejected] when something in it is too
 * large, IllegalArgumentException when it is damaged, or lacks what is asked for. Close it: a zip and a database wait in temporary files.
 */
internal class ImportFile(
    private val bytes: ByteArray,
    // why: a text is held whole next to what it decodes to, as a Mihon backup is
    private val maxTextBytes: Long = MIHON_MAX_BYTES.toLong(),
    private val maxDatabaseBytes: Long = IMPORT_MAX_DATABASE_BYTES,
    /** What the file is called, for a format that names something after it. */
    val name: String = "",
) : AutoCloseable {
    private val stem = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "import-${Random.nextLong().toULong()}"
    private var archive: Path? = null

    val isZip: Boolean = startsWith(zipHeader)
    val isDatabase: Boolean = startsWith(databaseHeader)

    /** The start of a text file, without a byte order mark or leading blanks; empty for a zip or a database. */
    val head: String = if (isZip || isDatabase) "" else bytes.decodeToString(0, minOf(bytes.size, HEAD_BYTES)).removePrefix(BOM).trimStart()

    /** The paths of the files in a zip, such as `history/watch-history.json`; empty for anything else, a damaged zip included. */
    val entries: Set<String> by lazy {
        if (isZip) {
            try {
                systemFileSystem().openZip(archive()).use { zip ->
                    zip.listRecursively(zipRoot).filter { zip.metadataOrNull(it)?.isRegularFile == true }.map { it.relativeTo(zipRoot).toString() }.toSet()
                }
            } catch (ignored: IOException) {
                emptySet()
            }
        } else {
            emptySet()
        }
    }

    private fun startsWith(header: ByteArray): Boolean = bytes.size >= header.size && header.indices.all { bytes[it] == header[it] }

    /** The text of the file, or of the zip entry [entry]. */
    fun text(entry: String? = null): String {
        if (entry == null) {
            if (bytes.size > maxTextBytes) throw tooLarge("The file", maxTextBytes)
            return bytes.decodeToString()
        }
        return reading {
            val out = Buffer()
            unpack(entry, maxTextBytes, out)
            out.readUtf8()
        }
    }

    /** What [read] gives for the SQLite database that the file is, or that is its zip entry [entry]; opened read-only. */
    fun <T> database(entry: String? = null, read: (SQLiteConnection) -> T): T {
        val file = "$stem.db".toPath()
        try {
            return reading {
                systemFileSystem().sink(file).buffer().use { out ->
                    if (entry == null) {
                        if (bytes.size > maxDatabaseBytes) throw tooLarge("The file", maxDatabaseBytes)
                        out.write(bytes)
                    } else {
                        unpack(entry, maxDatabaseBytes, out)
                    }
                }
                val connection = BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READONLY)
                try {
                    read(connection)
                } finally {
                    connection.close()
                }
            }
        } finally {
            // why: SQLite leaves the last two beside a database in WAL mode that it opened read-only
            for (end in listOf("", "-wal", "-shm")) runCatching { systemFileSystem().delete("$file$end".toPath(), mustExist = false) }
        }
    }

    // why: Okio opens a zip only from a file system
    private fun archive(): Path = archive ?: "$stem.zip".toPath().also { file ->
        archive = file
        systemFileSystem().write(file) { write(bytes) }
    }

    // why: one entry of a small zip could unpack to fill the memory or the disk
    private fun unpack(entry: String, max: Long, out: Sink) {
        require(isZip) { "not a zip file" }
        systemFileSystem().openZip(archive()).use { zip ->
            val path = zipRoot / entry
            require(zip.metadataOrNull(path)?.isRegularFile == true) { "$entry not found in zip" }
            zip.source(path).use { input ->
                val chunk = Buffer()
                var total = 0L
                while (true) {
                    val n = input.read(chunk, COPY_BYTES)
                    if (n < 0) break
                    total += n
                    if (total > max) throw tooLarge(entry, max)
                    out.write(chunk, n)
                }
            }
        }
    }

    override fun close() {
        archive?.let { file -> runCatching { systemFileSystem().delete(file, mustExist = false) } }
        archive = null
    }
}

/** [bytes], or what they unpack to when they are gzip, as the export of MyAnimeList comes; a damaged one stays as it is, so no format knows it. */
internal fun ungzipped(bytes: ByteArray, maxBytes: Long = MIHON_MAX_BYTES.toLong()): ByteArray {
    if (bytes.size < 2 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return bytes
    val out = Buffer()
    return try {
        GzipSource(Buffer().write(bytes)).use { input ->
            while (input.read(out, COPY_BYTES) >= 0) if (out.size > maxBytes) throw tooLarge("The file", maxBytes)
        }
        out.readByteArray()
    } catch (ignored: IOException) {
        bytes
    }
}

private fun tooLarge(what: String, max: Long) = BackupRejected("$what is larger than ${max / BYTES_PER_MB} MB")

// why: a truncated archive or a file that is no database must read as a refused import, not as an I/O or SQLite crash
private inline fun <T> reading(block: () -> T): T = try {
    block()
} catch (e: IOException) {
    throw IllegalArgumentException("the file is damaged or of another kind", e)
} catch (e: SQLiteException) {
    throw IllegalArgumentException("the file is damaged or of another kind", e)
}
