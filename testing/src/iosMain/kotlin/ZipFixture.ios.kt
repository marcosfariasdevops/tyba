package io.gitlab.marcosfariasdev.tyba.testing

import okio.Buffer
import okio.GzipSink
import okio.buffer
import okio.use

private const val LOCAL_ENTRY = 0x04034b50
private const val DIRECTORY_ENTRY = 0x02014b50
private const val END = 0x06054b50
private const val VERSION = 20
private const val STORED = 0
private const val DEFLATED = 8
private const val GZIP_HEADER_BYTES = 10L
private const val GZIP_TRAILER_BYTES = 8L

/** 2020-01-01 00:00 as a zip writes it: a day, then a time of 0. */
private const val ENTRY_DATE = (40 shl 9) or (1 shl 5) or 1

private class Packed(val method: Int, val crc: Int, val data: ByteArray)

// why: a gzip stream is the raw deflate stream a zip entry holds, between a header and the checksum a zip entry needs too
private fun pack(data: ByteArray, stored: Boolean): Packed {
    val gzip = Buffer()
    GzipSink(gzip).buffer().use { it.write(data) }
    gzip.skip(GZIP_HEADER_BYTES)
    val deflated = gzip.readByteArray(gzip.size - GZIP_TRAILER_BYTES)
    val crc = gzip.readIntLe()
    return if (stored) Packed(STORED, crc, data) else Packed(DEFLATED, crc, deflated)
}

/** The zip of [entries] (name, content) in order, deflated but for the first one when [firstStored]. It gives the same bytes for the same entries. */
public fun zipBytes(entries: List<Pair<String, ByteArray>>, firstStored: Boolean = false): ByteArray {
    val out = Buffer()
    val directory = Buffer()
    entries.forEachIndexed { i, (name, data) ->
        val offset = out.size.toInt()
        val packed = pack(data, stored = firstStored && i == 0)
        fun Buffer.common() = writeShortLe(VERSION).writeShortLe(0).writeShortLe(packed.method).writeShortLe(0).writeShortLe(ENTRY_DATE)
            .writeIntLe(packed.crc).writeIntLe(packed.data.size).writeIntLe(data.size).writeShortLe(name.encodeToByteArray().size).writeShortLe(0)
        out.writeIntLe(LOCAL_ENTRY).common().writeUtf8(name).write(packed.data)
        directory.writeIntLe(DIRECTORY_ENTRY).writeShortLe(VERSION).common()
        // no comment, the first disk, no attributes
        directory.writeShortLe(0).writeShortLe(0).writeShortLe(0).writeIntLe(0).writeIntLe(offset).writeUtf8(name)
    }
    val start = out.size.toInt()
    val length = directory.size.toInt()
    out.writeAll(directory)
    out.writeIntLe(END).writeShortLe(0).writeShortLe(0).writeShortLe(entries.size).writeShortLe(entries.size)
    return out.writeIntLe(length).writeIntLe(start).writeShortLe(0).readByteArray()
}
