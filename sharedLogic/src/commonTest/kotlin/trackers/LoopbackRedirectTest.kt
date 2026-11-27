package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LoopbackRedirectTest {
    private suspend fun get(port: Int, path: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        try {
            c.responseCode to (if (c.responseCode < 400) c.inputStream else c.errorStream).bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    @Test fun aQueryRedirectIsReturned() = runBlocking {
        val server = LoopbackRedirect(port = 0)
        val url = async { server.await() }
        val (code, body) = get(server.port, "/callback?code=c&state=s")
        assertEquals(200, code)
        assertTrue(body.contains("close this tab"))
        assertEquals("http://localhost:${server.port}/callback?code=c&state=s", url.await())
    }

    @Test fun aFragmentRedirectGoesThroughThePage() = runBlocking {
        val server = LoopbackRedirect(port = 0)
        val url = async { server.await() }
        val (code, page) = get(server.port, "/callback")
        assertEquals(200, code)
        assertTrue(page.contains("location.hash"))
        get(server.port, "/token?access_token=t&expires_in=5")
        assertEquals("http://localhost:${server.port}/callback#access_token=t&expires_in=5", url.await())
    }

    @Test fun aTimeoutReturnsNullAndFreesThePort(): Unit = runBlocking {
        val server = LoopbackRedirect(port = 0)
        val port = server.port
        assertNull(server.await(timeoutMillis = 200))
        // why: a connection, not a rebind, proves nothing listens any more; rebinding the freed ephemeral port failed in CI
        // whenever another localhost connection on the shared machine took it as its local port (#315)
        assertFailsWith<ConnectException> {
            Socket().use { it.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 1_000) }
        }
    }
}
