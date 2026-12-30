@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic

import io.gitlab.marcosfariasdev.tyba.testing.zipBytes
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.posix.getenv
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream
import kotlin.random.Random

private const val OUT_BYTES = 65_536
private const val MILLIS_PER_SECOND = 1000.0

/** The widest window (15), and 16 for a gzip header and trailer, which zlib then checks. */
private const val GZIP_WINDOW_BITS = 15 + 16

private const val DIRECTORY_ENTRY = 0x02014b50
private const val END_BYTES = 22
private const val DIRECTORY_START_OFFSET = 16

/** The process starts in `/`, so `KmpPlugin` names the module's directory. */
internal actual fun testPath(name: String): Path = checkNotNull(getenv("TYBA_MODULE_DIR")?.toKString()) { "TYBA_MODULE_DIR is not set" }.toPath() / name

// why: nothing deletes it, since a test process has no exit hook here; it is in the simulator's own temporary directory
private fun fresh(prefix: String, suffix: String = ""): Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "$prefix${Random.nextLong().toULong()}$suffix"

internal actual fun tempDirectory(prefix: String): Path = fresh(prefix).also { FileSystem.SYSTEM.createDirectories(it) }

internal actual fun tempFile(prefix: String, suffix: String, exists: Boolean): Path = fresh(prefix, suffix).also { path ->
    FileSystem.SYSTEM.createDirectories(path.parent!!)
    if (exists) FileSystem.SYSTEM.write(path) {}
}

internal actual fun testZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray = zipBytes(entries)

/** The names in the directory of a zip that ends with no comment, as [testZipBytes] and the app write them. */
internal actual fun testZipEntryNames(bytes: ByteArray): List<String> {
    val start = Buffer().write(bytes, bytes.size - END_BYTES + DIRECTORY_START_OFFSET, Int.SIZE_BYTES).readIntLe()
    val directory = Buffer().write(bytes, start, bytes.size - start)
    return buildList {
        while (directory.readIntLe() == DIRECTORY_ENTRY) {
            // from the versions to the size
            directory.skip(24)
            val name = directory.readShortLe().toLong()
            val rest = directory.readShortLe() + directory.readShortLe()
            // from the disk to the offset
            directory.skip(12)
            add(directory.readUtf8(name))
            directory.skip(rest.toLong())
        }
    }
}

internal actual fun createSymbolicLink(link: Path, target: Path): Unit = FileSystem.SYSTEM.createSymlink(link, target)

internal actual fun setLastModified(path: Path, millis: Long) {
    val attributes = mapOf<Any?, Any?>(NSFileModificationDate to NSDate.dateWithTimeIntervalSince1970(millis / MILLIS_PER_SECOND))
    check(NSFileManager.defaultManager.setAttributes(attributes, ofItemAtPath = path.toString(), error = null)) { "no date set on $path" }
}

internal actual fun independentGunzipSize(bytes: ByteArray): Long = memScoped {
    val stream = alloc<z_stream>()
    val room = ByteArray(OUT_BYTES)
    check(inflateInit2_(stream.ptr, GZIP_WINDOW_BITS, ZLIB_VERSION, sizeOf<z_stream>().toInt()) == Z_OK)
    try {
        bytes.usePinned { input ->
            room.usePinned { output ->
                stream.next_in = input.addressOf(0).reinterpret()
                stream.avail_in = bytes.size.convert()
                do {
                    stream.next_out = output.addressOf(0).reinterpret()
                    stream.avail_out = OUT_BYTES.convert()
                    val status = inflate(stream.ptr, Z_NO_FLUSH)
                    check(status == Z_OK || status == Z_STREAM_END) { "inflate failed: $status" }
                } while (status != Z_STREAM_END)
            }
        }
        stream.total_out.toLong()
    } finally {
        inflateEnd(stream.ptr)
    }
}

internal actual fun survivableErrors(): List<Throwable> = listOf(NotImplementedError("test"))
