package io.gitlab.marcosfariasdev.tyba.sharedlogic

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import okio.Buffer
import okio.GzipSink
import okio.GzipSource
import okio.Path
import okio.buffer
import okio.use
import kotlin.time.Clock
import kotlin.time.Instant

/** A file the module keeps, by its path from the module's directory. */
internal expect fun testPath(name: String): Path

/** A fresh temporary directory; the JVM removes it when the tests end, and on iOS it stays in the simulator. */
internal expect fun tempDirectory(prefix: String = "tyba"): Path

/** A fresh temporary file path; [exists] false leaves it deleted, as a not-yet-created target. */
internal expect fun tempFile(prefix: String = "tyba", suffix: String = ".tmp", exists: Boolean = true): Path

internal expect fun testZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray

internal expect fun testZipEntryNames(bytes: ByteArray): List<String>

internal expect fun createSymbolicLink(link: Path, target: Path)

internal expect fun setLastModified(path: Path, millis: Long)

/** Decoded bytes of a gzip stream by the platform's own decoder (the JDK's, zlib on iOS), independent of the Okio one production uses. */
internal expect fun independentGunzipSize(bytes: ByteArray): Long

/** Errors that are no Exception and yet leave the process able to go on; a stack overflow is one on the JVM alone, since Kotlin/Native ends the process on it. */
internal expect fun survivableErrors(): List<Throwable>

/** The time of the device's clock. */
internal fun wallClockMillis(): Long = Clock.System.now().toEpochMilliseconds()

internal fun zipOf(vararg entries: Pair<String, String>): ByteArray = testZipBytes(entries.map { it.first to it.second.encodeToByteArray() })

/**
 * A ZIP of stored entries that give their size in a ZIP64 field, and their packed size and offset in the usual ones, as some tools write small
 * files too. The checksums are 0, which a reader that checks them refuses.
 */
internal fun zip64Of(vararg entries: Pair<String, String>): ByteArray {
    val out = Buffer()
    val directory = Buffer()
    entries.forEach { (name, text) ->
        val offset = out.size.toInt()
        val content = text.encodeToByteArray()
        out.writeIntLe(ZIP_LOCAL_ENTRY).zipEntry(content.size, content.size, name, extra = 0).writeUtf8(name).write(content)
        directory.writeIntLe(ZIP_DIRECTORY_ENTRY).writeShortLe(ZIP64_VERSION).zipEntry(content.size, -1, name, extra = 12)
        // no comment, the first disk, no attributes
        directory.writeShortLe(0).writeShortLe(0).writeShortLe(0).writeIntLe(0).writeIntLe(offset).writeUtf8(name)
        directory.writeShortLe(1).writeShortLe(Long.SIZE_BYTES).writeLongLe(content.size.toLong())
    }
    val start = out.size.toInt()
    val length = directory.size.toInt()
    out.writeAll(directory)
    out.writeIntLe(ZIP_END).writeShortLe(0).writeShortLe(0).writeShortLe(entries.size).writeShortLe(entries.size)
    return out.writeIntLe(length).writeIntLe(start).writeShortLe(0).readByteArray()
}

/** What the header of an entry and its line in the directory share: from the version that can read it to the length of its extra field. */
private fun Buffer.zipEntry(packed: Int, size: Int, name: String, extra: Int): Buffer = writeShortLe(ZIP64_VERSION).writeShortLe(0).writeShortLe(0).writeShortLe(0).writeShortLe(0)
    .writeIntLe(0).writeIntLe(packed).writeIntLe(size).writeShortLe(name.encodeToByteArray().size).writeShortLe(extra)

private const val ZIP_LOCAL_ENTRY = 0x04034b50
private const val ZIP_DIRECTORY_ENTRY = 0x02014b50
private const val ZIP_END = 0x06054b50
private const val ZIP64_VERSION = 45

internal fun gzipOf(text: String): ByteArray = gzipBytes(text.encodeToByteArray())

internal fun gzipBytes(bytes: ByteArray): ByteArray {
    val out = Buffer()
    GzipSink(out).buffer().use { it.write(bytes) }
    return out.readByteArray()
}

internal fun gunzipBytes(bytes: ByteArray): ByteArray {
    val out = Buffer()
    GzipSource(Buffer().write(bytes)).buffer().use { out.writeAll(it) }
    return out.readByteArray()
}

internal fun gunzipText(bytes: ByteArray): String = gunzipBytes(bytes).decodeToString()

private val RFC_DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val RFC_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** [millis] as an RFC 1123 GMT feed date, as the parser reads it. */
internal fun rfc1123(millis: Long): String {
    val t = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC)
    fun two(n: Int) = n.toString().padStart(2, '0')
    return RFC_DAYS[t.dayOfWeek.ordinal] + ", " + two(t.day) + " " + RFC_MONTHS[t.month.ordinal] + " " + t.year + " " +
        two(t.hour) + ":" + two(t.minute) + ":" + two(t.second) + " GMT"
}
