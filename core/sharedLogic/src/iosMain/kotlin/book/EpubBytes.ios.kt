package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.openZipBytes
import okio.Buffer
import okio.IOException
import okio.Path.Companion.toPath
import okio.use

private const val READ_CHUNK = 64L * 1024
private val root = "/".toPath()

internal actual fun bytesZip(bytes: ByteArray): ZipSource = BytesZip(bytes)

private class BytesZip(bytes: ByteArray) : ZipSource {
    private val files = HashMap<String, ByteArray>()
    override val names: Set<String> get() = files.keys

    init {
        if (bytes.size > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
        try {
            unpack(bytes)
        } catch (e: IOException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        }
    }

    private fun unpack(bytes: ByteArray) {
        if (zipEntryCount(Buffer().write(bytes, maxOf(0, bytes.size - ZIP_TAIL_BYTES), minOf(bytes.size, ZIP_TAIL_BYTES))) > MAX_ENTRIES) {
            throw BookRejected(BookRejection.TOO_LARGE, "more than $MAX_ENTRIES entries")
        }
        val zip = openZipBytes(bytes)
        var total = 0L
        for (path in zip.listRecursively(root)) {
            if (zip.metadata(path).isDirectory) continue
            val data = Buffer()
            zip.source(path).use { source ->
                while (source.read(data, READ_CHUNK) >= 0) {
                    if (data.size > MAX_ENTRY_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "a resource is larger than $MAX_ENTRY_BYTES bytes")
                    if (total + data.size > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the archive expands past 100 MB")
                }
            }
            total += data.size
            files[path.relativeTo(root).toString()] = data.readByteArray()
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
