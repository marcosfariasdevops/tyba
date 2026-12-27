package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.hostPort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import java.io.BufferedInputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProxyBridgeTest {
    private val origin = ServerSocket(0)
    private var dialed: Pair<String, Int>? = null
    private val bridge = AppNetwork(OkHttpNetworkEngine).let { network ->
        ProxyBridge(network, SocketLoopbackProxies(network)) { host, port ->
            dialed = host to port
            Socket("127.0.0.1", origin.localPort).let { Upstream(it, BufferedInputStream(it.getInputStream())) }
        }
    }
    private val uri = URI(bridge.address())
    private val auth = "Proxy-Authorization: Basic " + Base64.getEncoder().encodeToString(uri.userInfo.toByteArray())

    private fun send(head: String): Socket = Socket().apply {
        connect(InetSocketAddress("127.0.0.1", uri.port))
        getOutputStream().write(head.toByteArray())
    }

    @Test fun `asks for its password first`() {
        val reply = send("CONNECT example.com:443 HTTP/1.1\r\n\r\n").use { readHead(it.getInputStream()) }
        assertTrue(reply!!.startsWith("HTTP/1.1 407"))
        assertEquals(null, dialed)
    }

    @Test fun `a CONNECT tunnel carries bytes both ways`() {
        thread {
            origin.accept().use { s ->
                val b = ByteArray(4)
                s.getInputStream().read(b)
                s.getOutputStream().write(b.reversedArray())
            }
        }
        send("CONNECT example.com:443 HTTP/1.1\r\n$auth\r\n\r\n").use { s ->
            val input = s.getInputStream()
            assertEquals("HTTP/1.1 200 Connection established", readHead(input))
            s.getOutputStream().write("abcd".toByteArray())
            assertEquals("dcba", String(input.readNBytes(4)))
        }
        assertEquals("example.com" to 443, dialed)
    }

    @Test fun `a plain request goes to its host in origin form, one per connection`() {
        var head = ""
        thread {
            origin.accept().use { s ->
                head = readHead(s.getInputStream())!!
                s.getOutputStream().write("HTTP/1.1 204 No Content\r\n\r\n".toByteArray())
            }
        }
        val reply = send("GET http://feeds.example:8080/a?b=1 HTTP/1.1\r\nHost: feeds.example:8080\r\n$auth\r\nConnection: keep-alive\r\n\r\n").use { readHead(it.getInputStream()) }
        assertEquals("HTTP/1.1 204 No Content", reply)
        assertEquals("feeds.example" to 8080, dialed)
        assertEquals("GET /a?b=1 HTTP/1.1\r\nHost: feeds.example:8080\r\nConnection: close", head)
    }

    @Test fun `bracketed IPv6 targets keep their port`() {
        assertEquals("::1" to 8443, hostPort("[::1]:8443", 443))
        assertEquals("example.com" to 443, hostPort("example.com", 443))
    }
}

class ProxyBridgeUpstreamAuthTest {
    private val network = AppNetwork(OkHttpNetworkEngine)

    private fun bridge() = ProxyBridge(network, SocketLoopbackProxies(network))

    @Test fun `the bridge is used while only a tunnel is set`() {
        assertEquals(null, bridge().url())
        network.apply(NetworkSettings(tunnel = TunnelRoute(1080, "tyba", "pw")))
        assertTrue(bridge().url() != null)
    }

    private fun connect(bridge: ProxyBridge): String? {
        val uri = URI(bridge.address())
        val auth = Base64.getEncoder().encodeToString(uri.userInfo.toByteArray())
        return Socket("127.0.0.1", uri.port).use { s ->
            s.getOutputStream().write("CONNECT example.invalid:443 HTTP/1.1\r\nProxy-Authorization: Basic $auth\r\n\r\n".toByteArray())
            readHead(s.getInputStream())?.lineSequence()?.first()
        }
    }

    @Test fun `the bridge logs in to an HTTP upstream proxy`() {
        val upstream = ServerSocket(0)
        var seen: String? = null
        thread(isDaemon = true) {
            upstream.accept().use { s ->
                val head = readHead(s.getInputStream())!!
                seen = head.lines().firstOrNull { it.startsWith("Proxy-Authorization:") }?.substringAfter(':')?.trim()
                s.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
            }
        }
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", upstream.localPort, "ana", "s3cret")))
        assertEquals("HTTP/1.1 200 Connection established", connect(bridge()))
        assertEquals("Basic " + Base64.getEncoder().encodeToString("ana:s3cret".toByteArray()), seen)
        upstream.close()
    }

    @Test fun `a 407 from the upstream proxy fails the bridge request with a clear reason`() {
        val upstream = ServerSocket(0)
        thread(isDaemon = true) {
            upstream.accept().use { s ->
                readHead(s.getInputStream())
                s.getOutputStream().write("HTTP/1.1 407 Proxy Authentication Required\r\nContent-Length: 0\r\n\r\n".toByteArray())
            }
        }
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", upstream.localPort, "ana", "wrong")))
        assertEquals("HTTP/1.1 502 Proxy Authentication Failed", connect(bridge()))
        upstream.close()
    }

    private fun socks(accept: Boolean): ServerSocket {
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            server.accept().use { s ->
                val i = s.getInputStream()
                val o = s.getOutputStream()
                i.readNBytes(1)
                i.readNBytes(i.read())
                o.write(byteArrayOf(5, 2))
                i.read()
                val user = String(i.readNBytes(i.read()))
                val pass = String(i.readNBytes(i.read()))
                if (!accept || user != "ana" || pass != "s3cret") {
                    o.write(byteArrayOf(1, 1))
                    return@use
                }
                o.write(byteArrayOf(1, 0))
                i.readNBytes(5)
                o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
            }
        }
        return server
    }

    @Test fun `the bridge logs in to a SOCKS5 upstream proxy`() {
        val upstream = socks(accept = true)
        network.apply(NetworkSettings(ProxySetting(ProxyType.SOCKS, "127.0.0.1", upstream.localPort, "ana", "s3cret")))
        assertEquals("HTTP/1.1 200 Connection established", connect(bridge()))
        upstream.close()
    }

    @Test fun `a SOCKS5 login the upstream rejects fails the bridge request with a clear reason`() {
        val upstream = socks(accept = true)
        network.apply(NetworkSettings(ProxySetting(ProxyType.SOCKS, "127.0.0.1", upstream.localPort, "ana", "nope")))
        assertEquals("HTTP/1.1 502 Proxy Authentication Failed", connect(bridge()))
        upstream.close()
    }
}
