package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okhttp3.Request
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProxyAuthTest {
    @AfterTest fun reset() = AppNetwork.apply(NetworkSettings())

    private val basic = "Basic " + Base64.getEncoder().encodeToString("ana:s3cret".toByteArray())

    private fun get(url: String) = AppNetwork.okHttp().newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }

    /** An HTTP proxy that asks for Basic credentials with a 407 and serves "ok" once it gets them; [seen] collects the requests' Proxy-Authorization. */
    private fun httpProxy(seen: MutableList<String?>): ServerSocket {
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    s.use {
                        val lines = readLines(s.getInputStream())
                        val auth = lines.firstOrNull { it.startsWith("Proxy-Authorization:", true) }?.substringAfter(':')?.trim()
                        seen += auth
                        val reply = if (auth == basic) {
                            "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                        } else {
                            "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"p\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        }
                        s.getOutputStream().write(reply.toByteArray())
                    }
                }
            }
        }
        return server
    }

    @Test fun `an HTTP proxy gets the login after its 407`() {
        val seen = mutableListOf<String?>()
        val proxy = httpProxy(seen)
        AppNetwork.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort, "ana", "s3cret")))
        assertEquals("ok", get("http://example.invalid/feed"))
        assertEquals(basic, seen.last())
        proxy.close()
    }

    @Test fun `a wrong or missing HTTP login fails closed with a clear error`() {
        val proxy = httpProxy(mutableListOf())
        AppNetwork.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort, "ana", "wrong")))
        assertTrue(assertFailsWith<ProxyAuthException> { get("http://example.invalid/feed") }.message.orEmpty().contains("rejected"))
        AppNetwork.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort)))
        assertTrue(assertFailsWith<ProxyAuthException> { get("http://example.invalid/feed") }.message.orEmpty().contains("needs a username"))
        proxy.close()
    }

    /** A SOCKS5 proxy that requires username/password; on a good login it expects a CONNECT by name, answers success and serves "ok". */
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
                        if (user != "ana" || pass != "s3cret") {
                            o.write(byteArrayOf(1, 1))
                            return@use
                        }
                        o.write(byteArrayOf(1, 0))
                        i.readNBytes(3)
                        val type = i.read()
                        check(type == 3) { "the proxy should get the name, not an address" }
                        connected += String(i.readNBytes(i.read()))
                        i.readNBytes(2)
                        o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
                        readLines(i)
                        o.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray())
                    }
                }
            }
        }
        return server
    }

    @Test fun `a SOCKS5 proxy gets the login and the unresolved name`() {
        val connected = mutableListOf<String>()
        val proxy = socksProxy(connected)
        AppNetwork.apply(NetworkSettings(ProxySetting(ProxyType.SOCKS, "127.0.0.1", proxy.localPort, "ana", "s3cret")))
        assertEquals("ok", get("http://example.invalid/feed"))
        assertEquals(listOf("example.invalid"), connected)
        proxy.close()
    }

    @Test fun `a rejected SOCKS5 login fails closed with a clear error`() {
        val proxy = socksProxy(mutableListOf())
        AppNetwork.apply(NetworkSettings(ProxySetting(ProxyType.SOCKS, "127.0.0.1", proxy.localPort, "ana", "nope")))
        assertTrue(assertFailsWith<ProxyAuthException> { get("http://example.invalid/feed") }.message.orEmpty().contains("rejected"))
        proxy.close()
    }

    @Test fun `the address text never carries the login`() {
        assertEquals("socks5://h:1", ProxySetting(ProxyType.SOCKS, "h", 1, "ana", "s3cret").encode())
    }
}

private fun readLines(input: InputStream): List<String> {
    val lines = mutableListOf<String>()
    val line = StringBuilder()
    while (true) {
        val b = input.read()
        if (b < 0) break
        if (b == '\n'.code) {
            if (line.isEmpty()) break
            lines += line.toString()
            line.clear()
        } else if (b != '\r'.code) {
            line.append(b.toChar())
        }
    }
    return lines
}
