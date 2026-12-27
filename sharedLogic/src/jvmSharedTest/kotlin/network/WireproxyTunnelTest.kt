package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetAddress
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class WireproxyTunnelTest {
    private val dir = createTempDirectory("wireproxy-tunnel").toFile()
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    private val server = parseWireGuardConfig("x", "[Interface]\nPrivateKey = $key\nAddress = 10.2.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = 127.0.0.1:443\n")

    private fun tunnel(script: String, readyTimeoutMillis: Long): WireproxyTunnel {
        val bin = File(dir, "fake-wireproxy").apply {
            writeText(script)
            setExecutable(true)
        }
        return WireproxyTunnel({ bin }, File(dir, "work"), { listOf(InetAddress.getLoopbackAddress()) }, readyTimeoutMillis = readyTimeoutMillis)
    }

    @Test fun `a run whose health check never passes ends with no answer, so another port may be tried`() = runBlocking {
        val tunnel = tunnel("#!/bin/sh\nexec sleep 30\n", readyTimeoutMillis = 500)
        assertIs<TunnelNoAnswerException>(assertFailsWith<TunnelDownException> { tunnel.start(server) })
        assertNull(tunnel.localPort)
    }

    @Test fun `a run that exits is down without being a missing answer`() = runBlocking {
        val tunnel = tunnel("#!/bin/sh\necho 'config refused'\nexit 1\n", readyTimeoutMillis = 10_000)
        val e = assertFailsWith<TunnelDownException> { tunnel.start(server) }
        assertFalse(e is TunnelNoAnswerException, e.toString())
    }
}
