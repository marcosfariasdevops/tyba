package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryFlag
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermissions
import java.nio.file.attribute.UserPrincipal

public enum class DesktopOs { LINUX, WINDOWS, MACOS }

/** [legacyData] is where earlier versions kept the data on this system, or null where the location never changed. */
public data class DesktopDirs(val data: File, val cache: File, val legacyData: File?)

public fun desktopOsOf(name: String): DesktopOs = when {
    name.startsWith("Windows", ignoreCase = true) -> DesktopOs.WINDOWS
    name.startsWith("Mac", ignoreCase = true) || name.startsWith("Darwin", ignoreCase = true) -> DesktopOs.MACOS
    else -> DesktopOs.LINUX
}

/** XDG on Linux, %LOCALAPPDATA%\Tyba on Windows (not roaming: the data belongs to this device) and ~/Library/Application Support/Tyba on macOS. */
public fun desktopDirs(os: DesktopOs, env: Map<String, String>, home: File): DesktopDirs {
    fun set(name: String) = env[name]?.takeIf { it.isNotEmpty() }
    val xdgData = File(set("XDG_DATA_HOME")?.let(::File) ?: File(home, ".local/share"), "tyba")
    return when (os) {
        DesktopOs.LINUX -> DesktopDirs(xdgData, File(set("XDG_CACHE_HOME")?.let(::File) ?: File(home, ".cache"), "tyba"), null)

        DesktopOs.WINDOWS -> {
            val data = File(set("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local"), "Tyba")
            DesktopDirs(data, File(data, "Cache"), xdgData)
        }

        DesktopOs.MACOS -> DesktopDirs(File(home, "Library/Application Support/Tyba"), File(home, "Library/Caches/Tyba"), xdgData)
    }
}

public fun currentDesktopDirs(): DesktopDirs = desktopDirs(desktopOsOf(System.getProperty("os.name").orEmpty()), System.getenv(), File(System.getProperty("user.home")))

internal const val MIGRATION_MARKER: String = ".migrated"

private val log = System.getLogger("tyba.migration")

private val copyTree: (File, File) -> Unit = { from, to -> from.copyRecursively(to, overwrite = true) }

/**
 * Moves an install's data from [legacy] to [target], once: copy into a private sibling, check it against the original, write
 * [MIGRATION_MARKER] into it, rename it into place, then remove [legacy]. Returns true when [target] now holds the data.
 * It changes nothing and returns false when there is nothing to move or [target] already holds data; a failure leaves [legacy] untouched
 * (and is logged), so the next start tries again. A crash after the rename leaves a marked [target]; the next start finishes the removal.
 *
 * The old app must be closed: files that change while they are copied fail the check. Two new instances are serialised by a lock file
 * beside [target]; one that cannot take it does not migrate.
 */
public fun migrateLegacyData(legacy: File?, target: File, copy: (File, File) -> Unit = copyTree): Boolean {
    if (legacy == null || !legacy.isDirectory || legacy.canonicalFile == target.canonicalFile) return false
    if (File(target, MIGRATION_MARKER).exists()) {
        legacy.deleteRecursively()
        return false
    }
    // why: the cache dir sits inside the target on Windows and may exist before the first migration; it is rebuildable
    if (target.list().orEmpty().any { it != "Cache" }) return false
    val staging = File(target.parentFile, "${target.name}.migrating")
    return try {
        target.parentFile.mkdirs()
        FileChannel.open(File(target.parentFile, "${target.name}.migrate.lock").toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            val lock = channel.tryLock() ?: return false
            lock.use { moveTree(legacy, target, staging, copy) }
        }
    } catch (e: IOException) {
        log.log(System.Logger.Level.WARNING, "Moving $legacy to $target failed; the library stays in $legacy and the move is retried at the next start", e)
        staging.deleteRecursively()
        false
    } catch (e: IllegalStateException) {
        log.log(System.Logger.Level.WARNING, "Moving $legacy to $target failed; the library stays in $legacy and the move is retried at the next start", e)
        staging.deleteRecursively()
        false
    }
}

private fun moveTree(legacy: File, target: File, staging: File, copy: (File, File) -> Unit): Boolean {
    staging.deleteRecursively()
    // why: the staging folder becomes the data dir, so it is private before the first file is copied into it
    staging.mkdirs()
    restrictToOwner(staging, directory = true)
    val before = snapshot(legacy)
    copy(legacy, staging)
    check(snapshot(legacy) == before) { "$legacy changed while it was copied; is another Tyba still running?" }
    check(sameTree(legacy, staging)) { "the copy of $legacy differs from the original" }
    File(staging, MIGRATION_MARKER).writeText("")
    target.deleteRecursively()
    Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
    legacy.deleteRecursively()
    return true
}

private fun snapshot(dir: File): Map<String, Pair<Long, Long>> = dir.walkTopDown().filter { it.isFile }.associate { it.relativeTo(dir).path to (it.length() to it.lastModified()) }

private fun sameTree(a: File, b: File): Boolean {
    fun files(dir: File) = dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).path }.toSet()
    val names = files(a)
    return names == files(b) && names.all { Files.mismatch(File(a, it).toPath(), File(b, it).toPath()) == -1L }
}

/**
 * The folder to use for this run: [target], except while a library is still waiting in [legacy] (the move failed or [target] already holds
 * other data), so that no empty library is ever created beside one that was not moved.
 */
public fun dataDirToUse(legacy: File?, target: File, copy: (File, File) -> Unit = copyTree): File {
    migrateLegacyData(legacy, target, copy)
    if (legacy != null && File(legacy, "tyba.db").exists() && !File(target, MIGRATION_MARKER).exists()) {
        log.log(System.Logger.Level.WARNING, "Using the library in $legacy until it is moved to $target")
        return legacy
    }
    return target
}

@Volatile internal var chosenDataDir: File? = null

private val DatabaseFiles = listOf("tyba.db", "tyba.db-wal", "tyba.db-shm")

/**
 * Creates [dir] and the database file, owner-only (0700 and 0600; an ACL for the current user on Windows). SQLite gives -wal and -shm
 * the mode of the database file on POSIX systems; on Windows the directory entry is inherited by the files created in it.
 */
public fun prepareDataDir(dir: File) {
    dir.mkdirs()
    restrictToOwner(dir, directory = true)
    val db = File(dir, DatabaseFiles.first())
    if (!db.exists()) db.createNewFile()
    DatabaseFiles.map { File(dir, it) }.filter { it.exists() }.forEach { restrictToOwner(it, directory = false) }
}

/** Full control for [owner] only; on a directory it is inherited by the files and folders created in it later (SQLite's -wal and -shm). */
internal fun ownerOnlyAclEntry(owner: UserPrincipal): AclEntry = AclEntry.newBuilder()
    .setType(AclEntryType.ALLOW)
    .setPrincipal(owner)
    .setPermissions(AclEntryPermission.entries.toSet())
    .setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
    .build()

private fun restrictToOwner(file: File, directory: Boolean) {
    val path = file.toPath()
    // why: a filesystem without permissions (FAT, some mounts) cannot restrict anything; that must not stop the app from starting, but it is logged
    try {
        val posix = Files.getFileAttributeView(path, PosixFileAttributeView::class.java)
        val acl = Files.getFileAttributeView(path, AclFileAttributeView::class.java)
        when {
            posix != null -> posix.setPermissions(PosixFilePermissions.fromString(if (directory) "rwx------" else "rw-------"))

            // why: replacing the whole list drops the entries inherited from the parent, so only the owner keeps access
            acl != null -> acl.acl = listOf(ownerOnlyAclEntry(Files.getOwner(path)))
        }
    } catch (e: IOException) {
        log.log(System.Logger.Level.WARNING, "Could not make $file owner-only; its contents are readable by other users", e)
    } catch (e: UnsupportedOperationException) {
        log.log(System.Logger.Level.WARNING, "Could not make $file owner-only; its contents are readable by other users", e)
    }
}
