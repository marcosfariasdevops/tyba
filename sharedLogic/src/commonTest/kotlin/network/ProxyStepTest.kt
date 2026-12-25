package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlin.test.Test
import kotlin.test.assertEquals

class ProxyStepTest {
    private val auth = "Basic dHliYTpzZWNyZXQ="
    private val login = "Proxy-Authorization: $auth"

    private fun step(head: String, allow: (String) -> Boolean = { true }) = proxyStep(head, auth, allow)

    @Test fun aRequestWithoutTheLoginIsAskedForIt() {
        val expected = ProxyStep.Refuse("HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"tyba\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
        assertEquals(expected, step("CONNECT example.com:443 HTTP/1.1"))
        assertEquals(expected, step("CONNECT example.com:443 HTTP/1.1\r\nProxy-Authorization: Basic d3Jvbmc="))
    }

    // why: FFmpeg takes the start of its range from the answer, and gives a segment up when the 407 names another
    @Test fun theLoginIsAskedForAtTheStartOfTheRange() {
        for ((range, start) in mapOf("bytes=500-999" to "500", "bytes=7-" to "7")) {
            val expected = "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"tyba\"\r\nContent-Range: bytes $start-$start\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            assertEquals(ProxyStep.Refuse(expected), step("GET http://h.example/a.mp4 HTTP/1.1\r\nrange: $range"))
        }
    }

    @Test fun aMalformedRequestLineIsDropped() {
        assertEquals(ProxyStep.Drop, step("CONNECT example.com:443\r\n$login"))
        assertEquals(ProxyStep.Drop, step(""))
    }

    @Test fun connectDialsTheAuthorityWith443AsTheDefaultPort() {
        assertEquals(ProxyStep.Dial("example.com", 443, null), step("CONNECT example.com:443 HTTP/1.1\r\n$login"))
        assertEquals(ProxyStep.Dial("::1", 8443, null), step("CONNECT [::1]:8443 HTTP/1.1\r\nproxy-authorization:  $auth "))
        assertEquals(ProxyStep.Dial("example.com", 443, null), step("CONNECT example.com HTTP/1.1\r\n$login"))
    }

    @Test fun aPlainRequestIsForwardedInOriginFormWithoutTheProxyHeaders() {
        val head = "GET http://feeds.example:8080/a?b=1 HTTP/1.1\r\nHost: feeds.example:8080\r\n$login\r\nProxy-Connection: keep-alive\r\nConnection: keep-alive"
        assertEquals(ProxyStep.Dial("feeds.example", 8080, "GET /a?b=1 HTTP/1.1\r\nHost: feeds.example:8080\r\nConnection: close\r\n\r\n"), step(head))
        assertEquals(ProxyStep.Dial("h.example", 80, "HEAD / HTTP/1.0\r\nConnection: close\r\n\r\n"), step("HEAD http://h.example HTTP/1.0\r\n$login"))
        assertEquals(ProxyStep.Dial("::1", 80, "GET /x HTTP/1.1\r\nConnection: close\r\n\r\n"), step("GET http://[::1]/x HTTP/1.1\r\n$login"))
    }

    @Test fun anythingButAbsoluteHttpIsABadGateway() {
        val bad = ProxyStep.Refuse("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
        assertEquals(bad, step("GET https://h.example/ HTTP/1.1\r\n$login"))
        assertEquals(bad, step("GET /relative HTTP/1.1\r\n$login"))
        assertEquals(bad, step("GET http:// HTTP/1.1\r\n$login"))
    }

    @Test fun whatAnAddressMayNotHoldIsEscapedAfterTheHost() {
        assertEquals(ProxyStep.Dial("h.example", 443, "GET /%5B1%5D%7Ca%25z?b=%7Bc%7D%2F HTTP/1.1\r\nConnection: close\r\n\r\n"), step("GET http://h.example:443/[1]|a%z?b={c}%2F HTTP/1.1\r\n$login"))
        val bad = ProxyStep.Refuse("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
        for (host in listOf("h|x", "h.example\\", "h%z", "[h")) assertEquals(bad, step("GET http://$host/a|b HTTP/1.1\r\n$login"), host)
    }

    @Test fun aHostThePolicyRefusesIsForbiddenBeforeAnyDial() {
        val forbidden = ProxyStep.Refuse("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
        assertEquals(forbidden, step("CONNECT evil.example:443 HTTP/1.1\r\n$login") { it != "evil.example" })
        assertEquals(forbidden, step("GET http://evil.example/ HTTP/1.1\r\n$login") { it != "evil.example" })
    }

    @Test fun aFailedDialSaysWhetherTheProxyLoginWasRefused() {
        assertEquals("HTTP/1.1 502 Proxy Authentication Failed\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", gatewayFailure(ProxyAuthException("no")))
        assertEquals("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", gatewayFailure(okio.IOException("down")))
        assertEquals("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", gatewayFailure(IllegalStateException("x")))
        assertEquals("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", gatewayFailure(null))
    }

    @Test fun theAddressCarriesTheLogin() {
        val proxy = object : LoopbackProxy {
            override val port = 4321
            override val user = "tyba"
            override val password = "pw"
            override fun authorization() = auth
            override fun close() {}
        }
        assertEquals("http://tyba:pw@127.0.0.1:4321", proxy.address())
    }
}
