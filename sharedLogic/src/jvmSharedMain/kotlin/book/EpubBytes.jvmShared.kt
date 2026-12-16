package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import okio.IOException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

// why: Okio reads a zip only from a file system, and this one is held in memory, so the JDK's stream reader stays behind expect/actual
internal actual fun bytesZip(bytes: ByteArray): ZipSource = BytesZip(bytes)

private const val READ_CHUNK = 64 * 1024

private fun InputStream.readCapped(max: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(READ_CHUNK)
    while (true) {
        val n = read(buf)
        if (n < 0) return out.toByteArray()
        out.write(buf, 0, n)
        if (out.size() > max) throw BookRejected(BookRejection.TOO_LARGE, "a resource is larger than $max bytes")
    }
}

private class BytesZip(bytes: ByteArray) : ZipSource {
    private val files = HashMap<String, ByteArray>()
    override val names: Set<String> get() = files.keys

    init {
        if (bytes.size > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
        var total = 0L
        var count = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (++count > MAX_ENTRIES) throw BookRejected(BookRejection.TOO_LARGE, "more than $MAX_ENTRIES entries")
                    if (e.isDirectory) continue
                    val data = zip.readCapped(MAX_ENTRY_BYTES)
                    total += data.size
                    if (total > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the archive expands past 100 MB")
                    files[e.name] = data
                }
            }
        } catch (e: IOException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        }
    }

    override fun size(name: String): Long? = files[name]?.size?.toLong()

    override fun read(name: String, max: Long): ByteArray {
        val data = files[name] ?: throw missingEntry(name)
        if (data.size > max) throw BookRejected(BookRejection.TOO_LARGE, "$name is larger than $max bytes")
        return data
    }

    override fun close() = files.clear()
}
