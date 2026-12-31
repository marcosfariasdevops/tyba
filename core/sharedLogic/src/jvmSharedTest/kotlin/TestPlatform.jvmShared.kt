package io.gitlab.marcosfariasdev.tyba.sharedlogic

import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.io.path.toPath

/** Gradle starts the test process in the module's directory. */
internal actual fun testPath(name: String): Path = name.toPath()

internal actual fun tempDirectory(prefix: String): Path = Files.createTempDirectory(prefix).also { it.toFile().deleteOnExit() }.toOkioPath()

internal actual fun tempFile(prefix: String, suffix: String, exists: Boolean): Path {
    val path = Files.createTempFile(prefix, suffix)
    if (!exists) Files.delete(path)
    path.toFile().deleteOnExit()
    return path.toOkioPath()
}

internal actual fun testZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        for ((name, bytes) in entries) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

internal actual fun testZipEntryNames(bytes: ByteArray): List<String> = ZipInputStream(bytes.inputStream()).use { zip ->
    generateSequence { zip.nextEntry }.map { it.name }.toList()
}

internal actual fun createSymbolicLink(link: Path, target: Path) {
    Files.createSymbolicLink(link.toFile().toPath(), target.toFile().toPath())
}

internal actual fun setLastModified(path: Path, millis: Long) {
    Files.setLastModifiedTime(path.toFile().toPath(), FileTime.fromMillis(millis))
}

internal actual fun independentGunzipSize(bytes: ByteArray): Long {
    var total = 0L
    GZIPInputStream(bytes.inputStream()).use { input ->
        val buf = ByteArray(65_536)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
        }
    }
    return total
}

internal actual fun survivableErrors(): List<Throwable> = listOf(StackOverflowError(), NoClassDefFoundError("test"))
