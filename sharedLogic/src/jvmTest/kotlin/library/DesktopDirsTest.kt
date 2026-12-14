package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopDirsTest {
    private val home = File("/home/u")

    @Test fun linuxUsesXdgDataAndCacheHome() {
        val dirs = desktopDirs(DesktopOs.LINUX, mapOf("XDG_DATA_HOME" to "/x/data", "XDG_CACHE_HOME" to "/x/cache"), home)
        assertEquals(File("/x/data/tyba"), dirs.data)
        assertEquals(File("/x/cache/tyba"), dirs.cache)
        assertNull(dirs.legacyData)
    }

    @Test fun linuxFallsBackToHomeDirectories() {
        val dirs = desktopDirs(DesktopOs.LINUX, emptyMap(), home)
        assertEquals(File("/home/u/.local/share/tyba"), dirs.data)
        assertEquals(File("/home/u/.cache/tyba"), dirs.cache)
    }

    @Test fun windowsUsesLocalAppDataNotRoaming() {
        val dirs = desktopDirs(DesktopOs.WINDOWS, mapOf("LOCALAPPDATA" to "C:\\Users\\u\\AppData\\Local", "APPDATA" to "C:\\Users\\u\\AppData\\Roaming"), home)
        assertEquals(File("C:\\Users\\u\\AppData\\Local", "Tyba"), dirs.data)
        assertEquals(File(File("C:\\Users\\u\\AppData\\Local", "Tyba"), "Cache"), dirs.cache)
        assertEquals(File("/home/u/.local/share/tyba"), dirs.legacyData)
    }

    @Test fun windowsWithoutLocalAppDataUsesTheProfile() {
        assertEquals(File("/home/u/AppData/Local/Tyba"), desktopDirs(DesktopOs.WINDOWS, emptyMap(), home).data)
    }

    @Test fun macosUsesApplicationSupportAndCaches() {
        val dirs = desktopDirs(DesktopOs.MACOS, emptyMap(), home)
        assertEquals(File("/home/u/Library/Application Support/Tyba"), dirs.data)
        assertEquals(File("/home/u/Library/Caches/Tyba"), dirs.cache)
        assertEquals(File("/home/u/.local/share/tyba"), dirs.legacyData)
    }

    @Test fun legacyFollowsXdgDataHomeWhenSet() {
        assertEquals(File("/x/data/tyba"), desktopDirs(DesktopOs.MACOS, mapOf("XDG_DATA_HOME" to "/x/data"), home).legacyData)
    }

    @Test fun osIsReadFromTheSystemName() {
        assertEquals(DesktopOs.WINDOWS, desktopOsOf("Windows 11"))
        assertEquals(DesktopOs.MACOS, desktopOsOf("Mac OS X"))
        assertEquals(DesktopOs.LINUX, desktopOsOf("Linux"))
    }

    private fun tmp(): File = Files.createTempDirectory("tyba-dirs").toFile().also { it.deleteOnExit() }

    private fun legacyWithLibrary(root: File): File = File(root, "legacy").also {
        File(it, "books").mkdirs()
        File(it, "tyba.db").writeText("db")
        File(it, "tyba.db-wal").writeText("wal-bytes")
        File(it, "tyba.db-shm").writeText("shm")
        File(it, "books/a.epub").writeText("book")
    }

    @Test fun migrationMovesEverythingIncludingWalAndShm() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "new/Tyba")
        assertTrue(migrateLegacyData(legacy, target))
        assertEquals("db", File(target, "tyba.db").readText())
        assertEquals("wal-bytes", File(target, "tyba.db-wal").readText())
        assertEquals("shm", File(target, "tyba.db-shm").readText())
        assertEquals("book", File(target, "books/a.epub").readText())
        assertFalse(legacy.exists())
    }

    @Test fun migrationRunsOnceAndNeverOverwritesExistingData() {
        val root = tmp()
        val legacy = legacyWithLibrary(root)
        val target = File(root, "Tyba").also { it.mkdirs() }
        File(target, "tyba.db").writeText("newer")
        assertFalse(migrateLegacyData(legacy, target))
        assertEquals("newer", File(target, "tyba.db").readText())
        assertTrue(File(legacy, "tyba.db").exists())
    }

    @Test fun migrationWithoutLegacyOrOnSamePathDoesNothing() {
        val root = tmp()
        assertFalse(migrateLegacyData(null, File(root, "Tyba")))
        assertFalse(migrateLegacyData(File(root, "missing"), File(root, "Tyba")))
        val same = legacyWithLibrary(root)
        assertFalse(migrateLegacyData(same, same))
        assertEquals("db", File(same, "tyba.db").readText())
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
}
