package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
        assertEquals(DesktopOs.MACOS, desktopOsOf("Darwin"))
        assertEquals(DesktopOs.LINUX, desktopOsOf("Linux"))
        assertEquals(DesktopOs.OTHER, desktopOsOf("FreeBSD"))
    }

    @Test fun linuxNeverMigratesEvenWhenTheXdgFolderExists() {
        val root = Files.createTempDirectory("tyba-dirs").toFile().also { it.deleteOnExit() }
        val xdg = File(root, "xdg")
        val existing = File(xdg, "tyba").also {
            it.mkdirs()
            File(it, "tyba.db").writeText("database")
        }
        val dirs = desktopDirs(DesktopOs.LINUX, mapOf("XDG_DATA_HOME" to xdg.path), File(root, "home"))
        assertEquals(existing, dirs.data)
        assertNull(dirs.legacyData)
    }
}
