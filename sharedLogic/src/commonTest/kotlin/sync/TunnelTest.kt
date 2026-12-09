package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private class RelayNode(name: String, dial: ((String, Int) -> Upstream)? = null) {
    val library: Library = testLibrary(clock = { System.currentTimeMillis() })
    val sync = if (dial == null) {
        SyncService(library, platformName = name, port = 0, dialEveryMillis = 100)
    } else {
        SyncService(library, platformName = name, port = 0, dialEveryMillis = 100, tunnelDial = dial)
    }
    suspend fun address() = "127.0.0.1:${sync.boundPort.first { it != null }}"
    suspend fun id() = sync.identity().id
}

// why: guards the wait on an event; pairing and the first connect run real TLS on loopback, which is slow on a loaded machine
private suspend fun <T, R : Any> StateFlow<T>.await(pick: (T) -> R?): R = withTimeout(30_000) { mapNotNull(pick).first() }

private suspend fun pair(a: RelayNode, b: RelayNode) {
    b.sync.openPairing()
    a.sync.pair(b.address())
    val codeA = a.sync.pairing.await { it as? PairingState.Compare }
    val codeB = b.sync.pairing.await { it as? PairingState.Compare }
    a.sync.answer(codeA.peerId, true)
    b.sync.answer(codeB.peerId, true)
    a.sync.pairing.await { it as? PairingState.Paired }
    b.sync.pairing.await { it as? PairingState.Paired }
}

/** A server that answers every connection by sending back what it reads, reversed in blocks of four bytes. */
private fun reverser(): ServerSocket = ServerSocket(0, 50, InetAddress.getLoopbackAddress()).also { s ->
    thread(isDaemon = true) {
        while (!s.isClosed) {
            runCatching { s.accept() }.onSuccess { c ->
                thread(isDaemon = true) {
                    c.use {
                        val b = ByteArray(4)
                        while (c.getInputStream().readNBytes(b, 0, 4) == 4) c.getOutputStream().write(b.reversedArray())
                    }
                }
            }
        }
    }
}

class TunnelTest {
    private val threads = TestThreads()
    private val nodes = mutableListOf<RelayNode>()
    private val origin = reverser()
    private var dialed: Pair<String, Int>? = null
    private fun node(name: String, local: Boolean = true) = RelayNode(
        name,
        if (!local) {
            null
        } else {
            { h, p ->
                dialed = h to p
                Socket("127.0.0.1", origin.localPort).let { Upstream(it, BufferedInputStream(it.getInputStream())) }
            }
        },
    )
        .also { nodes += it }

    @AfterTest fun stop() = runBlocking {
        nodes.forEach { it.sync.stop() }
        origin.close()
        threads.close()
    }

    @Test fun `only public addresses on 80 and 443 are relayed`() {
        fun lookup(vararg ips: String): (String) -> List<InetAddress> = { ips.map(InetAddress::getByName) }
        assertEquals("93.184.215.14", relayTarget("example.com", 443, lookup("93.184.215.14")).hostAddress)
        assertEquals("2606:2800:21f:cb07:6820:80da:af6b:8b2c", relayTarget("example.com", 80, lookup("2606:2800:21f:cb07:6820:80da:af6b:8b2c")).hostAddress)
        listOf(
            "127.0.0.1", "0.0.0.0", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.1.1", "100.64.0.1", "100.127.255.254", "224.0.0.251", "255.255.255.255",
            "::1", "::", "fe80::1", "fd7a:115c:a1e0::1", "fc00::1", "ff02::fb", "::ffff:192.168.1.1",
        )
            .forEach { ip -> assertEquals(BYE_REFUSED, assertFailsWith<TunnelException>(ip) { relayTarget("x.example", 443, lookup(ip)) }.reason) }
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("x.example", 443, lookup("93.184.215.14", "10.0.0.1")) }.reason)
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("example.com", 22, lookup("93.184.215.14")) }.reason)
        assertTrue(isPublicAddress(InetAddress.getByName("100.128.0.1")))
        assertFalse(isPublicAddress(InetAddress.getByName("100.100.100.100")))
        listOf("64:ff9b::a00:1", "2002:a00:1::1", "198.18.0.1", "198.19.255.1", "192.0.0.8").forEach { assertFalse(isPublicAddress(InetAddress.getByName(it)), it) }
        assertTrue(isPublicAddress(InetAddress.getByName("64:ff9b::5db8:d70e")))
        listOf("::a00:1", "::808:808", "64:ff9b:1::1", "2001:0:4136:e378::1").forEach { assertFalse(isPublicAddress(InetAddress.getByName(it)), it) }
    }

    @Test fun `a target inside one of this device's own networks is refused`() {
        fun lookup(ip: String): (String) -> List<InetAddress> = { listOf(InetAddress.getByName(ip)) }
        val v6 = listOf(LocalNet(InetAddress.getByName("2a01:db8:1:2::5"), 64, vpn = false))
        val v4 = listOf(LocalNet(InetAddress.getByName("93.184.215.5"), 24, vpn = false))
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("nas.example", 443, lookup("2a01:db8:1:2::10"), local = v6) }.reason)
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { relayTarget("nas.example", 443, lookup("93.184.215.14"), local = v4) }.reason)
        assertEquals(InetAddress.getByName("2a01:db8:1:3::10"), relayTarget("nas.example", 443, lookup("2a01:db8:1:3::10"), local = v6))
        assertEquals("93.184.216.14", relayTarget("nas.example", 443, lookup("93.184.216.14"), local = v4).hostAddress)
    }

    @Test fun `a member streams bytes through a relaying peer`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        val aid = a.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        val up = a.sync.openTunnel(bid, "media.example", 443)
        up.socket.use { s ->
            threads.run {
                s.getOutputStream().write("abcdwxyz".toByteArray())
                s.getOutputStream().flush()
                assertEquals("dcbazyxw", String(up.input.readNBytes(8)))
            }
            assertEquals(1, b.sync.tunnels.await { it[aid] })
            assertEquals(1, b.sync.overview().first { o -> o.peers.any { it.tunnels == 1 } }.peers.single().tunnels)
            assertTrue(a.sync.overview().first { o -> o.peers.any { it.relays } }.peers.single().relays)
        }
        assertEquals("media.example" to 443, dialed)
        assertTrue(b.sync.tunnels.await { it.takeIf { m -> m.isEmpty() } }.isEmpty())
    }

    // why: reads the tunnel's upstream until it ends; a read timeout would mean the relaying peer kept the tunnel open
    private suspend fun assertTunnelEnds(up: Upstream) = threads.run {
        up.socket.soTimeout = 5_000
        val read = runCatching { up.input.read() }
        assertTrue(read.getOrNull() == -1 || read.exceptionOrNull().let { it is java.io.IOException && it !is java.net.SocketTimeoutException }, "tunnel still open: $read")
    }

    @Test fun `removing a peer closes its tunnels`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        val aid = a.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        val up = a.sync.openTunnel(bid, "media.example", 443)
        b.sync.tunnels.await { it[aid] }
        b.sync.remove(a.id())
        assertTunnelEnds(up)
        up.socket.close()
    }

    @Test fun `turning the relay off closes its tunnels`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        val aid = a.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        val up = a.sync.openTunnel(bid, "media.example", 443)
        b.sync.tunnels.await { it[aid] }
        b.library.set(RelayOnPref, false)
        assertTunnelEnds(up)
        up.socket.close()
    }

    @Test fun `a relay turned off is not offered and refuses tunnels`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        b.library.syncHost.relayAllowed.value = false
        a.sync.offers.await { it[bid]?.takeIf { o -> !o.relay } }
        assertEquals(BYE_RELAY_OFF, assertFailsWith<TunnelException> { a.sync.openTunnel(bid, "media.example", 443) }.reason)
        assertEquals(null, dialed)
    }

    @Test fun `a device with a proxy set does not relay`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        b.library.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
        a.sync.offers.await { it[bid]?.takeIf { o -> !o.relay } }
        assertEquals(BYE_RELAY_OFF, assertFailsWith<TunnelException> { a.sync.openTunnel(bid, "media.example", 443) }.reason)
        assertEquals(null, dialed)
    }

    @Test fun `the relaying device refuses its own network`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop", local = false)
        b.library.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { a.sync.openTunnel(bid, "127.0.0.1", 443) }.reason)
        assertEquals(BYE_REFUSED, assertFailsWith<TunnelException> { a.sync.openTunnel(bid, "localhost", 443) }.reason)
    }

    @Test fun `the relay proxy carries an app request and a CONNECT through the peer`() = runBlocking<Unit> {
        val a = node("Phone")
        val web = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        var head = ""
        thread(isDaemon = true) {
            web.accept().use { s ->
                head = readHead(s.getInputStream())!!
                s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nhi".toByteArray())
            }
        }
        val b = RelayNode("Desktop") { h, p ->
            dialed = h to p
            Socket("127.0.0.1", web.localPort).let { Upstream(it, BufferedInputStream(it.getInputStream())) }
        }.also { nodes += it }
        b.library.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        val relay = a.sync.relayProxy(bid)
        assertEquals("Desktop", relay.deviceName)
        val body = threads.run { relay.okHttp.newCall(Request.Builder().url("http://feeds.example/a?b=1").build()).execute().use { it.body.string() } }
        assertEquals("hi", body)
        assertEquals("feeds.example" to 80, dialed)
        assertTrue(head.startsWith("GET /a?b=1 HTTP/1.1"), head)
        web.close()
    }

    @Test fun `the relay proxy fails closed when the peer does not relay`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid] }
        val relay = a.sync.relayProxy(bid)
        threads.run {
            assertFailsWith<java.io.IOException> { relay.okHttp.newCall(Request.Builder().url("https://media.example/x").build()).execute() }
        }
        assertEquals(null, dialed)
    }

    @Test fun `a device outside the group gets no tunnel`() = runBlocking<Unit> {
        val b = node("Desktop")
        b.library.set(RelayOnPref, true)
        b.sync.start()
        val port = b.sync.boundPort.first { it != null }!!
        val reply = threads.run {
            (syncTls(DeviceIdentity.generate()).socketFactory.createSocket("127.0.0.1", port) as SSLSocket).use { s ->
                s.soTimeout = 5_000
                s.startHandshake()
                DataOutputStream(s.outputStream).writeMessage(Message.Tunnel("media.example", 443))
                val input = DataInputStream(s.inputStream)
                assertIs<Message.Hello>(input.readMessage())
                input.readMessage()
            }
        }
        assertEquals(Message.Bye(BYE_NOT_PAIRED), reply)
        assertEquals(null, dialed)
    }
}
