package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okio.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LoopbackRedirectTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private fun open(): LoopbackRedirect = SocketLoopbackRedirects(threads.dispatcher).open(port = 0)

    private suspend fun get(port: Int, path: String): Pair<Int, String> = withContext(threads.dispatcher) {
        val c = URI("http://127.0.0.1:$port$path").toURL().openConnection() as HttpURLConnection
        try {
            c.responseCode to (if (c.responseCode < 400) c.inputStream else c.errorStream).bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    @Test fun aQueryRedirectIsReturned() = runBlocking {
        val server = open()
        val bindings = (server as SocketLoopbackRedirect).boundAddresses
        assertTrue(InetAddress.getByName("127.0.0.1") in bindings)
        assertTrue(bindings.all { it == InetAddress.getByName("127.0.0.1") || it == InetAddress.getByName("::1") })
        val url = async { server.await() }
        val (code, body) = get(server.port, "/callback?code=c&state=s")
        assertEquals(200, code)
        assertTrue(body.contains("close this tab"))
        assertEquals("http://localhost:${server.port}/callback?code=c&state=s", url.await())
        assertTrue(server.isClosed)
    }

    @Test fun aFragmentRedirectGoesThroughThePage() = runBlocking {
        val server = open()
        val url = async { server.await() }
        val (code, page) = get(server.port, "/callback")
        assertEquals(200, code)
        assertTrue(page.contains("location.hash"))
        get(server.port, "/token?access_token=t&expires_in=5")
        assertEquals("http://localhost:${server.port}/callback#access_token=t&expires_in=5", url.await())
    }

    @Test fun aPortAnotherProgramHoldsOnIpv6IsRefused() {
        // why: a machine with no IPv6 has nobody to hold it
        val other = runCatching { ServerSocket(0, 1, InetAddress.getByName("::1")) }.getOrNull() ?: return
        other.use { assertFailsWith<IOException> { SocketLoopbackRedirects(threads.dispatcher).open(it.localPort) } }
    }

    @Test fun aTimeoutReturnsNullAndFreesThePort() = runBlocking {
        val server = open()
        assertNull(server.await(timeoutMillis = 200))
        // why: the server's own sockets, not the OS port: another server in the test JVM can bind the freed ephemeral port before any check through it (#315)
        assertTrue(server.isClosed)
    }
}
