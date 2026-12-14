package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.InetAddress
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WireproxyTunnelStartTest {
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    private val server = WireGuardConfig(
        "Home",
        key,
        listOf("10.2.0.2/32"),
        emptyList(),
        null,
        WireGuardPeer(key, null, "vpn.example.com", 51820, listOf("0.0.0.0/0"), null),
    )

    private fun fake(dir: File, body: String): File = File(dir, "wireproxy").apply {
        writeText("#!/bin/sh\n$body\n")
        setExecutable(true)
    }

    private fun tunnel(dir: File, bin: File) = WireproxyTunnel({ bin }, File(dir, "tunnel"), resolve = { listOf(InetAddress.getByName("203.0.113.5")) })

    private fun noConfigFiles(dir: File) = File(dir, "tunnel").listFiles().orEmpty().none { it.name.startsWith("wg-") }

    @Test fun `the config reaches the child over stdin and leaves no file when the child exits early`() {
        val dir = Files.createTempDirectory("start").toFile()
        try {
            val seen = File(dir, "seen")
            val bin = fake(dir, "echo \"args: $*\" > '$seen.args'\ncat /dev/stdin > '$seen'\necho refused >&2\nexit 1")
            val e = assertFailsWith<TunnelDownException> { runBlocking { tunnel(dir, bin).start(server) } }
            assertEquals("refused", e.message)
            assertContains(seen.readText(), "PrivateKey = $key")
            assertContains(File("$seen.args").readText(), "-c /dev/stdin")
            assertTrue(noConfigFiles(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `a cancelled start kills the child and leaves no file`() {
        val dir = Files.createTempDirectory("start").toFile()
        try {
            val pidFile = File(dir, "pid")
            val bin = fake(dir, "echo $$ > '$pidFile'\ncat /dev/stdin > /dev/null\nexec sleep 60")
            assertFailsWith<TimeoutCancellationException> { runBlocking { withTimeout(1500) { tunnel(dir, bin).start(server) } } }
            val pid = pidFile.readText().trim()
            val gone = (1..40).any { File("/proc/$pid").exists().not().also { done -> if (!done) Thread.sleep(100) } }
            assertTrue(gone, "child $pid still alive")
            assertTrue(noConfigFiles(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `a child that exits without reading stdin is reported by its output`() {
        val dir = Files.createTempDirectory("start").toFile()
        try {
            val bin = fake(dir, "echo bad flag >&2\nexit 2")
            val e = assertFailsWith<TunnelDownException> { runBlocking { tunnel(dir, bin).start(server) } }
            assertEquals("bad flag", e.message)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `a start sweeps a leftover config first`() {
        val dir = Files.createTempDirectory("start").toFile()
        try {
            val work = File(dir, "tunnel").apply { mkdirs() }
            val old = File(work, "wg-old.conf").apply { writeText("PrivateKey = x") }
            val bin = fake(dir, "cat /dev/stdin > /dev/null\nexit 1")
            assertFailsWith<TunnelDownException> { runBlocking { tunnel(dir, bin).start(server) } }
            assertFalse(old.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
