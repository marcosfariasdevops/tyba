package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import okio.FileHandle
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.openZip

private val archive = "/archive.zip".toPath()

/** The zip in [bytes] as a file system; throws [okio.IOException] when it is none. Okio does not check an entry's CRC. */
// why: Okio opens a zip only from a file, so this gives it one file whose content is the array
internal fun openZipBytes(bytes: ByteArray): FileSystem = object : ForwardingFileSystem(SYSTEM) {
    override fun openReadOnly(file: Path): FileHandle = BytesHandle(bytes)
}.openZip(archive)

private class BytesHandle(private val bytes: ByteArray) : FileHandle(readWrite = false) {
    override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int): Int {
        if (fileOffset < 0 || fileOffset >= bytes.size) return -1
        val count = minOf(byteCount.toLong(), bytes.size - fileOffset).toInt()
        bytes.copyInto(array, arrayOffset, fileOffset.toInt(), fileOffset.toInt() + count)
        return count
    }

    override fun protectedSize(): Long = bytes.size.toLong()

    override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) = error("read-only")

    override fun protectedFlush() = Unit

    override fun protectedResize(size: Long) = error("read-only")

    override fun protectedClose() = Unit
}
