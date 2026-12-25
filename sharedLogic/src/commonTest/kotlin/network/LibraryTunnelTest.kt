package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryTunnelTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private val key = "A".repeat(43) + "="
    private val server = WireGuardConfig("Home", key, listOf("10.2.0.2/32"), emptyList(), null, WireGuardPeer(key, null, "vpn.example.com", 51820, listOf("0.0.0.0/0"), null))
    private val v4 = IpAddress(byteArrayOf(203.toByte(), 0, 113, 5))
    private val v6 = IpAddress(ByteArray(16) { if (it == 0) 0x20 else it.toByte() })

    /** Answers a start with what [answer] says and records each call. */
    private class Library(private val answer: (failed: (String) -> Unit) -> Int = { 1080 }) : TunnelLibrary {
        val calls = copyOnWriteList<String>()
        val configs = copyOnWriteList<String>()
        var opens = true

        override fun start(config: String, timeoutMillis: Int, failed: (String) -> Unit): Int {
            calls += "start"
            configs += config
            return answer(failed)
        }

        override fun resume(): Boolean = opens.also { calls += "resume" }

        override fun stop() {
            calls += "stop"
        }
    }

    private fun TestScope.tunnel(library: TunnelLibrary, resolve: (String) -> List<IpAddress> = { listOf(v4) }) = tunnel(library, StandardTestDispatcher(testScheduler), resolve)

    private fun tunnel(library: TunnelLibrary, dispatcher: CoroutineDispatcher, resolve: (String) -> List<IpAddress> = { listOf(v4) }) = LibraryTunnel(library, resolve, dispatcher)

    @Test fun `a start gives the port and a new login each time`() = runTest {
        val library = Library()
        val tunnel = tunnel(library)

        val first = tunnel.start(server)
        val second = tunnel.start(server)

        assertEquals(1080, first.port)
        assertEquals(1080, tunnel.localPort)
        assertNotEquals(first.password, second.password)
        assertContains(library.configs.first(), "Username = ${first.user}\nPassword = ${first.password}\n")
        // why: port 0 lets the system pick one nobody else holds
        assertContains(library.configs.first(), "BindAddress = 127.0.0.1:0\n")
    }

    @Test fun `the app looks the server up and prefers IPv4`() = runTest {
        val library = Library()
        var asked = ""

        tunnel(library) { host -> listOf(v6, v4).also { asked = host } }.start(server)

        assertEquals("vpn.example.com", asked)
        assertContains(library.configs.single(), "Endpoint = 203.0.113.5:51820\n")
    }

    @Test fun `a server with IPv6 alone is reached at that address`() = runTest {
        val library = Library()

        tunnel(library) { listOf(v6) }.start(server)

        assertContains(library.configs.single(), "Endpoint = [${v6.hostAddress}]:51820\n")
    }

    @Test fun `a server that is not found starts nothing and stops the one before`() = runTest {
        for (resolve in listOf<(String) -> List<IpAddress>>({ emptyList() }, { throw IOException("no resolver") })) {
            val library = Library()

            val e = assertFailsWith<TunnelDownException> { tunnel(library, resolve).start(server) }

            assertEquals("Cannot find vpn.example.com", e.message)
            assertEquals(listOf("stop"), library.calls)
        }
    }

    @Test fun `a refused config says why`() = runTest {
        val tunnel = tunnel(
            Library { failed ->
                failed("bad key")
                -1
            },
        )

        val e = assertFailsWith<TunnelDownException> { tunnel.start(server) }

        assertEquals("bad key", e.message)
        assertFalse(e is TunnelNoAnswerException)
        assertNull(tunnel.localPort)
    }

    @Test fun `a silent server is no answer, so another port may be tried`() = runTest {
        val tunnel = tunnel(Library { -1 })

        val e = assertIs<TunnelNoAnswerException>(assertFailsWith<TunnelDownException> { tunnel.start(server) })

        assertEquals("No answer from Home on port 51820", e.message)
        assertNull(tunnel.localPort)
    }

    @Test fun `a stop frees the port`() = runTest {
        val library = Library()
        val tunnel = tunnel(library)
        tunnel.start(server)

        tunnel.stop()

        assertNull(tunnel.localPort)
        assertEquals("stop", library.calls.last())
    }

    @Test fun `a cancelled start stops the library that waits`() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val library = object : TunnelLibrary {
            override fun start(config: String, timeoutMillis: Int, failed: (String) -> Unit): Int = runBlocking {
                entered.complete(Unit)
                stopped.await()
                -1
            }

            override fun resume(): Boolean = true

            override fun stop() {
                if (entered.isCompleted) stopped.complete(Unit)
            }
        }
        val tunnel = tunnel(library, threads.dispatcher)
        val start = launch { tunnel.start(server) }
        entered.await()

        start.cancelAndJoin()

        assertTrue(stopped.isCompleted)
        assertNull(tunnel.localPort)
    }

    @Test fun `resume opens the sockets of a tunnel and says when it could not`() = runTest {
        val library = Library()
        val tunnel = tunnel(library)

        assertTrue(tunnel.resume())
        library.opens = false
        assertFalse(tunnel.resume())
    }
}
