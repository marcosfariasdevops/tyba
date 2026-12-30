package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetworkTest {
    private val network = testGraph().network

    @Test fun `proxy text round-trips and rejects the rest`() {
        assertEquals(ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050), parseProxy("socks5://127.0.0.1:9050"))
        assertEquals(ProxySetting(ProxyType.HTTP, "::1", 8080), parseProxy(ProxySetting(ProxyType.HTTP, "::1", 8080).encode()))
        listOf("", "127.0.0.1:9050", "ftp://h:1", "http://h", "http://h:0", "http://h:70000", "http://u:p@h:1", "http://h:1/x")
            .forEach { assertNull(parseProxy(it), it) }
    }

    @Test fun `a custom resolver must be https`() {
        assertEquals("https://dns.example/dns-query", parseDohUrl(" https://dns.example/dns-query "))
        assertNull(parseDohUrl("http://dns.example/dns-query"))
        assertNull(parseDohUrl("dns.example"))
    }

    @Test fun `every preset is an https URL with literal bootstrap addresses`() {
        DohProvider.entries.filter { it.url.isNotEmpty() }.forEach { p ->
            assertEquals(p.url, parseDohUrl(p.url), p.name)
            assertTrue(p.bootstrap.any { '.' in it }, p.name)
            // why: a hostname here would send the bootstrap itself to the system resolver
            p.bootstrap.forEach { assertTrue(it.all { c -> c.isDigit() || c in "abcdef.:" }, "${p.name} $it") }
        }
    }

    @Test fun `local names never reach the public resolver`() {
        listOf("localhost", "nas", "piped.lan", "printer.local", "box.home.arpa").forEach { assertTrue(isLocalName(it), it) }
        assertTrue(!isLocalName("example.com"))
    }

    @Test fun `IP literals resolve to themselves without any resolver`() {
        network.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = ""))
        assertEquals("192.168.1.5", network.lookup("192.168.1.5").single().hostAddress)
        assertEquals("2001:db8:0:0:0:0:0:1", network.lookup("2001:db8::1").single().hostAddress)
        assertEquals("0:0:0:0:0:0:0:1", network.lookup("[::1]").single().hostAddress)
    }

    @Test fun `a tunnel that is on but not up and has no control fails closed`() = runBlocking {
        network.tunnelHooks = null
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        assertFailsWith<TunnelDownException> { network.ensureTunnel() }
        network.apply(NetworkSettings(tunnel = TunnelRoute(1080)))
        network.ensureTunnel()
        network.apply(NetworkSettings())
        network.ensureTunnel()
    }

    @Test fun `a request waits for the stored settings and fails closed when they cannot be read`() = runBlocking<Unit> {
        val startup = Job()
        network.startup = startup
        // why: mpv and ffmpeg go through the bridge until the stored settings say whether they may leave directly
        assertTrue(network.routed)
        val request = async { network.ensureTunnel() }
        delay(100)
        assertTrue(request.isActive)
        startup.complete()
        request.await()
        assertFalse(network.routed)
        network.startup = Job().apply { completeExceptionally(IllegalStateException("unreadable")) }
        assertTrue(network.routed)
        assertFailsWith<IOException> { network.ensureTunnel() }
    }

    @Test fun `the login message names the proxy kind and what is wrong`() {
        network.apply(NetworkSettings(ProxySetting(ProxyType.SOCKS, "127.0.0.1", 1080, "ana", "x")))
        assertEquals("The SOCKS5 proxy rejected the username or password", network.authMessage())
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", 8080)))
        assertEquals("The HTTP proxy needs a username and password", network.authMessage())
    }
}
