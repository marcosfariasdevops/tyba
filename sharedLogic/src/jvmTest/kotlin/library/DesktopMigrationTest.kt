package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import java.io.File
import java.io.IOException
import java.nio.file.Files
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

class DesktopMigrationTest {
    private fun tmp(): File = Files.createTempDirectory("tyba-mig").toFile().also { it.deleteOnExit() }

    private fun legacyWithLibrary(root: File): File = File(root, "legacy").also {
        it.mkdirs()
        File(it, "tyba.db").writeText("database")
        File(it, "tyba.db-wal").writeText("wal-bytes")
    }

    private val defaultCopy: (File, File) -> Unit = { s, d -> s.copyRecursively(d, overwrite = true) }

    @Test fun failedCopyKeepsLegacyInUseAndALaterStartRetries() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        val failing: (File, File) -> Unit = { _, d ->
            File(d, "tyba.db").also { it.parentFile.mkdirs() }.writeText("dat")
            throw IOException("disk full")
        }
        assertFalse(migrateLegacyData(legacy, target, failing))
        assertEquals(legacy, dataDirToUse(legacy, target, failing))
        assertFalse(File(root, "Tyba.migrating").exists())
        assertFalse(target.exists())
        assertEquals("database", File(legacy, "tyba.db").readText())
        assertEquals(target, dataDirToUse(legacy, target, defaultCopy))
        assertEquals("database", File(target, "tyba.db").readText())
        assertEquals("wal-bytes", File(target, "tyba.db-wal").readText())
        assertFalse(legacy.exists())
    }

    @Test fun copyThatDiffersInContentIsRejected() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        assertFalse(
            migrateLegacyData(legacy, target) { s, d ->
                s.copyRecursively(d)
                File(d, "tyba.db").writeText("DATABASE")
            },
        )
        assertTrue(File(legacy, "tyba.db").exists())
        assertFalse(target.exists())
    }

    @Test fun copyWithAnExtraFileIsRejected() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        assertFalse(
            migrateLegacyData(legacy, target) { s, d ->
                s.copyRecursively(d)
                File(d, "extra").writeText("x")
            },
        )
        assertTrue(File(legacy, "tyba.db").exists())
    }

    @Test fun legacyChangedWhileCopyingIsRejected() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        assertFalse(
            migrateLegacyData(legacy, target) { s, d ->
                s.copyRecursively(d)
                File(s, "tyba.db-wal").appendText("more")
            },
        )
        assertFalse(target.exists())
        assertTrue(File(legacy, "tyba.db").exists())
    }

    @Test fun stagingIsOwnerOnlyBeforeFilesAreCopied() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        var mode: String? = null
        migrateLegacyData(legacy, File(root, "Tyba")) { s, d ->
            if (d.toPath().fileSystem.supportedFileAttributeViews().contains("posix")) mode = PosixFilePermissions.toString(Files.getPosixFilePermissions(d.toPath()))
            s.copyRecursively(d)
        }
        if (root.toPath().fileSystem.supportedFileAttributeViews().contains("posix")) assertEquals("rwx------", mode)
    }

    @Test fun crashAfterTheRenameLeavesNoPlaintextCopyBehind() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        val stamps = legacy.listFiles()!!.associate { it.name to it.lastModified() }
        assertTrue(migrateLegacyData(legacy, target))
        // why: simulates a crash after the rename: the target is complete and marked pending, the identical legacy folder is still there
        legacyWithLibrary(root).listFiles()!!.forEach { it.setLastModified(stamps.getValue(it.name)) }
        File(target, MIGRATION_MARKER).writeText(MARKER_PENDING + legacyFingerprint(legacy))
        assertFalse(migrateLegacyData(legacy, target))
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
        val held = java.nio.channels.FileChannel.open(File(root, "Tyba.migrate.lock").toPath(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE)
        val lock = held.lock()
        Thread {
            Thread.sleep(400)
            lock.release()
            held.close()
        }.start()
        assertEquals(target, dataDirToUse(legacy, target, defaultCopy))
        assertEquals("database", File(target, "tyba.db").readText())
        assertFalse(legacy.exists())
    }

    @Test fun aLockThatStaysHeldStopsTheStartInsteadOfOpeningTheLegacyLibrary() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba")
        val held = java.nio.channels.FileChannel.open(File(root, "Tyba.migrate.lock").toPath(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE)
        held.use {
            it.lock()
            assertFailsWith<DataDirLockedException> { dataDirToUse(legacy, target, defaultCopy, lockWaitMillis = 200) }
        }
        assertTrue(File(legacy, "tyba.db").exists())
        assertFalse(target.exists())
    }

    @Test fun aLegacyFolderWithOnlyBooksIsKeptInUseAfterAFailedMove() {
        val root = tmp()
        val legacy = File(root, "legacy").also { File(it, "books").mkdirs() }
        File(legacy, "books/a.epub").writeText("book")
        val target = File(root, "Tyba")
        assertEquals(legacy, dataDirToUse(legacy, target, { _, _ -> throw IOException("disk full") }))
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
}
