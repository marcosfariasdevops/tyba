package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermissions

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

/**
 * Moves an install's data from [legacy] to [target], once: copy to a sibling, check every file, rename into place, then remove [legacy].
 * Returns false (and changes nothing) when there is nothing to move or [target] already holds data; a failure leaves [legacy] untouched.
 */
public fun migrateLegacyData(legacy: File?, target: File): Boolean {
    if (legacy == null || !legacy.isDirectory || legacy.canonicalFile == target.canonicalFile) return false
    if (target.isDirectory && !target.list().isNullOrEmpty()) return false
    val staging = File(target.parentFile, "${target.name}.migrating")
    return try {
        target.parentFile.mkdirs()
        staging.deleteRecursively()
        legacy.copyRecursively(staging, overwrite = true)
        check(sameTree(legacy, staging)) { "copy of $legacy differs from the original" }
        target.delete()
        Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        legacy.deleteRecursively()
        true
    } catch (_: IOException) {
        staging.deleteRecursively()
        false
    } catch (_: IllegalStateException) {
        staging.deleteRecursively()
        false
    }
}

private fun sameTree(a: File, b: File): Boolean {
    val files = a.walkTopDown().filter { it.isFile }.toList()
    return files.all { f -> File(b, f.relativeTo(a).path).let { it.isFile && it.length() == f.length() } }
}

private val DatabaseFiles = listOf("tyba.db", "tyba.db-wal", "tyba.db-shm")

/**
 * Creates [dir] and the database file, owner-only (0700 and 0600; an ACL for the current user on Windows). SQLite gives -wal and -shm
 * the mode of the database file, so creating it first keeps them private from their first byte.
 */
public fun prepareDataDir(dir: File) {
    dir.mkdirs()
    restrictToOwner(dir, directory = true)
    val db = File(dir, DatabaseFiles.first())
    if (!db.exists()) db.createNewFile()
    DatabaseFiles.map { File(dir, it) }.filter { it.exists() }.forEach { restrictToOwner(it, directory = false) }
}

private fun restrictToOwner(file: File, directory: Boolean) {
    val path = file.toPath()
    // why: a filesystem without permissions (FAT, some mounts) cannot restrict anything; the failure must not stop the app from starting
    runCatching {
        val posix = Files.getFileAttributeView(path, PosixFileAttributeView::class.java)
        val acl = Files.getFileAttributeView(path, AclFileAttributeView::class.java)
        when {
            posix != null -> posix.setPermissions(PosixFilePermissions.fromString(if (directory) "rwx------" else "rw-------"))

            acl != null -> {
                val owner = Files.getOwner(path)
                acl.acl = listOf(AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(owner).setPermissions(AclEntryPermission.entries.toSet()).build())
            }
        }
    }
}
