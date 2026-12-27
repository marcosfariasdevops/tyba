package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.openZip

private val disk: FileSystem get() = systemFileSystem()

internal fun Path.isFile(): Boolean = disk.metadataOrNull(this)?.isRegularFile == true

internal fun Path.isDirectory(): Boolean = disk.metadataOrNull(this)?.isDirectory == true

internal fun Path.exists(): Boolean = disk.exists(this)

/** The file's size in bytes, 0 when it is not there. */
internal fun Path.size(): Long = disk.metadataOrNull(this)?.size ?: 0L

internal fun Path.readText(): String = disk.read(this) { readUtf8() }

internal fun Path.readBytes(): ByteArray = disk.read(this) { readByteArray() }

/** Writes [bytes], replacing what is there. */
internal fun Path.writeBytes(bytes: ByteArray) = disk.write(this) { write(bytes) }

/** When the file last changed, in epoch milliseconds; 0 when it is not there or the platform does not say, like File.lastModified. */
internal fun Path.lastModifiedMillis(): Long = disk.metadataOrNull(this)?.lastModifiedAtMillis ?: 0L

/** The zip file at this path as a read-only file system; throws IOException when it is not one. */
internal fun Path.openZip(): FileSystem = disk.openZip(this)

/** Writes [text] as UTF-8, replacing what is there. */
internal fun Path.writeText(text: String) = disk.write(this) { writeUtf8(text) }

/** Creates this folder and the missing ones above it; true when it is a folder afterwards, false (never throws) when a file is in the way, like File.mkdirs. */
internal fun Path.mkdirs(): Boolean {
    try {
        disk.createDirectories(this, mustCreate = false)
    } catch (_: IOException) {
        // why: a file in the way is reported by the result below, as File.mkdirs does
    }
    return isDirectory()
}

/** The names of the entries in this folder, empty when it is not one. */
internal fun Path.children(): List<Path> = disk.listOrNull(this).orEmpty()

internal fun Path.openSource(): okio.Source = disk.source(this)

internal fun Path.openSink(append: Boolean): okio.Sink = if (append) disk.appendingSink(this, mustExist = false) else disk.sink(this)

/** Deletes a file or an empty folder; false when it is not there or cannot go (never throws). */
internal fun Path.deleteQuietly(): Boolean = exists() && try {
    disk.delete(this)
    true
} catch (_: IOException) {
    false
}

/** Deletes a file or a folder with all it holds; false when something stays (never throws). */
internal fun Path.deleteTree(): Boolean = !exists() || try {
    disk.deleteRecursively(this)
    true
} catch (_: IOException) {
    false
}

/** Moves this over [target] (same volume); false when the move fails. */
internal fun Path.renameOver(target: Path): Boolean = try {
    disk.atomicMove(this, target)
    true
} catch (_: IOException) {
    false
}

/**
 * [block]'s result; when it throws anything, [undo] runs first and the same exception goes on. A `return` out of [block] is not a failure.
 *
 * why: a copy that fails half way must leave nothing behind, and the failure still belongs to the caller, so the cleanup cannot be a catch
 * that names the exceptions; this runs [undo] for an exception, a cancellation and an Error alike and throws the same one again.
 */
internal inline fun <T> undoOnFailure(undo: () -> Unit, block: () -> T): T = runCatching(block).onFailure { undo() }.getOrThrow()

/**
 * [block]'s result, or null when what it reads is gone, damaged or of another shape.
 *
 * why: a stored file or value may come from an older version, a restored backup or a write that did not finish. Reading it throws an
 * [IOException], decoding it a SerializationException, which is an [IllegalArgumentException]; nothing else is expected, so nothing else is caught.
 */
internal inline fun <T : Any> readStoredOrNull(block: () -> T): T? = try {
    block()
} catch (_: IOException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

/** Copies this file to [target], replacing it and creating the folders above it. */
internal fun Path.copyFileTo(target: Path) {
    target.parent?.mkdirs()
    disk.copy(this, target)
}

/** Copies this file or folder (with all it holds) to [target], replacing files that are there. */
internal fun Path.copyTreeTo(target: Path) {
    if (isDirectory()) {
        target.mkdirs()
        children().forEach { it.copyTreeTo(target / it.name) }
    } else {
        copyFileTo(target)
    }
}

/** This path with symlinks resolved; a part that does not exist stays as written (like File.getCanonicalFile). */
internal fun Path.canonical(): Path = try {
    disk.canonicalize(this)
} catch (_: IOException) {
    parent?.canonical()?.let { it / name } ?: this
}

/** True when this is [base] or sits below it. */
internal fun Path.isUnder(base: Path): Boolean = generateSequence(this) { it.parent }.any { it == base }

// why: the index comes from a folder a restored backup may have filled, so a name that is not one plain file name is never opened
internal fun Path.plainChild(name: String): Path? = if (name.isNotEmpty() && name.toPath().name == name) this / name else null
