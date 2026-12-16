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

class NetworkEngineTest {
    @AfterTest fun reset() = AppNetwork.apply(NetworkSettings())

    @Test fun `a malformed IP literal fails like an unknown host`() {
        AppNetwork.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = ""))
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
        val body = AppNetwork.okHttp().newCall(Request.Builder().url("http://example.invalid/feed").build()).execute().use { it.body.string() }
        assertEquals("ok", body)
        assertEquals("GET http://example.invalid/feed HTTP/1.1", requestLine)
        proxy.close()
        assertFailsWith<IOException> { AppNetwork.okHttp().newCall(Request.Builder().url("http://example.invalid/feed").build()).execute() }
    }

    @Test fun `a custom resolver without a URL fails lookups instead of asking the system`() {
        AppNetwork.apply(NetworkSettings(doh = DohProvider.CUSTOM, dohUrl = ""))
        assertFailsWith<UnknownHostException> { AppNetwork.lookup("example.com") }
    }
}
