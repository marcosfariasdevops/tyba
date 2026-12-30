package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readByteArray
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val ESTABLISHED = "HTTP/1.1 200 Connection established"

class ConnectionProxyTest {
    private val sockets = PipeSockets()
    private val dialed = mutableListOf<String>()
    private val upstreams = mutableListOf<PipeEnd>()

    private fun TestScope.proxy(connections: Int = 4, allowHost: (String) -> Boolean = { true }, dial: suspend (String, Int) -> Unit = { _, _ -> }) = ConnectionProxy(sockets, backgroundScope, Semaphore(connections), allowHost) { host, port ->
        dialed += "$host:$port"
        dial(host, port)
        pipe().let { (ours, theirs) ->
            upstreams += theirs
            ours
        }
    }.also { assertEquals(4321, it.port) }

    private suspend fun PipeEnd.connect(proxy: LoopbackProxy, target: String = "a.example:443") = output.writeHead("CONNECT $target HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\n")

    private suspend fun PipeEnd.status() = input.readHead()?.lines()?.first()

    private suspend fun PipeEnd.ended() = input.readAvailable(ByteArray(1)) == -1

    @Test fun itListensFromTheFirstReadOfThePort() = runTest {
        val proxy = ConnectionProxy(sockets, backgroundScope) { _, _ -> error("no dial") }
        assertEquals(0, sockets.listening)
        proxy.port
        proxy.port
        assertEquals(1, sockets.listening)
    }

    @Test fun aProxyThatClosesWhileItWaitsForAClientGivesItsPlaceBack() = runTest {
        val places = Semaphore(1)
        val proxy = ConnectionProxy(sockets, backgroundScope, places) { _, _ -> error("no dial") }
        proxy.port
        runCurrent()
        assertEquals(0, places.availablePermits)
        proxy.close()
        runCurrent()
        assertEquals(1, places.availablePermits)
    }

    @Test fun aConnectIsJoinedToWhatTheDialOpened() = runTest {
        val proxy = proxy()
        val client = sockets.client()
        client.connect(proxy)
        assertEquals(ESTABLISHED, client.status())
        assertEquals(listOf("a.example:443"), dialed)
        client.output.writeHead("hello")
        assertEquals("hello", upstreams.single().input.readByteArray(5).decodeToString())
        upstreams.single().output.writeHead("there")
        assertEquals("there", client.input.readByteArray(5).decodeToString())
    }

    @Test fun bytesSentRightAfterTheHeadReachTheUpstream() = runTest {
        val proxy = proxy()
        val client = sockets.client()
        client.output.writeHead("CONNECT a.example:443 HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\nearly")
        assertEquals(ESTABLISHED, client.status())
        assertEquals("early", upstreams.single().input.readByteArray(5).decodeToString())
    }

    @Test fun aPlainRequestIsSentOnInOriginForm() = runTest {
        val proxy = proxy()
        val client = sockets.client()
        client.output.writeHead("GET http://a.example/x HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\n")
        runCurrent()
        assertEquals(listOf("a.example:80"), dialed)
        assertEquals("GET /x HTTP/1.1\r\nConnection: close", upstreams.single().input.readHead())
    }

    @Test fun aClientWithoutTheLoginReachesNothing() = runTest {
        proxy()
        val client = sockets.client()
        client.output.writeHead("GET http://a.example/ HTTP/1.1\r\n\r\n")
        assertEquals("HTTP/1.1 407 Proxy Authentication Required", client.status())
        assertTrue(client.ended())
        assertEquals(emptyList(), dialed)
    }

    @Test fun aConnectMayAnswerThe407OnItsOwnConnection() = runTest {
        val proxy = proxy()
        val client = sockets.client()
        client.output.writeHead("CONNECT a.example:443 HTTP/1.1\r\n\r\n")
        val refusal = client.input.readHead().orEmpty()
        assertTrue(refusal.startsWith("HTTP/1.1 407 "))
        assertFalse("Connection: close" in refusal)
        client.connect(proxy)
        assertEquals(ESTABLISHED, client.status())
    }

    @Test fun guessingTheLoginEndsTheConnection() = runTest {
        proxy()
        val client = sockets.client()
        repeat(3) {
            client.output.writeHead("CONNECT a.example:443 HTTP/1.1\r\nProxy-Authorization: Basic guess$it\r\n\r\n")
            assertEquals("HTTP/1.1 407 Proxy Authentication Required", client.status())
        }
        assertTrue(client.ended())
        assertEquals(emptyList(), dialed)
    }

    @Test fun aRefusedHostGetsNoDial() = runTest {
        val proxy = proxy(allowHost = { it != "a.example" })
        val client = sockets.client()
        client.connect(proxy)
        assertEquals("HTTP/1.1 403 Forbidden", client.status())
        assertTrue(client.ended())
        assertEquals(emptyList(), dialed)
    }

    @Test fun aDialThatFailsIsABadGateway() = runTest {
        val proxy = proxy { host, _ -> throw if (host == "a.example") IOException("no route") else ProxyAuthException("login") }
        val first = sockets.client()
        first.connect(proxy)
        assertEquals("HTTP/1.1 502 Bad Gateway", first.status())
        assertTrue(first.ended())
        val second = sockets.client()
        second.connect(proxy, "b.example:443")
        assertEquals("HTTP/1.1 502 Proxy Authentication Failed", second.status())
    }

    @Test fun aHeadLargerThanTheLimitIsDropped() = runTest {
        proxy()
        val client = sockets.client()
        client.output.writeFully(ByteArray(64 * 1024) { 'a'.code.toByte() })
        client.output.flush()
        assertTrue(client.ended())
        assertEquals(emptyList(), dialed)
    }

    @Test fun aClientThatSendsNoHeadIsDroppedAfterThirtySeconds() = runTest {
        proxy()
        val client = sockets.client()
        client.output.writeHead("CONNECT a.exam")
        assertTrue(client.ended())
        assertEquals(30_000, currentTime)
    }

    @Test fun aClientPastTheLimitWaitsForAnotherToLeave() = runTest {
        val proxy = proxy(connections = 1)
        val first = sockets.client()
        first.connect(proxy)
        assertEquals(ESTABLISHED, first.status())
        val second = sockets.client()
        second.connect(proxy, "b.example:443")
        runCurrent()
        assertEquals(listOf("a.example:443"), dialed)
        first.close()
        upstreams.first().close()
        assertEquals(ESTABLISHED, second.status())
        assertEquals(listOf("a.example:443", "b.example:443"), dialed)
    }

    @Test fun theEndOfOneSideLeavesTheOtherOpen() = runTest {
        val proxy = proxy()
        val client = sockets.client()
        client.connect(proxy)
        client.status()
        client.output.flushAndClose()
        val upstream = upstreams.single()
        assertTrue(upstream.ended())
        upstream.output.writeHead("late")
        assertEquals("late", client.input.readByteArray(4).decodeToString())
        upstream.output.flushAndClose()
        assertTrue(client.ended())
    }

    @Test fun anUpstreamThatBreaksEndsTheClient() = runTest {
        val proxy = proxy()
        val client = sockets.client()
        client.connect(proxy)
        client.status()
        upstreams.single().output.cancel(IOException("reset"))
        assertTrue(client.ended())
    }

    @Test fun aHalfOpenConnectionEndsOnceNothingMoves() = runTest {
        val (a, client) = pipe()
        val (b, server) = pipe()
        val joined = launch { splice(a, b, 1.minutes) }
        client.output.flushAndClose()
        server.output.writeHead("x")
        advanceTimeBy(50.seconds)
        server.output.writeHead("y")
        advanceTimeBy(65.seconds)
        assertTrue(joined.isActive, "bytes moved in the last minute")
        advanceTimeBy(60.seconds)
        assertTrue(joined.isCompleted)
    }

    @Test fun anOpenConnectionMayStayIdle() = runTest {
        val (a, client) = pipe()
        val (b, server) = pipe()
        val joined = launch { splice(a, b, 1.minutes) }
        delay(60.minutes)
        assertTrue(joined.isActive)
        client.close()
        server.close()
    }

    @Test fun closingTheProxyEndsItsConnectionsAndADialUnderWay() = runTest {
        val proxy = proxy { host, _ -> if (host == "slow.example") awaitCancellation() }
        val client = sockets.client()
        client.connect(proxy)
        client.status()
        val waiting = sockets.client()
        waiting.connect(proxy, "slow.example:443")
        runCurrent()
        proxy.close()
        assertTrue(client.ended())
        assertTrue(waiting.ended())
        assertTrue(upstreams.single().ended())
        assertTrue(sockets.listenerClosed)
        assertFalse(proxy.open)
    }

    @Test fun aLostListenerIsReportedSoAnotherProxyCanTakeItsPlace() = runTest {
        val proxy = proxy()
        assertTrue(proxy.open)
        sockets.clients.close()
        advanceTimeBy(5.seconds)
        assertFalse(proxy.open)
        assertTrue(sockets.listenerClosed)
    }

    @Test fun twoProxiesHaveDifferentLogins() = runTest {
        assertFalse(proxy().password == proxy().password)
        assertEquals(24, proxy().password.length)
    }

    @Test fun aHeadIsReadWithoutTakingWhatFollowsIt() = runTest {
        val (a, b) = pipe()
        a.output.writeHead("one\r\n\r\ntwo")
        a.output.flushAndClose()
        assertEquals("one", b.input.readHead())
        assertEquals("two", b.input.readByteArray(3).decodeToString())
        assertNull(b.input.readHead())
    }
}
