@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import okio.Buffer
import okio.Deflater
import okio.DeflaterSink
import okio.buffer
import okio.use
import platform.zlib.crc32

private const val LOCAL_HEADER = 0x04034b50
private const val CENTRAL_HEADER = 0x02014b50
private const val END_OF_DIRECTORY = 0x06054b50
private const val VERSION = 20
private const val UTF8_NAMES = 0x0800
private const val DEFLATED = 8
private const val DEFAULT_LEVEL = -1

// why: zip dates are DOS dates, which start on 1 January 1980
private const val DOS_EPOCH_DATE = 0x21

private class ZipRecord(val name: ByteArray, val crc: Int, val packed: Long, val size: Int, val offset: Long)

private fun crcOf(bytes: ByteArray): Int = if (bytes.isEmpty()) 0 else bytes.usePinned { crc32(0.convert(), it.addressOf(0).reinterpret(), bytes.size.convert()).toInt() }

private fun deflate(bytes: ByteArray): Buffer = Buffer().also { out ->
    DeflaterSink(out, Deflater(DEFAULT_LEVEL, true)).buffer().use { it.write(bytes) }
}

/** The fields a local header and a central one share, from the version to the length of the (absent) extra field. */
private fun Buffer.writeEntryFields(e: ZipRecord) {
    writeShortLe(VERSION).writeShortLe(UTF8_NAMES).writeShortLe(DEFLATED).writeShortLe(0).writeShortLe(DOS_EPOCH_DATE)
    writeIntLe(e.crc).writeIntLe(e.packed.toInt()).writeIntLe(e.size).writeShortLe(e.name.size).writeShortLe(0)
}

// why: Okio reads zips and does not write them
internal actual fun zipEntriesToBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = Buffer()
    val records = entries.map { (name, bytes) ->
        val packed = deflate(bytes)
        val record = ZipRecord(name.encodeToByteArray(), crcOf(bytes), packed.size, bytes.size, out.size)
        out.writeIntLe(LOCAL_HEADER).writeEntryFields(record)
        out.write(record.name).writeAll(packed)
        record
    }
    val directory = out.size
    for (r in records) {
        out.writeIntLe(CENTRAL_HEADER).writeShortLe(VERSION).writeEntryFields(r)
        // comment length, disk, internal and external attributes, offset of the local header
        out.writeShortLe(0).writeShortLe(0).writeShortLe(0).writeIntLe(0).writeIntLe(r.offset.toInt()).write(r.name)
    }
    val directorySize = out.size - directory
    out.writeIntLe(END_OF_DIRECTORY).writeShortLe(0).writeShortLe(0).writeShortLe(records.size).writeShortLe(records.size)
    out.writeIntLe(directorySize.toInt()).writeIntLe(directory.toInt()).writeShortLe(0)
    return out.readByteArray()
}
