package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.ktor.utils.io.readByteArray
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

class ProxyHandshakeTest {
    private val proxy = ProxySetting(ProxyType.HTTP, "proxy.lan", 8080)
    private val ends = pipe()
    private val ours = ends.first
    private val theirs = ends.second

    private suspend fun answer(vararg values: Int) {
        theirs.output.writeFully(bytes(*values))
        theirs.output.flush()
    }

    private fun TestScope.socks(host: String, user: String = "", password: String = "") = backgroundScope.async { runCatchingExceptions { ours.socks5Connect(host, 443, user, password, "login") } }

    @Test fun anHttpProxyGetsTheNameAndTheLogin() = runTest {
        val done = async { ours.httpConnect("a.example", 443, proxy.copy(user = "ana", password = "s3cret"), "login") }
        assertEquals("CONNECT a.example:443 HTTP/1.1\r\nHost: a.example:443\r\nProxy-Authorization: Basic YW5hOnMzY3JldA==", theirs.input.readHead())
        theirs.output.writeHead("HTTP/1.1 200 OK\r\n\r\nfirst")
        done.await()
        assertEquals("first", ours.input.readByteArray(5).decodeToString())
    }

    @Test fun anHttpProxyWithoutALoginGetsNone() = runTest {
        val done = async { ours.httpConnect("2001:db8::1", 443, proxy, "login") }
        assertEquals("CONNECT [2001:db8::1]:443 HTTP/1.1\r\nHost: [2001:db8::1]:443", theirs.input.readHead())
        theirs.output.writeHead("HTTP/1.1 200 OK\r\n\r\n")
        done.await()
    }

    @Test fun a407IsALoginFailureAndAnyOtherStatusARefusal() = runTest {
        theirs.output.writeHead("HTTP/1.1 407 No\r\n\r\nHTTP/1.1 503 No\r\n\r\nnonsense\r\n\r\n")
        theirs.output.flushAndClose()
        assertEquals("login", assertFailsWith<ProxyAuthException> { ours.httpConnect("a.example", 443, proxy, "login") }.message)
        repeat(3) { assertFalse(assertFailsWith<IOException> { ours.httpConnect("a.example", 443, proxy, "login") } is ProxyAuthException) }
    }

    @Test fun aNameThatWouldChangeTheRequestIsNotSent() = runTest {
        for (host in listOf("", "a b", "a\r\nX: y", "a\n", "a\u007f", "é.example")) assertFailsWith<IOException> { ours.httpConnect(host, 443, proxy, "login") }
        ours.output.flushAndClose()
        assertEquals(null, theirs.input.readHead())
    }

    @Test fun aSocksProxyGetsTheNameUnresolved() = runTest {
        val done = socks("a.example")
        assertContentEquals(bytes(5, 1, 0), theirs.input.readByteArray(3))
        answer(5, 0)
        assertContentEquals(bytes(5, 1, 0, 3, 9) + "a.example".encodeToByteArray() + bytes(1, 187), theirs.input.readByteArray(16))
        answer(5, 0, 0, 1, 0, 0, 0, 0, 0, 0, 42)
        assertTrue(done.await().isSuccess)
        assertContentEquals(bytes(42), ours.input.readByteArray(1))
    }

    @Test fun aSocksProxyGetsALiteralAsItsBytes() = runTest {
        val v4 = socks("192.0.2.7")
        theirs.input.readByteArray(3)
        answer(5, 0)
        assertContentEquals(bytes(5, 1, 0, 1, 192, 0, 2, 7, 1, 187), theirs.input.readByteArray(10))
        answer(5, 0, 0, 3, 2, 'h'.code, 'i'.code, 0, 0)
        assertTrue(v4.await().isSuccess)
        val v6 = socks("[2001:db8::1]")
        theirs.input.readByteArray(3)
        answer(5, 0)
        assertContentEquals(bytes(5, 1, 0, 4, 0x20, 1, 0xd, 0xb8) + ByteArray(11) + bytes(1, 1, 187), theirs.input.readByteArray(22))
        answer(5, 0, 0, 4, *IntArray(18))
        assertTrue(v6.await().isSuccess)
    }

    @Test fun aSocksProxyGetsTheLoginOnlyWhenItAsks() = runTest {
        val done = socks("a.example", "ana", "s3cret")
        assertContentEquals(bytes(5, 2, 0, 2), theirs.input.readByteArray(4))
        answer(5, 2)
        assertContentEquals(bytes(1, 3) + "ana".encodeToByteArray() + bytes(6) + "s3cret".encodeToByteArray(), theirs.input.readByteArray(12))
        answer(1, 1)
        assertEquals("login", assertFailsWith<ProxyAuthException> { done.await().getOrThrow() }.message)
    }

    @Test fun aSocksProxyThatTakesNoOfferedMethodIsALoginFailure() = runTest {
        val refused = socks("a.example")
        answer(5, 0xff)
        assertFailsWith<ProxyAuthException> { refused.await().getOrThrow() }
        val asksForALoginThereIsNot = socks("a.example")
        answer(5, 2)
        assertFailsWith<ProxyAuthException> { asksForALoginThereIsNot.await().getOrThrow() }
    }

    @Test fun aSocksRefusalOrAnotherProtocolFails() = runTest {
        for (reply in listOf(bytes(5, 0, 5, 5, 0, 1), bytes(4, 0), bytes(5, 0, 5, 0, 0, 9))) {
            val (a, b) = pipe()
            b.output.writeFully(reply)
            b.output.flush()
            assertFalse(assertFailsWith<IOException> { a.socks5Connect("a.example", 443, "", "", "login") } is ProxyAuthException)
        }
    }

    @Test fun aSocksProxyThatHangsUpFails() = runTest {
        theirs.output.writeFully(bytes(5))
        theirs.output.flushAndClose()
        assertFails { ours.socks5Connect("a.example", 443, "", "", "login") }
    }

    @Test fun aFieldSocksCannotHoldIsRefused() = runTest {
        for ((user, password) in listOf("u".repeat(256) to "p", "u" to "", "u" to "p".repeat(256))) {
            val (a, b) = pipe()
            b.output.writeFully(bytes(5, 2, 1, 0))
            b.output.flush()
            assertFailsWith<IOException> { a.socks5Connect("a.example", 443, user, password, "login") }
        }
        val (a, b) = pipe()
        b.output.writeFully(bytes(5, 0))
        b.output.flush()
        assertFailsWith<IOException> { a.socks5Connect("n".repeat(256), 443, "", "", "login") }
    }
}
