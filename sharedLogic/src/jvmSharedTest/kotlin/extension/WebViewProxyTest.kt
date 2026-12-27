package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.UnknownHostException
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebViewProxyTest {
    private val network = AppNetwork(OkHttpNetworkEngine)
    private val proxies = SocketLoopbackProxies(network)

    private fun send(proxy: WebViewProxy, requestHead: String): String? = Socket("127.0.0.1", proxy.port).use { s ->
        s.getOutputStream().write(requestHead.toByteArray())
        readHead(s.getInputStream())
    }

    @Test fun proxyRequiresAuthAndEnforcesAllowlistOnConnectAndPlainHttp() {
        val policy = WebViewPolicy("ext", listOf("example.org"), exactHosts = listOf("nas"))
        var dialed: Pair<String, Int>? = null
        WebViewProxy(policy, proxies) { h, p ->
            dialed = h to p
            val s = ServerSocket(0)
            s.close()
            error("unexpected dial")
        }.use { proxy ->
            val unauthed = send(proxy, "CONNECT example.org:443 HTTP/1.1\r\n\r\n")
            assertTrue(unauthed.orEmpty().startsWith("HTTP/1.1 407"))
            assertNull(dialed)

            val auth = "Proxy-Authorization: ${proxy.authorization()}"
            val blockedConnect = send(proxy, "CONNECT evil.org:443 HTTP/1.1\r\n$auth\r\n\r\n")
            assertTrue(blockedConnect.orEmpty().startsWith("HTTP/1.1 403"))
            assertNull(dialed)

            val blockedHttp = send(proxy, "GET http://evil-example.org/a HTTP/1.1\r\nHost: evil-example.org\r\n$auth\r\n\r\n")
            assertTrue(blockedHttp.orEmpty().startsWith("HTTP/1.1 403"))
            assertNull(dialed)
        }
    }

    @Test fun proxyRoutesAllowlistedTrafficThroughAppNetworkHttpProxyAndFailsClosedOnBadAuth() {
        val policy = WebViewPolicy("ext", listOf("example.org"))
        val upstream = ServerSocket(0)
        var seenConnect: String? = null
        var seenAuth: String? = null
        thread(isDaemon = true) {
            upstream.accept().use { s ->
                val head = checkNotNull(readHead(s.getInputStream()))
                seenConnect = head.lineSequence().firstOrNull()
                seenAuth = head.lines().firstOrNull { it.startsWith("Proxy-Authorization:") }?.substringAfter(':')?.trim()
                s.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
                s.getInputStream().read()
            }
            upstream.accept().use { s ->
                readHead(s.getInputStream())
                s.getOutputStream().write("HTTP/1.1 407 Proxy Authentication Required\r\nContent-Length: 0\r\n\r\n".toByteArray())
            }
        }

        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", upstream.localPort, "u", "p")))
        WebViewProxies(network, proxies).open(policy).use { proxy ->
            val auth = "Proxy-Authorization: ${proxy.authorization()}"
            Socket("127.0.0.1", proxy.port).use { s ->
                s.getOutputStream().write("CONNECT sub.example.org:443 HTTP/1.1\r\n$auth\r\n\r\n".toByteArray())
                assertEquals("HTTP/1.1 200 Connection established", readHead(s.getInputStream()))
            }
            assertEquals("CONNECT sub.example.org:443 HTTP/1.1", seenConnect)
            assertEquals("Basic " + Base64.getEncoder().encodeToString("u:p".toByteArray()), seenAuth)

            val failed = send(proxy, "CONNECT sub.example.org:443 HTTP/1.1\r\n$auth\r\n\r\n")
            assertEquals("HTTP/1.1 502 Proxy Authentication Failed", failed?.lineSequence()?.firstOrNull())
        }
        upstream.close()
    }

    @Test fun proxyRoutesThroughOriginDialAndFailsClosedWhenWireGuardTunnelIsDown() {
        val origin = ServerSocket(0)
        thread(isDaemon = true) {
            origin.accept().use { s ->
                s.getOutputStream().write("PONG".toByteArray())
            }
        }
        val policy = WebViewPolicy("ext", listOf("example.org"))
        WebViewProxy(policy, proxies) { _, _ ->
            Socket().apply { connect(InetSocketAddress("127.0.0.1", origin.localPort)) }.let { Upstream(it, BufferedInputStream(it.getInputStream())) }
        }.use { proxy ->
            Socket("127.0.0.1", proxy.port).use { s ->
                s.getOutputStream().write("CONNECT example.org:443 HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\n".toByteArray())
                assertEquals("HTTP/1.1 200 Connection established", readHead(s.getInputStream()))
                assertEquals("PONG", String(s.getInputStream().readNBytes(4)))
            }
        }
        origin.close()

        // Active-but-down tunnel must fail closed
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        assertFailsWith<TunnelDownException> { runBlocking { network.dialWebViewUpstream("example.org", 443) } }
        WebViewProxies(network, proxies).open(policy).use { proxy ->
            val downReply = send(proxy, "CONNECT example.org:443 HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\n")
            assertTrue(downReply.orEmpty().startsWith("HTTP/1.1 502"))
        }
    }

    @Test fun dialWebViewUpstreamBlocksDnsRebindingToLoopbackForPublicDomains() {
        // PublicOnlyDns rejects a public name resolving to loopback/LAN, even when the host is in manifest domains
        assertFailsWith<UnknownHostException> {
            runBlocking { network.dialWebViewUpstream("localhost.localdomain", 443) }
        }
        val policy = WebViewPolicy("ext", listOf("example.org"))
        WebViewProxies(network, proxies).open(policy).use { proxy ->
            assertEquals("127.0.0.1:${proxy.port}", proxy.hostPort())
            assertTrue(proxy.address().startsWith("http://"))
        }
    }
}
