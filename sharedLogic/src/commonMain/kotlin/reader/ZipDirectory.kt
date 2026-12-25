package io.gitlab.marcosfariasdev.tyba.sharedlogic.reader

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.BufferedSource
import okio.FileHandle
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

private const val END_BYTES = 22
private const val END_SIGNATURE = 0x06054b50
private const val END_COUNT = 10L
private const val END_START = 16L
private const val LOCATOR_BYTES = 20
private const val LOCATOR_SIGNATURE = 0x07064b50
private const val LOCATOR_RECORD = 8L
private const val WIDE_SIGNATURE = 0x06064b50
private const val WIDE_COUNT = 32L
private const val WIDE_START = 48L
private const val ENTRY_SIGNATURE = 0x02014b50
private const val ENTRY_BYTES = 46
private const val ENTRY_LENGTHS = 28L
private const val ENTRY_AFTER_LENGTHS = 12L
private const val SHORT = 0xffffL
private const val COMMENT_MAX = 0xffff

/**
 * What a zip's list of entries costs to read: how many [entries] it says it has, its [bytes], and the [folders] in all of its
 * names with the bytes of their [paths].
 */
internal data class ZipDirectory(val entries: Long, val bytes: Long, val folders: Long, val paths: Long)

/**
 * Reads the list of entries of the zip [path] without keeping any of it, and stops once [enough] says so. Okio keeps the whole path of every folder
 * of every name, so a list that is small in the file can take up all of the memory. It finds the list where Okio does.
 */
internal fun zipDirectory(path: Path, enough: (ZipDirectory) -> Boolean): ZipDirectory = systemFileSystem().openReadOnly(path).use { file ->
    val (count, start) = file.listOfEntries()
    var read = ZipDirectory(count, 0, 0, 0)
    if (enough(read)) return read
    file.source(start).buffer().use { from ->
        for (i in 0 until count) {
            read = from.entry(read)
            if (enough(read)) return read
        }
    }
    return read
}

private fun BufferedSource.entry(before: ZipDirectory): ZipDirectory {
    if (readIntLe() != ENTRY_SIGNATURE) throw IOException("not an entry of a zip")
    skip(ENTRY_LENGTHS - Int.SIZE_BYTES)
    val name = readShortLe().toLong() and SHORT
    val rest = (readShortLe().toLong() and SHORT) + (readShortLe().toLong() and SHORT)
    skip(ENTRY_AFTER_LENGTHS)
    var folders = before.folders
    var paths = before.paths
    readByteArray(name).forEachIndexed { at, byte ->
        if (byte == '/'.code.toByte() || byte == '\\'.code.toByte()) {
            folders++
            paths += at
        }
    }
    skip(rest)
    return ZipDirectory(before.entries, before.bytes + ENTRY_BYTES + name + rest, folders, paths)
}

/** How many entries there are, and where their list starts. */
private fun FileHandle.listOfEntries(): Pair<Long, Long> {
    val size = size()
    val from = maxOf(0L, size - END_BYTES - COMMENT_MAX)
    val tail = source(from).buffer().use { it.readByteArray() }
    val at = (tail.size - END_BYTES downTo 0).firstOrNull { i -> END_SIGNATURE == tail.intLe(i) } ?: throw IOException("no end of the list of entries")
    val end = from + at
    val locator = end - LOCATOR_BYTES
    // why: not at 0, where Okio does not look either, so both read the same list
    if (locator > 0) {
        val record = source(locator).buffer().use { if (it.readIntLe() == LOCATOR_SIGNATURE) it.run { skip(LOCATOR_RECORD - Int.SIZE_BYTES).let { readLongLe() } } else null }
        if (record != null) return wide(record)
    }
    return source(end + END_COUNT).buffer().use {
        val count = it.readShortLe().toLong() and SHORT
        it.skip(END_START - END_COUNT - Short.SIZE_BYTES)
        count to (it.readIntLe().toLong() and 0xffffffffL)
    }
}

/** The same from the [record] of a zip whose numbers are past 32 bits. */
private fun FileHandle.wide(record: Long): Pair<Long, Long> = source(record).buffer().use {
    if (it.readIntLe() != WIDE_SIGNATURE) throw IOException("no wide end of the list of entries")
    it.skip(WIDE_COUNT - Int.SIZE_BYTES)
    val count = it.readLongLe()
    it.skip(WIDE_START - WIDE_COUNT - Long.SIZE_BYTES)
    count to it.readLongLe()
}

private fun ByteArray.intLe(at: Int): Int = (0 until Int.SIZE_BYTES).fold(0) { sum, i -> sum or ((this[at + i].toInt() and 0xff) shl (Byte.SIZE_BITS * i)) }
