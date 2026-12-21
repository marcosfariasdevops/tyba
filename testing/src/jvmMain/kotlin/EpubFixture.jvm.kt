package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toJavaLocalDateTime
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private val TEST_EPUB_ENTRY_TIME: LocalDateTime = LocalDateTime(2020, 1, 1, 0, 0)

// why: a ZipEntry with no time takes the clock's, so two calls a 2-second tick apart gave different bytes and a different book hash (#518)
private fun entry(name: String) = ZipEntry(name).apply { timeLocal = TEST_EPUB_ENTRY_TIME.toJavaLocalDateTime() }

internal actual fun epubZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        entries.forEachIndexed { i, (name, data) ->
            zip.putNextEntry(
                entry(name).apply {
                    if (i == 0) {
                        method = ZipEntry.STORED
                        size = data.size.toLong()
                        compressedSize = data.size.toLong()
                        crc = CRC32().apply { update(data) }.value
                    }
                },
            )
            zip.write(data)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}
