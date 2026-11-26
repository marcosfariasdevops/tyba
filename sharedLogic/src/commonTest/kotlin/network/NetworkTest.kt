package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okhttp3.Request
import java.io.IOException
import java.net.ServerSocket
import java.net.UnknownHostException
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetworkTest {
    @AfterTest fun reset() = AppNetwork.apply(NetworkSettings())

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
        AppNetwork.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = ""))
        assertEquals("192.168.1.5", AppNetwork.lookup("192.168.1.5").single().hostAddress)
        assertEquals("2001:db8:0:0:0:0:0:1", AppNetwork.lookup("2001:db8::1").single().hostAddress)
        assertEquals("0:0:0:0:0:0:0:1", AppNetwork.lookup("[::1]").single().hostAddress)
        assertFailsWith<UnknownHostException> { AppNetwork.lookup("999.1.1.1") }
    }

    @Test fun `requests go through the proxy and never around it`() {
        val proxy = ServerSocket(0)
        var requestLine = ""
        thread {
            proxy.accept().use { s ->
                requestLine = s.getInputStream().bufferedReader().readLine()
                s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray())
            }
        }
        AppNetwork.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort)))
        val body = AppNetwork.client.newCall(Request.Builder().url("http://example.invalid/feed").build()).execute().use { it.body.string() }
        assertEquals("ok", body)
        assertEquals("GET http://example.invalid/feed HTTP/1.1", requestLine)
        proxy.close()
        assertFailsWith<IOException> { AppNetwork.client.newCall(Request.Builder().url("http://example.invalid/feed").build()).execute() }
    }

    @Test fun `a custom resolver without a URL fails lookups instead of asking the system`() {
        AppNetwork.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = ""))
        assertFailsWith<UnknownHostException> { AppNetwork.lookup("example.com") }
    }
}
