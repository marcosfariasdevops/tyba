package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

/** The device's own file system, which Okio does not offer to common code. */
internal expect fun crashDiagnosticsFileSystem(): FileSystem

/** The bytes of a zip holding each of [entries] (name, content) in order. */
internal expect fun zipEntriesToBytes(entries: List<Pair<String, ByteArray>>): ByteArray

internal fun FileSystem.isFile(path: Path): Boolean = metadataOrNull(path)?.isRegularFile == true

internal fun FileSystem.readText(path: Path): String = read(path) { readUtf8() }

internal fun FileSystem.writeText(path: Path, text: String) = write(path) { writeUtf8(text) }

internal fun FileSystem.appendText(path: Path, text: String) = appendingSink(path).buffer().use { it.writeUtf8(text) }

/** Deletes [path] and says nothing when it cannot, like `File.delete`. */
internal fun FileSystem.deleteQuietly(path: Path) {
    runCatching { delete(path, mustExist = false) }
}

/** The entries of [dir] that are regular files, or none when it is missing or unreadable. */
internal fun FileSystem.listFiles(dir: Path): List<Path> = runCatching { list(dir) }.getOrDefault(emptyList()).filter { isFile(it) }
