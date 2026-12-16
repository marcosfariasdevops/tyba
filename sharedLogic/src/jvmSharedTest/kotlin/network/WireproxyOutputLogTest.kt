package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetAddress
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WireproxyOutputLogTest {
    private val file = File(createTempDirectory("wireproxy-log").toFile(), "logs/wireproxy.log")

    @Test fun `keeps the output and leaves out the lines that name hosts`() {
        WireproxyOutputLog(file).use { log ->
            log.line("DEBUG: peer(Sb5V…0zhI) - Handshake did not complete after 5 seconds, retrying (try 2)")
            log.line("2026/12/16 15:05:04 Resolving address for example.com")
            log.line("2026/12/16 15:05:04 Health metric request: /readyz")
            log.line("ERROR: Failed to read ping response from 1.1.1.1: i/o timeout")
        }
        assertEquals(
            listOf("DEBUG: peer(Sb5V…0zhI) - Handshake did not complete after 5 seconds, retrying (try 2)", "ERROR: Failed to read ping response from 1.1.1.1: i/o timeout"),
            file.readLines(),
        )
    }

    @Test fun `each run replaces the previous run's log`() {
        WireproxyOutputLog(file).use { it.line("first run") }
        WireproxyOutputLog(file).use { it.line("second run") }
        assertEquals(listOf("second run"), file.readLines())
    }

    @Test fun `the log starts over at its cap, so the newest lines stay`() {
        WireproxyOutputLog(file, maxBytes = 25).use { log -> repeat(10) { log.line("line $it") } }
        assertEquals(listOf("line 9"), file.readLines())
        assertTrue(file.length() <= 25)
    }

    @Test fun `the tunnel writes the output of a run that fails`() = runBlocking {
        val bin = File(file.parentFile.parentFile, "fake-wireproxy").apply {
            writeText("#!/bin/sh\necho 'handshake did not complete'\nexit 1\n")
            setExecutable(true)
        }
        val tunnel = WireproxyTunnel({ bin }, File(file.parentFile.parentFile, "work"), { listOf(InetAddress.getLoopbackAddress()) }, { file })
        val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        val server = parseWireGuardConfig("x", "[Interface]\nPrivateKey = $key\nAddress = 10.2.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = 127.0.0.1:51820\n")
        assertFailsWith<TunnelDownException> { tunnel.start(server) }
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!(file.isFile && "handshake did not complete" in file.readText()) && System.nanoTime() < deadline) delay(50)
        assertEquals(listOf("handshake did not complete"), file.readLines())
    }

    @Test fun `a closed log writes nothing more`() {
        val log = WireproxyOutputLog(file)
        log.line("before")
        log.close()
        log.line("after")
        assertEquals(listOf("before"), file.readLines())
    }

    @Test fun `without a file nothing is written`() {
        WireproxyOutputLog(null).use { it.line("x") }
        assertFalse(file.exists())
    }
}
