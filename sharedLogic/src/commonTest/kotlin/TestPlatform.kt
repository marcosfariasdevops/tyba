package io.gitlab.marcosfariasdev.tyba.sharedlogic

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import okio.Buffer
import okio.GzipSink
import okio.GzipSource
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import kotlin.time.Instant

internal fun testPath(name: String): Path = name.toPath()

/** A fresh temporary directory, removed when the test JVM exits. */
internal expect fun tempDirectory(prefix: String = "tyba"): Path

/** A fresh temporary file path; [exists] false leaves it deleted, as a not-yet-created target. */
internal expect fun tempFile(prefix: String = "tyba", suffix: String = ".tmp", exists: Boolean = true): Path

internal expect fun testZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray

internal expect fun testZipEntryNames(bytes: ByteArray): List<String>

internal expect fun createSymbolicLink(link: Path, target: Path)

internal expect fun setLastModified(path: Path, millis: Long)

/** Decoded bytes of a gzip stream by the JDK decoder, independent of the Okio one production uses. */
internal expect fun independentGunzipSize(bytes: ByteArray): Long

internal fun zipOf(vararg entries: Pair<String, String>): ByteArray = testZipBytes(entries.map { it.first to it.second.encodeToByteArray() })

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
