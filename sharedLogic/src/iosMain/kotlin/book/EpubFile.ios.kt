package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.BufferedSource
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

private const val END_RECORD_BYTES = 22
private const val COUNT_OFFSET = 10
private val END_SIGNATURE = byteArrayOf(0x50, 0x4b, 0x05, 0x06)

/** The longest tail of a zip that can hold its end record: the record and the longest comment. */
internal const val ZIP_TAIL_BYTES: Int = END_RECORD_BYTES + 0xffff

// why: Okio lists a tree of unique paths and adds implicit directories, while the limit counts records as written in the central directory
internal actual fun fileZipEntryCount(path: Path): Int = systemFileSystem().openReadOnly(path).use { file ->
    file.source(maxOf(0L, file.size() - ZIP_TAIL_BYTES)).buffer().use(::zipEntryCount)
}

/** The number of entries the end record in [tail], the last [ZIP_TAIL_BYTES] of a zip, declares; a Zip64 archive reads as 65535 or more. */
internal fun zipEntryCount(tail: BufferedSource): Int {
    val bytes = tail.readByteArray()
    for (at in bytes.size - END_RECORD_BYTES downTo 0) {
        if (END_SIGNATURE.indices.all { bytes[at + it] == END_SIGNATURE[it] }) return (bytes[at + COUNT_OFFSET].toInt() and 0xff) or ((bytes[at + COUNT_OFFSET + 1].toInt() and 0xff) shl 8)
    }
    throw IOException("no end of central directory")
}
