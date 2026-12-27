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
    private val dir = createTempDirectory("wireproxy-log").toFile()
    private val file = File(dir, "logs/wireproxy.log")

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

    @Test fun `a run that continues the log keeps the runs before it and counts them toward the cap`() {
        WireproxyOutputLog(file, maxBytes = 25).use { it.line("first run") }
        WireproxyOutputLog(file, maxBytes = 25, continued = true).use { log ->
            log.line("second run")
            assertEquals(listOf("first run", "second run"), file.readLines())
            log.line("third")
        }
        assertEquals(listOf("third"), file.readLines())
    }

    @Test fun `the log starts over at its cap, so the newest lines stay`() {
        WireproxyOutputLog(file, maxBytes = 25).use { log -> repeat(10) { log.line("line $it") } }
        assertEquals(listOf("line 9"), file.readLines())
        assertTrue(file.length() <= 25)
    }

    @Test fun `the tunnel writes the output of a run that fails`() = runBlocking {
        val tunnel = tunnel("echo 'handshake did not complete'\nexit 1")
        assertFailsWith<TunnelDownException> { tunnel.start(server(51820)) }
        assertLog("Server port 51820", "handshake did not complete")
    }

    @Test fun `the ports tried after one with no answer add to its log`() = runBlocking {
        val tunnel = tunnel("echo 'no handshake'\nexec sleep 30", readyTimeoutMillis = 1_500)
        assertFailsWith<TunnelNoAnswerException> { tunnel.start(server(443)) }
        assertLog("Server port 443", "no handshake")
        assertFailsWith<TunnelNoAnswerException> { tunnel.start(server(80)) }
        assertLog("Server port 443", "no handshake", "Server port 80", "no handshake")
    }

    @Test fun `a start after a run that ended another way replaces the log`() = runBlocking {
        val tunnel = tunnel("echo 'config refused'\nexit 1")
        assertFailsWith<TunnelDownException> { tunnel.start(server(443)) }
        assertLog("Server port 443", "config refused")
        assertFailsWith<TunnelDownException> { tunnel.start(server(80)) }
        assertLog("Server port 80", "config refused")
    }

    private fun tunnel(script: String, readyTimeoutMillis: Long = 15_000): WireproxyTunnel {
        val bin = File(dir, "fake-wireproxy").apply {
            writeText("#!/bin/sh\n$script\n")
            setExecutable(true)
        }
        return WireproxyTunnel({ bin }, File(dir, "work"), { listOf(InetAddress.getLoopbackAddress()) }, { file }, readyTimeoutMillis = readyTimeoutMillis)
    }

    private fun server(port: Int): WireGuardConfig {
        val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        return parseWireGuardConfig("x", "[Interface]\nPrivateKey = $key\nAddress = 10.2.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = 127.0.0.1:$port\n")
    }

    // why: the output is written by the thread that reads it, which a start does not always wait for
    private suspend fun assertLog(vararg lines: String) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while ((!file.isFile || file.readLines() != lines.toList()) && System.nanoTime() < deadline) delay(50)
        assertEquals(lines.toList(), file.readLines())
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
