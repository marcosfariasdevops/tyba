package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import okio.buffer
import okio.sink
import okio.source
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private class RelayNode(name: String, clock: () -> Long = { System.currentTimeMillis() }, dial: (suspend (String, Int) -> Upstream)? = null) {
    val library: TestGraph = testGraph(clock = clock)
    val sync = if (dial == null) {
        SyncService(library.db, library.prefs, library.syncHost, library.clock, library.syncSockets, library.network, library.loopbackProxies, platformName = name, port = 0, dialEveryMillis = 100)
    } else {
        SyncService(library.db, library.prefs, library.syncHost, library.clock, library.syncSockets, library.network, library.loopbackProxies, platformName = name, port = 0, dialEveryMillis = 100, tunnelDial = dial)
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
    private fun node(name: String, local: Boolean = true, clock: () -> Long = { System.currentTimeMillis() }) = RelayNode(
        name,
        clock,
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

    @Test fun `the relay keeps bytes buffered past the final frame`() = runBlocking<Unit> {
        val tls = JsseSyncSockets().tls(DeviceIdentity.generate())
        tls.syncServerSocket(0).use { listener ->
            tls.syncSocket().use { client ->
                client.soTimeout = 5_000
                client.connect(PeerAddress("127.0.0.1", listener.localPort), 5_000)
                listener.accept().use { server ->
                    server.soTimeout = 5_000
                    val sent = async(threads.dispatcher) {
                        server.startHandshake()
                        server.output.writeMessage(Message.Bye("last frame"))
                        server.output.writeUtf8("data").flush()
                    }
                    client.startHandshake()
                    assertEquals(Message.Bye("last frame"), client.input.readMessage())
                    // why: force read-ahead even when TLS delivered the payload in another record
                    client.input.require(4)
                    assertEquals("data", String(client.asUpstream().input.readNBytes(4)))
                    sent.await()
                }
            }
        }
    }

    @Test fun `a member streams bytes through a relaying peer`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.prefs.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        val aid = a.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        val up = a.sync.openTunnel(bid, "media.example", 443)
        up.socket.use { s ->
            threads.run {
                // why: readNBytes(8) must finish after eight bytes even while the peer keeps the tunnel open
                s.soTimeout = 5_000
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

    // why: on iOS the player opens its stream again as soon as the app is back, which can be before sync has started, let alone reached the peer (#1793)
    @Test fun `a tunnel asked for as sync starts again waits for the peer`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.prefs.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        a.sync.stop()
        assertTrue(a.sync.offers.value.isEmpty())
        val before = async(start = CoroutineStart.UNDISPATCHED) { a.sync.openTunnel(bid, "media.example", 443) }
        a.sync.start()
        val after = async(start = CoroutineStart.UNDISPATCHED) { a.sync.openTunnel(bid, "media.example", 443) }
        listOf(before, after).awaitAll().forEach { it.close() }
    }

    @Test fun `a tunnel through a peer that is away fails at once when sync has run for a while`() = runBlocking<Unit> {
        val now = AtomicLong(System.currentTimeMillis())
        val a = node("Phone", clock = now::get)
        a.sync.start()
        now.addAndGet(60_000)
        val took = measureTime { assertEquals(BYE_NOT_CONNECTED, assertFailsWith<TunnelException> { a.sync.openTunnel("away", "media.example", 443) }.reason) }
        assertTrue(took < 5.seconds, "it waited $took")
    }

    @Test fun `the wait for a peer ends when none comes`() = runBlocking<Unit> {
        val now = AtomicLong(System.currentTimeMillis())
        val a = node("Phone", clock = now::get)
        a.sync.start()
        now.addAndGet(RELAY_RECONNECT_MILLIS - 300)
        val took = measureTime { assertEquals(BYE_NOT_CONNECTED, assertFailsWith<TunnelException> { a.sync.openTunnel("away", "media.example", 443) }.reason) }
        assertTrue(took in 300.milliseconds..5.seconds, "it waited $took")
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
        b.library.prefs.set(RelayOnPref, true)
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
        b.library.prefs.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        val aid = a.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        val up = a.sync.openTunnel(bid, "media.example", 443)
        b.sync.tunnels.await { it[aid] }
        b.library.prefs.set(RelayOnPref, false)
        assertTunnelEnds(up)
        up.socket.close()
    }

    @Test fun `a relay turned off is not offered and refuses tunnels`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        b.library.prefs.set(RelayOnPref, true)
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
        b.library.prefs.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        b.library.prefs.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
        a.sync.offers.await { it[bid]?.takeIf { o -> !o.relay } }
        assertEquals(BYE_RELAY_OFF, assertFailsWith<TunnelException> { a.sync.openTunnel(bid, "media.example", 443) }.reason)
        assertEquals(null, dialed)
    }

    @Test fun `the relaying device refuses its own network`() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop", local = false)
        b.library.prefs.set(RelayOnPref, true)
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
                head = checkNotNull(readHead(s.getInputStream()))
                s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nhi".toByteArray())
            }
        }
        val b = RelayNode("Desktop") { h, p ->
            dialed = h to p
            Socket("127.0.0.1", web.localPort).let { Upstream(it, BufferedInputStream(it.getInputStream())) }
        }.also { nodes += it }
        b.library.prefs.set(RelayOnPref, true)
        pair(a, b)
        val bid = b.id()
        a.sync.offers.await { it[bid]?.takeIf { o -> o.relay } }
        val relay = a.sync.relayProxy(bid)
        assertEquals("Desktop", relay.deviceName)
        val body = threads.run { a.library.network.okHttp(relay).newCall(Request.Builder().url("http://feeds.example/a?b=1").build()).execute().use { it.body.string() } }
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
            assertFailsWith<java.io.IOException> { a.library.network.okHttp(relay).newCall(Request.Builder().url("https://media.example/x").build()).execute() }
        }
        assertEquals(null, dialed)
    }

    @Test fun `a device outside the group gets no tunnel`() = runBlocking<Unit> {
        val b = node("Desktop")
        b.library.prefs.set(RelayOnPref, true)
        b.sync.start()
        val port = checkNotNull(b.sync.boundPort.first { it != null })
        val reply = threads.run {
            (syncContext(DeviceIdentity.generate()).socketFactory.createSocket("127.0.0.1", port) as SSLSocket).use { s ->
                s.soTimeout = 5_000
                s.startHandshake()
                s.outputStream.sink().buffer().writeMessage(Message.Tunnel("media.example", 443))
                val input = s.inputStream.source().buffer()
                assertIs<Message.Hello>(input.readMessage())
                input.readMessage()
            }
        }
        assertEquals(Message.Bye(BYE_NOT_PAIRED), reply)
        assertEquals(null, dialed)
    }
}
