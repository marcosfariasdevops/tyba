package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopDirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.currentDesktopDirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.useDesktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.remapDownloadPaths
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.Locale

internal const val MIGRATION_MARKER: String = ".migrated"
private const val MARKER_DONE = "done"
internal const val MARKER_PENDING = "pending "
private const val MARKER_DONE_LEFTOVERS = "done-leftovers "

/** Two lines, old root then new root: the next database open rewrites the stored download paths under the old root before DownloadManager starts. */
internal const val DATA_MOVE_MARKER: String = ".data-moved"

private const val LOCK_WAIT_MILLIS = 600_000L

/** Another start holds the migration lock and did not release it in time; opening any library now could lose data, so the start stops. */
internal class DataDirLockedException(message: String) : RuntimeException(message)

private val log = System.getLogger("tyba.migration")

private val atomicMoveFolder: (Path, Path) -> Unit = { from, to -> Files.move(from, to, StandardCopyOption.ATOMIC_MOVE) }

internal fun copyTreeNoFollow(from: File, to: File) {
    val src = from.toPath()
    val dst = to.toPath()
    Files.walkFileTree(
        src,
        object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.createDirectories(dst.resolve(src.relativize(dir)))
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                val target = dst.resolve(src.relativize(file))
                Files.createDirectories(target.parent)
                if (Files.isSymbolicLink(file)) {
                    Files.deleteIfExists(target)
                    Files.createSymbolicLink(target, Files.readSymbolicLink(file))
                } else {
                    Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS)
                }
                return FileVisitResult.CONTINUE
            }
        },
    )
}

/**
 * Moves an install's data from [legacy] to [target], once: try an atomic rename of the whole folder (instant on one volume); else copy into
 * a private sibling, check it against the original, write [MIGRATION_MARKER] into it (the fingerprint of what was copied), rename it into
 * place, remove [legacy] and mark the move done. [DATA_MOVE_MARKER] records the old and new roots before [legacy] goes. Returns true when
 * this call moved the data. It changes nothing and returns false when there is nothing to move or [target] already holds data; a failure
 * leaves [legacy] untouched (and is logged), so the next start tries again.
 *
 * A crash after the rename leaves a pending marker: the next start removes [legacy] only if it still matches that fingerprint, so a
 * library an older build wrote there later is never deleted. The old app must be closed: files that change while they are copied fail
 * the check. Starts are serialised by a lock file in the temp dir; one waits for it (bounded) and then sees what the first one did.
 */
internal fun migrateLegacyData(
    legacy: File?,
    target: File,
    copy: (File, File) -> Unit = ::copyTreeNoFollow,
    atomicMove: (Path, Path) -> Unit = atomicMoveFolder,
): Boolean = migrate(legacy, target, LOCK_WAIT_MILLIS, copy, atomicMove)

private fun migrate(legacy: File?, target: File, lockWaitMillis: Long, copy: (File, File) -> Unit, atomicMove: (Path, Path) -> Unit): Boolean {
    if (legacy == null || legacy.canonicalFile == target.canonicalFile) return false
    val marker = File(target, MIGRATION_MARKER)
    val pending = runCatching { marker.isFile && marker.readText().startsWith(MARKER_PENDING) }.getOrDefault(false)
    if (!legacy.isDirectory && !pending) return false
    val staging = File(target.parentFile, "${target.name}.migrating")
    return try {
        target.parentFile.mkdirs()
        val lockFile = migrationLockFile(target)
        var moved = false
        var settled = false
        FileChannel.open(lockFile.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            val lock = waitForLock(channel, lockWaitMillis, target)
            lock.use {
                moved = moveTree(legacy, target, staging, copy, atomicMove)
                settled = true
            }
        }
        if (settled) runCatching { Files.deleteIfExists(lockFile.toPath()) }
        moved
    } catch (e: IOException) {
        log.log(System.Logger.Level.WARNING, "Moving $legacy to $target failed; the library stays in $legacy and the move is retried at the next start", e)
        deleteTreeNoFollow(staging)
        false
    } catch (e: IllegalStateException) {
        log.log(System.Logger.Level.WARNING, "Moving $legacy to $target failed; the library stays in $legacy and the move is retried at the next start", e)
        deleteTreeNoFollow(staging)
        false
    }
}

internal fun migrationLockFile(target: File): File {
    val key = try {
        target.canonicalPath
    } catch (_: IOException) {
        target.absolutePath
    }
    val hash = sha256(key).take(16)
    return File(System.getProperty("java.io.tmpdir"), "tyba-$hash.migrate.lock")
}

// why: giving up must never fall back to the legacy folder, because the holder may still delete it after its snapshot check
private fun waitForLock(channel: FileChannel, waitMillis: Long, target: File): java.nio.channels.FileLock {
    val deadline = System.nanoTime() + waitMillis * 1_000_000
    while (true) {
        // why: inside one JVM a held lock throws instead of returning null
        val lock = try {
            channel.tryLock()
        } catch (_: java.nio.channels.OverlappingFileLockException) {
            null
        }
        if (lock != null) return lock
        if (System.nanoTime() > deadline) {
            log.log(System.Logger.Level.ERROR, "Another Tyba has been moving the library to $target for ${waitMillis / 1000} s")
            throw DataDirLockedException("Another Tyba is still moving the library to $target. Close it and start Tyba again.")
        }
        Thread.sleep(50)
    }
}

private fun moveTree(legacy: File, target: File, staging: File, copy: (File, File) -> Unit, atomicMove: (Path, Path) -> Unit): Boolean {
    val marker = File(target, MIGRATION_MARKER)
    if (marker.exists()) {
        finishInterruptedMove(legacy, target, marker)
        return false
    }
    // why: the cache dir sits inside the target on Windows and may exist before the first migration; it is rebuildable
    if (target.list().orEmpty().any { it != "Cache" }) return false
    if (!legacy.isDirectory) return false
    // why: a crash before the atomic rename leaves the markers it wrote inside the legacy folder; no move happened yet
    removeStaleLegacyMarkers(legacy)
    val before = snapshot(legacy)
    if (tryAtomicMove(legacy, target, before, atomicMove)) {
        restrictToOwner(target, directory = true)
        finishAfterMove(legacy, target, marker)
        return true
    }
    deleteTreeNoFollow(staging)
    // why: the staging folder becomes the data dir, so it is private before the first file is copied into it
    staging.mkdirs()
    restrictToOwner(staging, directory = true)
    copy(legacy, staging)
    check(snapshot(legacy) == before) { "$legacy changed while it was copied; is another Tyba still running?" }
    check(sameTree(legacy, staging)) { "the copy of $legacy differs from the original" }
    File(staging, MIGRATION_MARKER).writeText(MARKER_PENDING + fingerprint(before))
    deleteTreeNoFollow(target)
    Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
    finishAfterMove(legacy, target, marker)
    return true
}

private fun tryAtomicMove(legacy: File, target: File, before: Map<String, String>, atomicMove: (Path, Path) -> Unit): Boolean {
    if (target.exists()) {
        val leftovers = deleteTreeNoFollow(target)
        if (leftovers.isNotEmpty() || target.exists()) throw IOException("Could not clear the rebuildable cache in $target; left: ${leftovers.joinToString()}")
    }
    val legacyMarker = File(legacy, MIGRATION_MARKER)
    val legacyMoveMarker = File(legacy, DATA_MOVE_MARKER)
    var moved = false
    try {
        writeTextDurably(legacyMarker, MARKER_PENDING + fingerprint(before))
        writeDataMoveMarker(legacy, legacy, target)
        atomicMove(legacy.toPath(), target.toPath())
        moved = true
    } catch (_: AtomicMoveNotSupportedException) {
        // fall back to copying below
    } finally {
        if (!moved) {
            deleteQuietly(legacyMarker)
            deleteQuietly(legacyMoveMarker)
        }
    }
    return moved
}

private fun removeStaleLegacyMarkers(legacy: File) {
    deleteQuietly(File(legacy, MIGRATION_MARKER))
    deleteQuietly(File(legacy, DATA_MOVE_MARKER))
}

private fun deleteQuietly(file: File) {
    runCatching { Files.deleteIfExists(file.toPath()) }
}

private fun finishAfterMove(legacy: File, target: File, marker: File) {
    writeDataMoveMarkerIfAbsent(target, legacy, target)
    val leftovers = deleteTreeNoFollow(legacy)
    if (leftovers.isEmpty()) {
        marker.writeText(MARKER_DONE)
    } else {
        log.log(System.Logger.Level.WARNING, "Could not remove all of $legacy; left: ${leftovers.joinToString(", ")}")
        marker.writeText(MARKER_DONE_LEFTOVERS + fingerprint(snapshot(legacy)))
    }
}

private fun writeDataMoveMarkerIfAbsent(target: File, legacy: File, newRoot: File) {
    val marker = File(target, DATA_MOVE_MARKER)
    if (!marker.exists()) writeDataMoveMarker(target, legacy, newRoot)
}

private fun writeDataMoveMarker(dir: File, legacy: File, target: File) {
    writeTextDurably(File(dir, DATA_MOVE_MARKER), "${legacy.absolutePath}\n${target.absolutePath}\n")
}

private fun writeTextDurably(file: File, text: String) {
    file.parentFile?.mkdirs()
    FileOutputStream(file).use { out ->
        out.write(text.toByteArray(Charsets.UTF_8))
        out.flush()
        out.fd.sync()
    }
}

private fun finishInterruptedMove(legacy: File, target: File, marker: File) {
    val state = marker.readText()
    when {
        state.startsWith(MARKER_PENDING) -> {
            val stored = state.removePrefix(MARKER_PENDING)
            when {
                !legacy.exists() -> {
                    writeDataMoveMarkerIfAbsent(target, legacy, target)
                    marker.writeText(MARKER_DONE)
                }

                stored == fingerprint(snapshot(legacy)) -> finishAfterMove(legacy, target, marker)

                else -> {
                    writeDataMoveMarkerIfAbsent(target, legacy, target)
                    log.log(System.Logger.Level.WARNING, "$legacy holds files that were not part of the move to $target; they are left alone")
                }
            }
        }

        state.startsWith(MARKER_DONE_LEFTOVERS) -> {
            val stored = state.removePrefix(MARKER_DONE_LEFTOVERS)
            if (legacy.exists() && fingerprint(snapshot(legacy)) != stored) {
                log.log(System.Logger.Level.WARNING, "$legacy holds files that were not part of the move to $target; they are left alone")
            }
        }

        else -> {
            if (state != MARKER_DONE || legacy.exists()) {
                log.log(System.Logger.Level.WARNING, "$legacy holds files that were not part of the move to $target; they are left alone")
            }
        }
    }
}

private fun snapshot(dir: File): Map<String, String> {
    val root = dir.toPath()
    val out = sortedMapOf<String, String>()
    if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return out
    Files.walkFileTree(
        root,
        object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                val rel = relative(root, path)
                if (rel.isNotEmpty() && !isMigrationMarker(rel)) out[rel] = "dir"
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                val rel = relative(root, path)
                if (isMigrationMarker(rel)) return FileVisitResult.CONTINUE
                out[rel] = if (Files.isSymbolicLink(path)) {
                    "link:${Files.readSymbolicLink(path)}"
                } else {
                    "file:${Files.size(path)}:${Files.getLastModifiedTime(path).toMillis()}"
                }
                return FileVisitResult.CONTINUE
            }
        },
    )
    return out
}

private fun relative(root: Path, path: Path): String = root.relativize(path).toString().replace(File.separatorChar, '/')

private fun isMigrationMarker(rel: String): Boolean = rel == MIGRATION_MARKER || rel == DATA_MOVE_MARKER

internal fun legacyFingerprint(dir: File): String = fingerprint(snapshot(dir))

private fun fingerprint(snapshot: Map<String, String>): String = sha256(snapshot.toSortedMap().entries.joinToString("\n") { "${it.key}:${it.value}" })

private fun sha256(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(Locale.ROOT, it) }

private fun sameTree(a: File, b: File): Boolean {
    val left = entries(a)
    val right = entries(b)
    if (left.keys != right.keys) return false
    return left.all { (name, pathA) ->
        val pathB = right.getValue(name)
        val linkA = Files.isSymbolicLink(pathA)
        val linkB = Files.isSymbolicLink(pathB)
        when {
            linkA || linkB -> linkA && linkB && Files.readSymbolicLink(pathA) == Files.readSymbolicLink(pathB)

            Files.isDirectory(pathA, LinkOption.NOFOLLOW_LINKS) || Files.isDirectory(pathB, LinkOption.NOFOLLOW_LINKS) ->
                Files.isDirectory(pathA, LinkOption.NOFOLLOW_LINKS) && Files.isDirectory(pathB, LinkOption.NOFOLLOW_LINKS)

            else -> Files.mismatch(pathA, pathB) == -1L
        }
    }
}

private fun entries(dir: File): Map<String, Path> {
    val root = dir.toPath()
    val out = sortedMapOf<String, Path>()
    if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return out
    Files.walkFileTree(
        root,
        object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                val rel = relative(root, path)
                if (rel.isNotEmpty() && !isMigrationMarker(rel)) out[rel] = path
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                val rel = relative(root, path)
                if (!isMigrationMarker(rel)) out[rel] = path
                return FileVisitResult.CONTINUE
            }
        },
    )
    return out
}

private fun deleteTreeNoFollow(root: File): List<String> {
    val path = root.toPath()
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return emptyList()
    try {
        Files.walkFileTree(
            path,
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    try {
                        Files.deleteIfExists(file)
                    } catch (_: IOException) {
                        // reported below, from what is left
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    try {
                        Files.deleteIfExists(dir)
                    } catch (_: IOException) {
                        // reported below, from what is left
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    try {
                        Files.deleteIfExists(file)
                    } catch (_: IOException) {
                        // reported below, from what is left
                    }
                    return FileVisitResult.CONTINUE
                }
            },
        )
    } catch (_: IOException) {
        // reported below, from what is left
    }
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return emptyList()
    val left = runCatching { entries(root).keys.toList() }.getOrDefault(emptyList()).ifEmpty { listOf(root.name) }
    return left
}

/**
 * The folder to use for this run: [target], except while a library is still waiting in [legacy] (the move failed, or [target] already
 * holds other data and nothing is merged), so that no empty library is ever created beside one that was not moved.
 */
internal fun dataDirToUse(
    legacy: File?,
    target: File,
    copy: (File, File) -> Unit = ::copyTreeNoFollow,
    atomicMove: (Path, Path) -> Unit = atomicMoveFolder,
    lockWaitMillis: Long = LOCK_WAIT_MILLIS,
): File {
    migrate(legacy, target, lockWaitMillis, copy, atomicMove)
    // why: books or downloads alone are data too; the cache folder is rebuildable
    val legacyHasLibrary = legacy != null && legacy.list().orEmpty().any { it != "Cache" && it != MIGRATION_MARKER && it != DATA_MOVE_MARKER }
    val marker = File(target, MIGRATION_MARKER)
    if (legacy != null && legacyHasLibrary && !marker.exists()) {
        log.log(
            System.Logger.Level.WARNING,
            "Using the library in $legacy, which was not moved to $target (the move failed, or $target already holds other data and nothing is merged); to use $target instead, remove or move one of the two folders",
        )
        return legacy
    }
    if (legacy != null && legacyHasLibrary && !isRecordedLeftover(legacy, marker)) {
        log.log(System.Logger.Level.WARNING, "$legacy holds a library that was written after the move to $target; $target is used and $legacy is left alone")
    }
    return target
}

private fun isRecordedLeftover(legacy: File, marker: File): Boolean {
    val state = runCatching { marker.readText() }.getOrNull() ?: return false
    if (!state.startsWith(MARKER_DONE_LEFTOVERS)) return false
    return runCatching { fingerprint(snapshot(legacy)) == state.removePrefix(MARKER_DONE_LEFTOVERS) }.getOrDefault(false)
}

/** Moves data kept by an earlier version into the platform data dir, once, and fixes which folder [desktopDataDir] returns (the old one if the move failed); call before anything opens the data dir. A no-op on Linux. */
internal fun migrateDesktopData(
    dirs: DesktopDirs = currentDesktopDirs(),
    copy: (File, File) -> Unit = ::copyTreeNoFollow,
    atomicMove: (Path, Path) -> Unit = atomicMoveFolder,
): File {
    val chosen = dataDirToUse(dirs.legacyData, dirs.data, copy, atomicMove)
    useDesktopDataDir(chosen)
    return chosen
}

/**
 * Applies the download path rewrite recorded by the last start's move, if any: rewrites the stored paths under the old data root to the
 * new root in one transaction, then removes [DATA_MOVE_MARKER]. Idempotent: a crash before the marker is removed re-runs a remap that finds
 * nothing left to change.
 */
internal suspend fun remapMovedDownloads(db: TybaDatabase, dataDir: File) {
    val marker = File(dataDir, DATA_MOVE_MARKER)
    if (!marker.isFile) return
    val lines = runCatching { marker.readLines(Charsets.UTF_8) }.getOrNull()
    if (lines != null && lines.size >= 2) {
        // why: a marker left in the legacy folder (the process died before the rename) names another folder; applying it would point
        // every download at files that are not there
        if (File(lines[1]).absoluteFile != dataDir.absoluteFile) return
        remapDownloadPaths(db, lines[0], lines[1])
    } else {
        log.log(System.Logger.Level.WARNING, "Ignoring malformed $marker; stored download paths may need to be fixed by hand")
    }
    runCatching { Files.deleteIfExists(marker.toPath()) }
}
