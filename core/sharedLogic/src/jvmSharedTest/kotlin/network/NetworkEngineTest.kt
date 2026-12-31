package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okhttp3.Request
import java.io.IOException
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class NetworkEngineTest {
    private val network = AppNetwork(OkHttpNetworkEngine)

    @Test fun `a malformed IP literal fails like an unknown host`() {
        network.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = ""))
        assertFailsWith<UnknownHostException> { network.lookup("999.1.1.1") }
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
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort)))
        val body = network.okHttp().newCall(Request.Builder().url("http://example.invalid/feed").build()).execute().use { it.body.string() }
        assertEquals("ok", body)
        assertEquals("GET http://example.invalid/feed HTTP/1.1", requestLine)
        proxy.close()
        assertFailsWith<IOException> { network.okHttp().newCall(Request.Builder().url("http://example.invalid/feed").build()).execute() }
    }

    @Test fun `a custom resolver without a URL fails lookups instead of asking the system`() {
        network.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = ""))
        assertFailsWith<UnknownHostException> { network.lookup("example.com") }
    }

    private fun behindHttpProxy(proxy: ServerSocket) = AppNetwork { OkHttpNetworkEngine(it, proxyReplyTimeoutMillis = 300) }
        .apply { apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort))) }

    @Test fun `an HTTP proxy that never answers CONNECT fails the dial and gets its connection back`() {
        ServerSocket(0).use { proxy ->
            val hungUp = CompletableFuture<Int>()
            thread(isDaemon = true) {
                proxy.accept().use { s ->
                    readHead(s.getInputStream())
                    hungUp.complete(s.getInputStream().read())
                }
            }
            val dial = CompletableFuture.supplyAsync { runCatching { behindHttpProxy(proxy).okHttpEngine.dial("a.example", 443, publicOnly = false) } }
            assertIs<SocketTimeoutException>(dial.get(10, TimeUnit.SECONDS).exceptionOrNull())
            assertEquals(-1, hungUp.get(10, TimeUnit.SECONDS))
        }
    }

    @Test fun `the time limit for CONNECT ends with its answer, so a quiet connection stays open`() {
        ServerSocket(0).use { proxy ->
            thread(isDaemon = true) {
                proxy.accept().use { s ->
                    readHead(s.getInputStream())
                    s.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
                    s.getInputStream().read()
                }
            }
            behindHttpProxy(proxy).okHttpEngine.dial("a.example", 443, publicOnly = false).use {
                assertEquals(0, assertIs<SocketUpstream>(it).socket.soTimeout)
            }
        }
    }
}
