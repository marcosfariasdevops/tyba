package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.utils.io.readByteArray
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val PUBLIC = "93.184.216.34"
private const val OTHER_PUBLIC = "93.184.216.35"
private const val LAN = "192.168.1.7"

class AppDialerTest {
    private val network = AppNetwork { FakeNetworkEngine() }
    private val doh = mutableListOf<String>()
    private var dohAnswer = listOf(PUBLIC)

    private fun dialer(sockets: PipeSockets) = AppDialer(network, sockets) { url, host ->
        doh += "$url $host"
        dohAnswer.map(::resolveLiteral)
    }

    private suspend fun AppDialer.dial(host: String, publicOnly: Boolean = true, route: Route = Route.APP) = dial(host, 443, route, publicOnly)

    /** The peer of each connection is an HTTP proxy that opens every tunnel. */
    private fun TestScope.httpProxy(sockets: PipeSockets, reply: String = "HTTP/1.1 200 OK\r\n\r\n", heads: MutableList<String?> = mutableListOf()) = heads.also {
        sockets.onConnect = { peer ->
            backgroundScope.launch {
                heads += peer.input.readHead()?.lines()?.first()
                peer.output.writeHead(reply)
            }
        }
    }

    @Test fun theConnectionGoesToTheAddressThatWasCheckedAndTheNameIsResolvedOnce() = runTest {
        // why: a rebinding name answers with a public address first and a local one the next time
        val sockets = PipeSockets(mapOf("rebind.example" to listOf(listOf(PUBLIC), listOf(LAN))))
        dialer(sockets).dial("rebind.example")
        assertEquals(listOf("rebind.example"), sockets.resolved)
        assertEquals(listOf("$PUBLIC:443"), sockets.tried)
    }

    @Test fun aPublicNameThatResolvesOnlyToLocalAddressesIsRefusedBeforeAnyConnection() = runTest {
        for (local in listOf(LAN, "127.0.0.1", "10.0.0.1", "169.254.1.1", "0.0.0.0", "::1", "fe80::1", "fc00::1", "::ffff:127.0.0.1", "100.64.0.1")) {
            val sockets = PipeSockets(mapOf("evil.example" to listOf(listOf(local))))
            assertTrue(assertFailsWith<IOException>(local) { dialer(sockets).dial("evil.example") }.message.orEmpty().contains("local addresses"))
            assertEquals(emptyList(), sockets.tried)
        }
    }

    @Test fun theLocalAddressesOfAMixedAnswerAreNeverTried() = runTest {
        val sockets = PipeSockets(mapOf("mixed.example" to listOf(listOf(LAN, PUBLIC, "::1"))), mapOf(PUBLIC to Peer.REFUSES))
        assertFailsWith<IOException> { dialer(sockets).dial("mixed.example") }
        assertEquals(listOf("$PUBLIC:443"), sockets.tried)
    }

    @Test fun aNumberThatReadsAsALocalAddressIsFilteredLikeAName() = runTest {
        val sockets = PipeSockets(mapOf("127.1" to listOf(listOf("127.0.0.1"))))
        assertFailsWith<IOException> { dialer(sockets).dial("127.1") }
        assertEquals(emptyList(), sockets.tried)
    }

    @Test fun withoutTheFilterALocalAnswerIsUsed() = runTest {
        val sockets = PipeSockets(mapOf("nas.example" to listOf(listOf(LAN))))
        dialer(sockets).dial("nas.example", publicOnly = false)
        assertEquals(listOf("$LAN:443"), sockets.tried)
    }

    @Test fun aHostThatIsLocalByNameOrALiteralPassesTheFilter() = runTest {
        val sockets = PipeSockets(mapOf("nas.lan" to listOf(listOf(LAN))))
        dialer(sockets).dial("nas.lan")
        dialer(sockets).dial("[::1]")
        dialer(sockets).dial(LAN)
        assertEquals(listOf("nas.lan"), sockets.resolved)
        assertEquals(listOf("$LAN:443", "0:0:0:0:0:0:0:1:443", "$LAN:443"), sockets.tried)
    }

    @Test fun aNameAsksTheChosenResolverAndALocalNameTheSystem() = runTest {
        network.apply(NetworkSettings(doh = DohProvider.QUAD9))
        val sockets = PipeSockets(mapOf("nas.lan" to listOf(listOf(LAN))))
        val dialer = dialer(sockets)
        dialer.dial("a.example")
        dialer.dial("nas.lan")
        assertEquals(listOf("https://dns.quad9.net/dns-query a.example"), doh)
        assertEquals(listOf("nas.lan"), sockets.resolved)
    }

    @Test fun theChosenResolversAnswerIsFilteredToo() = runTest {
        network.apply(NetworkSettings(doh = DohProvider.QUAD9))
        dohAnswer = listOf(LAN)
        val sockets = PipeSockets()
        assertFailsWith<IOException> { dialer(sockets).dial("evil.example") }
        assertEquals(emptyList(), sockets.tried)
    }

    @Test fun aResolverThatCannotBeUsedFailsTheLookupInsteadOfAskingTheSystem() = runTest {
        val sockets = PipeSockets(mapOf("a.example" to listOf(listOf(PUBLIC))))
        for (url in listOf("", "http://dns.example/q", "nonsense")) {
            network.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = url))
            assertFailsWith<IOException> { dialer(sockets).dial("a.example") }
        }
        network.apply(NetworkSettings(doh = DohProvider.GOOGLE))
        assertFailsWith<IOException> { AppDialer(network, sockets) { _, _ -> throw IOException("no answer") }.dial("a.example") }
        assertEquals(emptyList(), sockets.resolved)
        assertEquals(emptyList(), sockets.tried)
    }

    @Test fun theProxyGetsTheNameAndNoLookupLeaves() = runTest {
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "proxy.example", 8080), DohProvider.QUAD9))
        val sockets = PipeSockets(mapOf("proxy.example" to listOf(listOf(LAN))))
        val heads = httpProxy(sockets)
        dialer(sockets).dial("a.example")
        assertEquals(listOf("proxy.example"), sockets.resolved)
        assertEquals(emptyList(), doh)
        assertEquals(listOf("$LAN:8080"), sockets.tried)
        assertEquals(listOf<String?>("CONNECT a.example:443 HTTP/1.1"), heads)
    }

    @Test fun aProxyThatFailsIsNeverGoneAround() = runTest {
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, LAN, 8080)))
        val down = PipeSockets(mapOf("a.example" to listOf(listOf(PUBLIC))), mapOf(LAN to Peer.REFUSES))
        assertFailsWith<IOException> { dialer(down).dial("a.example") }
        assertEquals(listOf("$LAN:8080"), down.tried)
        val refusing = PipeSockets(mapOf("a.example" to listOf(listOf(PUBLIC))))
        httpProxy(refusing, "HTTP/1.1 407 No\r\n\r\n")
        assertEquals("The HTTP proxy needs a username and password", assertFailsWith<ProxyAuthException> { dialer(refusing).dial("a.example") }.message)
        assertEquals(listOf("$LAN:8080"), refusing.tried)
        assertTrue(refusing.made.single().first.closed, "the refused connection is closed")
    }

    @Test fun aProxyThatNeverAnswersIsLeftAfterTenSeconds() = runTest {
        network.apply(NetworkSettings(ProxySetting(ProxyType.SOCKS, LAN, 1080)))
        val sockets = PipeSockets()
        assertFailsWith<IOException> { dialer(sockets).dial("a.example") }
        assertEquals(10_000, currentTime)
        assertTrue(sockets.made.single().first.closed)
    }

    @Test fun theTunnelTakesTheAppRouteWithItsOwnLogin() = runTest {
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, LAN, 8080), tunnel = TunnelRoute(9050, "u", "p")))
        val sockets = PipeSockets()
        httpProxy(sockets)
        val dialing = backgroundScope.async { dialer(PipeSockets().also { tunnelSockets = it }).dial("a.example") }
        runCurrent()
        assertEquals(listOf("127.0.0.1:9050"), tunnelSockets.tried)
        val peer = tunnelSockets.made.single().second
        peer.input.readByteArray(4)
        peer.output.writeFully(byteArrayOf(5, 2, 1, 0, 5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        peer.output.flush()
        assertSame(tunnelSockets.made.single().first, dialing.await())
        dialer(sockets).dial("a.example", route = Route.OUTSIDE_TUNNEL)
        assertEquals(listOf("$LAN:8080"), sockets.tried)
    }

    private lateinit var tunnelSockets: PipeSockets

    @Test fun aTunnelThatIsNotUpOpensNothing() = runTest {
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        val sockets = PipeSockets(mapOf("a.example" to listOf(listOf(PUBLIC))))
        assertFailsWith<TunnelDownException> { dialer(sockets).dial("a.example") }
        assertEquals(emptyList(), sockets.resolved + sockets.tried)
    }

    @Test fun theNextAddressIsTriedOnceTheLastFailedOrIsSlow() = runTest {
        val sockets = PipeSockets(peers = mapOf(PUBLIC to Peer.SILENT, LAN to Peer.REFUSES))
        val connection = sockets.connectAny("a.example", listOf(LAN, PUBLIC, OTHER_PUBLIC).map(::resolveLiteral), 443)
        assertEquals(listOf("$LAN:443", "$PUBLIC:443", "$OTHER_PUBLIC:443"), sockets.tried)
        assertEquals(250, currentTime)
        assertFalse((connection as PipeEnd).closed)
    }

    @Test fun noAddressThatAnswersIsAFailure() = runTest {
        val sockets = PipeSockets(peers = mapOf(PUBLIC to Peer.REFUSES))
        assertFailsWith<IOException> { sockets.connectAny("a.example", listOf(resolveLiteral(PUBLIC)), 443) }
        assertFailsWith<IOException> { sockets.connectAny("a.example", emptyList(), 443) }
    }

    @Test fun aDialThatIsCancelledClosesItsConnection() = runTest {
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, LAN, 8080)))
        val sockets = PipeSockets()
        val dialing = launch { dialer(sockets).dial("a.example") }
        runCurrent()
        dialing.cancelAndJoin()
        assertTrue(sockets.made.single().first.closed)
    }
}
