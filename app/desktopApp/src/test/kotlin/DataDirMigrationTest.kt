package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopDirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopOsOf
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.AclEntryFlag
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.PosixFilePermissions
import java.nio.file.attribute.UserPrincipal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataDirMigrationTest {
    private fun tmp(): File = Files.createTempDirectory("tyba-mig").toFile().also { it.deleteOnExit() }

    private fun legacyWithLibrary(root: File): File = File(root, "legacy").also {
        it.mkdirs()
        File(it, "tyba.db").writeText("database")
        File(it, "tyba.db-wal").writeText("wal-bytes")
    }

    private val defaultCopy: (File, File) -> Unit = { s, d -> s.copyRecursively(d, overwrite = true) }

    private val unsupportedAtomicMove: (Path, Path) -> Unit = { from, to ->
        throw AtomicMoveNotSupportedException(from.toString(), to.toString(), "test")
    }

    @Test fun failedCopyKeepsLegacyInUseAndALaterStartRetries() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        val failing: (File, File) -> Unit = { _, d ->
            File(d, "tyba.db").also { it.parentFile.mkdirs() }.writeText("dat")
            throw IOException("disk full")
        }
        assertFalse(migrateLegacyData(legacy, target, failing, unsupportedAtomicMove))
        assertEquals(legacy, dataDirToUse(legacy, target, failing, unsupportedAtomicMove))
        assertFalse(File(root, "Tyba.migrating").exists())
        assertFalse(target.exists())
        assertEquals("database", File(legacy, "tyba.db").readText())
        assertEquals(target, dataDirToUse(legacy, target, defaultCopy, unsupportedAtomicMove))
        assertEquals("database", File(target, "tyba.db").readText())
        assertEquals("wal-bytes", File(target, "tyba.db-wal").readText())
        assertFalse(legacy.exists())
    }

    @Test fun copyThatDiffersInContentIsRejected() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        assertFalse(
            migrateLegacyData(legacy, target, copy = { s, d ->
                s.copyRecursively(d)
                File(d, "tyba.db").writeText("DATABASE")
            }, atomicMove = unsupportedAtomicMove),
        )
        assertTrue(File(legacy, "tyba.db").exists())
        assertFalse(target.exists())
    }

    @Test fun copyWithAnExtraFileIsRejected() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        assertFalse(
            migrateLegacyData(legacy, target, copy = { s, d ->
                s.copyRecursively(d)
                File(d, "extra").writeText("x")
            }, atomicMove = unsupportedAtomicMove),
        )
        assertTrue(File(legacy, "tyba.db").exists())
    }

    @Test fun legacyChangedWhileCopyingIsRejected() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        assertFalse(
            migrateLegacyData(legacy, target, copy = { s, d ->
                s.copyRecursively(d)
                File(s, "tyba.db-wal").appendText("more")
            }, atomicMove = unsupportedAtomicMove),
        )
        assertFalse(target.exists())
        assertTrue(File(legacy, "tyba.db").exists())
    }

    @Test fun stagingIsOwnerOnlyBeforeFilesAreCopied() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        var mode: String? = null
        migrateLegacyData(legacy, File(root, "Tyba"), copy = { s, d ->
            if (d.toPath().fileSystem.supportedFileAttributeViews().contains("posix")) mode = PosixFilePermissions.toString(Files.getPosixFilePermissions(d.toPath()))
            s.copyRecursively(d)
        }, atomicMove = unsupportedAtomicMove)
        if (root.toPath().fileSystem.supportedFileAttributeViews().contains("posix")) assertEquals("rwx------", mode)
    }

    @Test fun crashAfterTheRenameLeavesNoPlaintextCopyBehind() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        val stamps = legacy.listFiles()!!.associate { it.name to it.lastModified() }
        assertTrue(migrateLegacyData(legacy, target, atomicMove = unsupportedAtomicMove))
        // why: simulates a crash after the rename: the target is complete and marked pending, the identical legacy folder is still there
        legacyWithLibrary(root).listFiles()!!.forEach { it.setLastModified(stamps.getValue(it.name)) }
        File(target, MIGRATION_MARKER).writeText(MARKER_PENDING + legacyFingerprint(legacy))
        assertFalse(migrateLegacyData(legacy, target, atomicMove = unsupportedAtomicMove))
        assertFalse(legacy.exists())
        assertEquals("database", File(target, "tyba.db").readText())
    }

    @Test fun aLibraryWrittenToTheLegacyFolderAfterTheMigrationSurvives() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        assertTrue(migrateLegacyData(legacy, target))
        File(legacy, "tyba.db").also { it.parentFile.mkdirs() }.writeText("an older build wrote this")
        assertFalse(migrateLegacyData(legacy, target))
        assertEquals("an older build wrote this", File(legacy, "tyba.db").readText())
        assertEquals(target, dataDirToUse(legacy, target, defaultCopy))
        assertEquals("database", File(target, "tyba.db").readText())
    }

    @Test fun aSecondStartWaitsForTheLockAndThenFindsTheMigratedData() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        val lockFile = migrationLockFile(target)
        val held = java.nio.channels.FileChannel.open(lockFile.toPath(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE)
        val lock = held.lock()
        Thread {
            Thread.sleep(400)
            lock.release()
            held.close()
        }.start()
        assertEquals(target, dataDirToUse(legacy, target, defaultCopy))
        assertEquals("database", File(target, "tyba.db").readText())
        assertFalse(legacy.exists())
        // why: a third start may already wait on this file, and one made anew would let a fourth in beside it
        assertTrue(lockFile.exists())
    }

    // why: the temp dir can be shared, where another user could make the file first
    @Test fun theLockSitsBesideTheDataDir() {
        val root = tmp()
        assertEquals(File(root, "Tyba.migrate.lock"), migrationLockFile(File(root, "Tyba")))
    }

    @Test fun aLockThatStaysHeldStopsTheStartInsteadOfOpeningTheLegacyLibrary() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        val lockFile = migrationLockFile(target)
        val held = java.nio.channels.FileChannel.open(lockFile.toPath(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE)
        try {
            held.use {
                it.lock()
                assertFailsWith<DataDirLockedException> { dataDirToUse(legacy, target, defaultCopy, lockWaitMillis = 200) }
            }
        } finally {
            Files.deleteIfExists(lockFile.toPath())
        }
        assertTrue(File(legacy, "tyba.db").exists())
        assertFalse(target.exists())
    }

    @Test fun aLegacyFolderWithOnlyBooksIsKeptInUseAfterAFailedMove() {
        val root = tmp()
        val legacy = File(root, "legacy").also { File(it, "books").mkdirs() }
        File(legacy, "books/a.epub").writeText("book")
        val target = File(root, "Tyba")
        assertEquals(legacy, dataDirToUse(legacy, target, { _, _ -> throw IOException("disk full") }, unsupportedAtomicMove))
        assertEquals(target, dataDirToUse(legacy, target, defaultCopy))
        assertEquals("book", File(target, "books/a.epub").readText())
    }

    @Test fun cacheFolderInTheTargetDoesNotBlockTheMigration() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        File(target, "Cache").mkdirs()
        File(target, "Cache/img").writeText("x")
        assertTrue(migrateLegacyData(legacy, target))
        assertEquals("database", File(target, "tyba.db").readText())
    }

    @Test fun existingDataInTheTargetKeepsTheLegacyLibraryInUse() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba").also { it.mkdirs() }
        File(target, "tyba.db").writeText("other")
        assertEquals(legacy, dataDirToUse(legacy, target, defaultCopy))
    }

    @Test fun atomicMoveMovesTheWholeFolderWithoutCopying() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        var copies = 0
        var moves = 0
        assertTrue(
            migrateLegacyData(
                legacy,
                target,
                copy = { _, _ ->
                    copies++
                    error("copy must not run when the atomic move works")
                },
                atomicMove = { from, to ->
                    moves++
                    Files.move(from, to, StandardCopyOption.ATOMIC_MOVE)
                },
            ),
        )
        assertEquals(0, copies)
        assertEquals(1, moves)
        assertFalse(legacy.exists())
        assertEquals("database", File(target, "tyba.db").readText())
        assertEquals(listOf(legacy.absolutePath, target.absolutePath), File(target, DATA_MOVE_MARKER).readLines(Charsets.UTF_8))
    }

    @Test fun copyFallbackRunsWhenAtomicMoveIsUnsupported() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        var moves = 0
        var copies = 0
        assertTrue(
            migrateLegacyData(
                legacy,
                target,
                copy = { from, to ->
                    copies++
                    copyTreeNoFollow(from, to)
                },
                atomicMove = { from, to ->
                    moves++
                    throw AtomicMoveNotSupportedException(from.toString(), to.toString(), "test")
                },
            ),
        )
        assertEquals(1, moves)
        assertEquals(1, copies)
        assertFalse(legacy.exists())
        assertEquals("database", File(target, "tyba.db").readText())
        assertEquals(listOf(legacy.absolutePath, target.absolutePath), File(target, DATA_MOVE_MARKER).readLines(Charsets.UTF_8))
    }

    @Test fun symlinksAreCopiedAsLinksAndBrokenLinksDoNotFail() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val outside = File(root, "outside.txt").also { it.writeText("outside") }
        val link = File(legacy, "link.txt").toPath()
        val broken = File(legacy, "broken.txt").toPath()
        try {
            Files.createSymbolicLink(link, outside.toPath())
            Files.createSymbolicLink(broken, File(root, "missing.txt").toPath())
        } catch (_: IOException) {
            return
        } catch (_: UnsupportedOperationException) {
            return
        }
        val target = File(root, "Tyba")
        assertTrue(migrateLegacyData(legacy, target, atomicMove = unsupportedAtomicMove))
        val movedLink = File(target, "link.txt").toPath()
        val movedBroken = File(target, "broken.txt").toPath()
        assertTrue(Files.isSymbolicLink(movedLink))
        assertEquals(outside.toPath(), Files.readSymbolicLink(movedLink))
        assertTrue(Files.isSymbolicLink(movedBroken))
        assertEquals(File(root, "missing.txt").toPath(), Files.readSymbolicLink(movedBroken))
        assertTrue(Files.exists(outside.toPath(), LinkOption.NOFOLLOW_LINKS))
        assertEquals("outside", outside.readText())
        assertFalse(legacy.exists())
    }

    @Test fun preparedDirectoryAndDatabaseFilesAreOwnerOnly() {
        val root = tmp()
        val data = File(root, "Tyba")
        File(data, "x").mkdirs()
        File(data, "tyba.db-wal").writeText("w")
        prepareDataDir(data)
        assertTrue(File(data, "tyba.db").exists())
        if (!data.toPath().fileSystem.supportedFileAttributeViews().contains("posix")) return
        fun mode(f: File) = PosixFilePermissions.toString(Files.getPosixFilePermissions(f.toPath()))
        assertEquals("rwx------", mode(data))
        assertEquals("rw-------", mode(File(data, "tyba.db")))
        assertEquals("rw-------", mode(File(data, "tyba.db-wal")))
    }

    @Test fun aclEntryIsOwnerOnlyAndInheritedByFilesAndFolders() {
        val owner = object : UserPrincipal {
            override fun getName() = "owner"
        }
        val entry = ownerOnlyAclEntry(owner)
        assertEquals(owner, entry.principal())
        assertEquals(AclEntryType.ALLOW, entry.type())
        assertEquals(setOf(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT), entry.flags())
        assertEquals(AclEntryPermission.entries.toSet(), entry.permissions())
    }

    @Test fun linuxNeverMigrates() {
        val root = tmp()
        val data = legacyWithLibrary(root)
        // why: Linux has no legacy path (the XDG data dir is unchanged), so there is nothing to move and the existing folder stays put
        val dirs = DesktopDirs(data, File(root, "cache"), null)
        assertEquals(data, migrateDesktopData(dirs, atomicMove = unsupportedAtomicMove))
        assertEquals("database", File(data, "tyba.db").readText())
        assertEquals(DesktopOs.LINUX, desktopOsOf("Linux"))
    }
}
