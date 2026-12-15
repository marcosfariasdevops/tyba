package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.runBlocking
import okhttp3.Request
import java.io.InputStream
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TunnelRouteTest {
    @AfterTest fun reset() {
        AppNetwork.apply(NetworkSettings())
        AppNetwork.tunnelHooks = null
    }

    private fun get(url: String) = AppNetwork.okHttp().newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }

    /** A SOCKS5 proxy that needs "tyba"/"pw", expects the target by name and serves "ok"; [connected] collects the names. */
    private fun socksProxy(connected: MutableList<String>): ServerSocket {
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    s.use {
                        val i = s.getInputStream()
                        val o = s.getOutputStream()
                        i.readNBytes(1)
                        i.readNBytes(i.read())
                        o.write(byteArrayOf(5, 2))
                        i.read()
                        val user = String(i.readNBytes(i.read()))
                        val pass = String(i.readNBytes(i.read()))
                        if (user != "tyba" || pass != "pw") {
                            o.write(byteArrayOf(1, 1))
                            return@use
                        }
                        o.write(byteArrayOf(1, 0))
                        i.readNBytes(3)
                        check(i.read() == 3) { "the proxy should get the name, not an address" }
                        connected += String(i.readNBytes(i.read()))
                        i.readNBytes(2)
                        o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
                        drain(i)
                        o.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray())
                    }
                }
            }
        }
        return server
    }

    private fun drain(i: InputStream) {
        readHead(i)
    }

    @Test fun `the tunnel's SOCKS5 port gets the login and the unresolved name`() {
        val connected = mutableListOf<String>()
        val proxy = socksProxy(connected)
        AppNetwork.apply(NetworkSettings(tunnel = TunnelRoute(proxy.localPort, "tyba", "pw")))
        assertEquals("ok", get("http://example.invalid/feed"))
        assertEquals(listOf("example.invalid"), connected)
        proxy.close()
    }

    @Test fun `the tunnel wins over a proxy`() {
        val viaTunnel = mutableListOf<String>()
        val viaProxy = mutableListOf<String>()
        val tunnel = socksProxy(viaTunnel)
        val proxy = socksProxy(viaProxy)
        AppNetwork.apply(NetworkSettings(ProxySetting(ProxyType.SOCKS, "127.0.0.1", proxy.localPort, "ana", "x"), tunnel = TunnelRoute(tunnel.localPort, "tyba", "pw")))
        assertEquals("ok", get("http://example.invalid/feed"))
        assertEquals(listOf("example.invalid"), viaTunnel)
        assertEquals(emptyList(), viaProxy)
        tunnel.close()
        proxy.close()
    }

    @Test fun `a tunnel that is not up fails closed and nothing connects`() {
        val origin = ServerSocket(0)
        var connections = 0
        thread(isDaemon = true) {
            while (!origin.isClosed) {
                runCatching {
                    origin.accept().close()
                    connections++
                }
            }
        }
        AppNetwork.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        assertTrue(assertFailsWith<TunnelDownException> { get("http://127.0.0.1:${origin.localPort}/") }.message.orEmpty().contains("not up"))
        assertEquals(0, connections)
        origin.close()
    }

    @Test fun `dialLikeApp fails closed the same way`() {
        AppNetwork.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        assertFailsWith<TunnelDownException> { runBlocking { AppNetwork.dialLikeApp("example.invalid", 443) } }
    }
}
