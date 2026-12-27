package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LinuxPackageTest {
    @Test
    fun namesThePackageByTheVariableItSets() {
        assertEquals("Flatpak", linuxPackage(mapOf("FLATPAK_ID" to "io.gitlab.marcosfariasdev.tyba")::get))
        assertEquals("AppImage", linuxPackage(mapOf("APPIMAGE" to "/home/a/tyba.AppImage")::get))
        assertNull(linuxPackage { null })
    }
}
