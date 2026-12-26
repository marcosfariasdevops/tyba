package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class HostNameTest {
    private val noFile = File("/nonexistent/hostname")

    // why: #2027, the start waits for this name, and on macOS looking it up on the network took about 35 s
    @Test
    fun aMacIsAskedForItsNameAndNotTheNetwork() {
        assertEquals("mac.local", hostName(DesktopOs.MACOS, { null }, noFile, command = { "mac.local" }, lookup = { fail("looked the name up") }))
        assertEquals("Desktop", hostName(DesktopOs.MACOS, { null }, noFile, command = { null }, lookup = { "looked up" }))
    }

    @Test
    fun anotherSystemLooksItsNameUpLast() {
        val file = Files.createTempFile("hostname", null).toFile().apply { writeText("from-file\n") }
        try {
            assertEquals("from-env", hostName(DesktopOs.LINUX, { "from-env" }, file, command = { "command" }, lookup = { "looked up" }))
            assertEquals("from-file", hostName(DesktopOs.LINUX, { " " }, file, command = { "command" }, lookup = { "looked up" }))
        } finally {
            file.delete()
        }
        assertEquals("pc", hostName(DesktopOs.WINDOWS, { null }, noFile, command = { "command" }, lookup = { "pc" }))
        assertEquals("Desktop", hostName(DesktopOs.WINDOWS, { null }, noFile, command = { "command" }, lookup = { null }))
    }
}
