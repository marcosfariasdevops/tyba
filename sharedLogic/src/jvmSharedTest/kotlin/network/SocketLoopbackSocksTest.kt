package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.runBlocking
import okio.IOException
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class SocketLoopbackSocksTest {
    private val echo = ServerSocket(0, 5, InetAddress.getLoopbackAddress()).also { server ->
        thread(isDaemon = true) { while (!server.isClosed) runCatching { server.accept() }.onSuccess { s -> thread(isDaemon = true) { val _ = runCatching { s.use { it.getInputStream().copyTo(it.getOutputStream()) } } } } }
    }
    private val dialed = ConcurrentLinkedQueue<Pair<String, Int>>()
    private var failure: IOException? = null
    private val socks = SocketLoopbackSocks { host, port ->
        dialed += host to port
        failure?.let { throw it }
        Socket(echo.inetAddress, echo.localPort).let { Upstream(it, it.getInputStream()) }
    }

    @AfterTest fun close(): Unit = runBlocking {
        socks.close()
        echo.close()
    }

    private class Client(val route: SocksAddress) : AutoCloseable {
        val socket = Socket(route.host, route.port).apply { soTimeout = 10_000 }
        val input = DataInputStream(socket.getInputStream())

        fun send(vararg bytes: Int) = socket.getOutputStream().write(ByteArray(bytes.size) { bytes[it].toByte() })

        fun read(count: Int) = ByteArray(count).also(input::readFully).map { it.toInt() and 0xff }

        fun login(password: String = route.password): Int {
            send(5, 1, 2)
            assertEquals(listOf(5, 2), read(2))
            val login = byteArrayOf(1, route.user.length.toByte()) + route.user.encodeToByteArray() + password.length.toByte() + password.encodeToByteArray()
            socket.getOutputStream().write(login)
            return read(2)[1]
        }

        override fun close() = socket.close()
    }

    private fun client(block: (Client) -> Unit) = Client(runBlocking { socks.open() }).use(block)

    @Test fun aNameIsDialedAsItIsAndBytesGoBothWays() = client { c ->
        assertEquals(0, c.login())
        c.send(5, 1, 0, 3, 4, 'h'.code, '.'.code, 'i'.code, 'o'.code, 0x1f, 0x90)
        assertEquals(0, c.read(10)[1])
        assertEquals(listOf("h.io" to 8080), dialed.toList())
        c.send(1, 2, 3)
        assertEquals(listOf(1, 2, 3), c.read(3))
    }

    @Test fun addressesAreDialedToo() {
        client { c ->
            c.login()
            c.send(5, 1, 0, 1, 192, 0, 2, 1, 0, 80)
            assertEquals(0, c.read(10)[1])
        }
        client { c ->
            c.login()
            c.send(5, 1, 0, 4, *IntArray(15), 1, 0, 80)
            assertEquals(0, c.read(10)[1])
        }
        assertEquals(listOf("192.0.2.1" to 80, "0:0:0:0:0:0:0:1" to 80), dialed.toList())
    }

    @Test fun aWrongPasswordOrNoLoginGetsNowhere() {
        client { c ->
            assertNotEquals(0, c.login("wrong"))
            assertEquals(-1, c.input.read())
        }
        client { c ->
            c.send(5, 1, 0)
            assertEquals(listOf(5, 0xff), c.read(2))
        }
        assertEquals(emptyList(), dialed.toList())
    }

    @Test fun udpAndListeningAreRefused() = client { c ->
        c.login()
        c.send(5, 3, 0, 1, 0, 0, 0, 0, 0, 0)
        assertEquals(7, c.read(10)[1])
        assertEquals(emptyList(), dialed.toList())
    }

    @Test fun aDialThatFailsIsSaid() = client { c ->
        failure = IOException("The tunnel is down")
        c.login()
        c.send(5, 1, 0, 1, 192, 0, 2, 1, 0, 80)
        assertEquals(1, c.read(10)[1])
    }

    @Test fun aNameWithALineBreakIsNotDialed() = client { c ->
        c.login()
        c.send(5, 1, 0, 3, 3, 'h'.code, 13, 10, 0, 80)
        assertEquals(1, c.read(10)[1])
        assertEquals(emptyList(), dialed.toList())
    }

    @Test fun closingEndsWhatItCarriesAndTheNextRunHasAnotherLogin() = client { c ->
        c.login()
        c.send(5, 1, 0, 1, 192, 0, 2, 1, 0, 80)
        c.read(10)
        runBlocking { socks.close() }
        assertCut { c.input.read() }
        // why: the system may still complete a connection for a moment after the close, but nothing answers it
        assertCut {
            Client(c.route).use {
                it.send(5, 1, 2)
                it.input.read()
            }
        }
        assertNotEquals(c.route.password, runBlocking { socks.open() }.password)
    }

    /** An end or a reset; a timeout, which is an IOException too, means the connection is still open. */
    private fun assertCut(read: () -> Int) {
        val end = runCatching(read)
        assertFalse(end.exceptionOrNull() is SocketTimeoutException, "still open")
        assertEquals(-1, end.getOrDefault(-1))
    }
}
