package io.gitlab.marcosfariasdev.tyba.desktop

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryFlag
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermissions
import java.nio.file.attribute.UserPrincipal

private val DatabaseFiles = listOf("tyba.db", "tyba.db-wal", "tyba.db-shm")

private val log = System.getLogger("tyba.migration")

/**
 * Creates [dir] and the database file, owner-only (0700 and 0600; an ACL for the current user on Windows). SQLite gives -wal and -shm
 * the mode of the database file on POSIX systems; on Windows the directory entry is inherited by the files created in it.
 */
internal fun prepareDataDir(dir: File) {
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

// why: the current user still keeps control when the file was created under another effective owner (an elevated installer or a parent folder's ACL)
private fun aclOwner(path: Path): UserPrincipal {
    // why: an unqualified name is looked up among local accounts first, so a domain user with a same-named local account would lose access
    val userName = System.getProperty("user.name")?.takeIf { it.isNotBlank() }?.let { name ->
        System.getenv("USERDOMAIN")?.takeIf { it.isNotBlank() }?.let { domain -> "$domain\\$name" } ?: name
    }
    if (userName != null) {
        try {
            return path.fileSystem.userPrincipalLookupService.lookupPrincipalByName(userName)
        } catch (_: IOException) {
            // fall back to the owner below
        } catch (_: UnsupportedOperationException) {
            // fall back to the owner below
        }
    }
    return Files.getOwner(path)
}

internal fun restrictToOwner(file: File, directory: Boolean) {
    val path = file.toPath()
    // why: a filesystem without permissions (FAT, some mounts) cannot restrict anything; that must not stop the app from starting, but it is logged
    try {
        val posix = Files.getFileAttributeView(path, PosixFileAttributeView::class.java)
        val acl = Files.getFileAttributeView(path, AclFileAttributeView::class.java)
        when {
            posix != null -> posix.setPermissions(PosixFilePermissions.fromString(if (directory) "rwx------" else "rw-------"))

            // why: replacing the whole list drops the entries inherited from the parent, so only the owner keeps access
            acl != null -> acl.acl = listOf(ownerOnlyAclEntry(aclOwner(path)))
        }
    } catch (e: IOException) {
        log.log(System.Logger.Level.WARNING, "Could not make $file owner-only; its contents are readable by other users", e)
    } catch (e: UnsupportedOperationException) {
        log.log(System.Logger.Level.WARNING, "Could not make $file owner-only; its contents are readable by other users", e)
    }
}
