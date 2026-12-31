package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WireproxyConfigHandoffTest {
    private val bin = File("/opt/wireproxy")

    @Test fun `stdin carries the config on Linux, macOS and Android`() {
        listOf("Linux", "Mac OS X").forEach { assertTrue(configOnStdin(it), it) }
    }

    @Test fun `Windows still needs a file`() {
        assertFalse(configOnStdin("Windows 11"))
    }

    @Test fun `the stdin command names no config file`() {
        assertEquals(listOf("/opt/wireproxy", "-c", "/dev/stdin", "-i", "127.0.0.1:9"), stdinCommand(bin, "127.0.0.1:9"))
    }

    @Test fun `the sweep removes leftover wg conf files and nothing else`() {
        val dir = Files.createTempDirectory("tunnel").toFile()
        try {
            val leftovers = listOf("wg-abc.conf", "wg-_-x1.conf").map { File(dir, it).apply { writeText("PrivateKey = k") } }
            val keep = listOf("notes.txt", "wg-abc.conf.bak", "other.conf").map { File(dir, it).apply { writeText("x") } }
            sweepLeftoverConfigs(dir)
            leftovers.forEach { assertFalse(it.exists(), it.name) }
            keep.forEach { assertTrue(it.exists(), it.name) }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `the sweep of a missing directory does nothing`() {
        sweepLeftoverConfigs(File(Files.createTempDirectory("tunnel").toFile(), "absent"))
    }

    @Test fun `an owner-only file is created readable by the owner alone`() {
        val dir = Files.createTempDirectory("tunnel").toFile()
        try {
            val f = File(dir, "wg-x.conf")
            createOwnerOnlyFile(f)
            assertTrue(f.exists())
            assertEquals(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE), Files.getPosixFilePermissions(f.toPath()))
            assertFailsWith<java.nio.file.FileAlreadyExistsException> { createOwnerOnlyFile(f) }
        } finally {
            dir.deleteRecursively()
        }
    }
}
