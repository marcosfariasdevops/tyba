package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okio.IOException
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a client of the loopback proxy does wrong ends its own connection: an error nobody catches would end the app on Android. */
class SocketLoopbackProxyTest {
    private val before = Thread.getDefaultUncaughtExceptionHandler()
    private val uncaught = LinkedBlockingQueue<Throwable>()
    private val origin = ServerSocket(0)
    private val network = AppNetwork(OkHttpNetworkEngine)
    private val asked = CountDownLatch(1)
    private val gone = CountDownLatch(1)

    init {
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught += e }
    }

    @AfterTest fun end() {
        Thread.setDefaultUncaughtExceptionHandler(before)
        origin.close()
    }

    private fun assertNothingUncaught() = assertNull(uncaught.poll(300, TimeUnit.MILLISECONDS))

    private fun client(proxy: LoopbackProxy) = Socket("127.0.0.1", proxy.port).apply { soTimeout = 10_000 }

    private fun Socket.connect(proxy: LoopbackProxy) = getOutputStream().write("CONNECT a.example:443 HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\n".toByteArray())

    private fun dialed() = Socket("127.0.0.1", origin.localPort).let { Upstream(it, it.getInputStream()) }

    /** Asks [proxy] for a connection and resets its own while the dial goes on. */
    private fun leaveDuringTheDial(proxy: LoopbackProxy) {
        val socket = client(proxy)
        socket.connect(proxy)
        assertTrue(asked.await(10, TimeUnit.SECONDS))
        // why: closing with no linger resets the connection, so the proxy's reply fails instead of going into a buffer
        socket.setSoLinger(true, 0)
        socket.close()
        gone.countDown()
    }

    @Test fun `a silent client is let go and the next one is served`() {
        SocketLoopbackProxies(network, headTimeoutMillis = 200).open({ _, _ -> dialed() }).use { proxy ->
            client(proxy).use { assertEquals(-1, it.getInputStream().read()) }
            assertNothingUncaught()
            client(proxy).use {
                it.connect(proxy)
                assertEquals("HTTP/1.1 200 Connection established", readHead(it.getInputStream()))
            }
        }
    }

    @Test fun `a client that resets its connection before its request ends only that`() {
        SocketLoopbackProxies(network).open({ _, _ -> dialed() }).use { proxy ->
            client(proxy).apply {
                getOutputStream().write("CONNECT ".toByteArray())
                setSoLinger(true, 0)
                close()
            }
            assertNothingUncaught()
        }
    }

    @Test fun `a client that leaves during the dial ends the connection dialed for it`() {
        val proxy = SocketLoopbackProxies(network).open({ _, _ ->
            asked.countDown()
            gone.await()
            dialed()
        })
        proxy.use {
            leaveDuringTheDial(it)
            origin.soTimeout = 10_000
            origin.accept().use { far ->
                far.soTimeout = 10_000
                assertEquals(-1, far.getInputStream().read())
            }
            assertNothingUncaught()
        }
    }

    @Test fun `a client that leaves before a failed dial is answered ends only its connection`() {
        val proxy = SocketLoopbackProxies(network).open({ _, _ ->
            asked.countDown()
            gone.await()
            throw IOException("no route")
        })
        proxy.use {
            leaveDuringTheDial(it)
            assertNothingUncaught()
        }
    }
}
