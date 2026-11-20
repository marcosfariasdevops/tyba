package io.gitlab.marcosfariasdev.tyba.desktop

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
    private val bridge = ProxyBridge { host, port ->
        dialed = host to port
        Socket("127.0.0.1", origin.localPort).let { ProxyBridge.Upstream(it, BufferedInputStream(it.getInputStream())) }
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
        thread { origin.accept().use { s -> val b = ByteArray(4); s.getInputStream().read(b); s.getOutputStream().write(b.reversedArray()) } }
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
        thread { origin.accept().use { s -> head = readHead(s.getInputStream())!!; s.getOutputStream().write("HTTP/1.1 204 No Content\r\n\r\n".toByteArray()) } }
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
