package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.PipeEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.PipeSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.writeHead
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.readString
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConnectionRedirectTest {
    private val sockets = PipeSockets()
    private val shown = mutableListOf<String>()
    private var windowClosed = 0
    private var onClosed: () -> Unit = {}

    private fun TestScope.open() = ConnectionRedirect(sockets, 47615, backgroundScope) { page, closed ->
        shown += page
        onClosed = closed
        { windowClosed++ }
    }

    private suspend fun ask(path: String): String {
        val browser: PipeEnd = sockets.client()
        browser.output.writeHead("GET $path HTTP/1.1\r\nHost: localhost:47615\r\n\r\n")
        return browser.input.readBuffer().readString()
    }

    @Test fun theFragmentComesBackThroughThePage() = runTest {
        val redirect = open()
        val url = async { redirect.await() }
        assertTrue("location.hash" in ask("/callback"))
        assertTrue(ask("/favicon.ico").startsWith("HTTP/1.1 404 "))
        assertFalse(redirect.isClosed)
        assertTrue("close this tab" in ask("/token?access_token=t&expires_in=5"))
        assertEquals("http://localhost:47615/callback#access_token=t&expires_in=5", url.await())
        assertTrue(redirect.isClosed && sockets.listenerClosed)
    }

    @Test fun bothLoopbackAddressesAreHeld() = runTest {
        open().close()
        assertEquals(listOf("127.0.0.1:47615", "::1:47615"), sockets.listenedOn)
        assertEquals(0, sockets.open)
    }

    @Test fun theWindowClosesOnceTheSignInIsBack() = runTest {
        val redirect = open()
        assertTrue(redirect.show("https://example.com/"))
        val url = async { redirect.await() }
        ask("/callback?code=c&state=s")
        assertEquals("http://localhost:47615/callback?code=c&state=s", url.await())
        assertEquals(listOf("https://example.com/"), shown)
        assertEquals(1, windowClosed)
    }

    @Test fun aWindowTheUserClosedEndsTheWait() = runTest {
        val redirect = open()
        redirect.show("https://example.com/")
        val url = async { redirect.await() }
        runCurrent()
        assertFalse(url.isCompleted)
        onClosed()
        assertNull(url.await())
    }

    @Test fun aLostSocketEndsTheWait() = runTest {
        val redirect = open()
        sockets.clients.close()
        assertNull(redirect.await())
        assertTrue(redirect.isClosed)
    }

    // why: a browser tries both addresses for localhost, so whoever answers on the other one would receive the sign-in
    @Test fun aPortAnotherProgramHoldsOnIpv6IsRefused() = runTest {
        sockets.taken += "::1:47615"
        assertFailsWith<IOException> { open() }
        assertEquals(0, sockets.open)
    }

    @Test fun aDeviceWithoutIpv6ListensOnIpv4() = runTest {
        sockets.taken += listOf("::1:47615", "::1:0")
        open().close()
        assertEquals(listOf("127.0.0.1:47615"), sockets.listenedOn)
        assertEquals(0, sockets.open)
    }

    @Test fun nobodyComingBackEndsTheWaitInTime() = runTest {
        assertNull(open().await(timeoutMillis = 200))
        assertTrue(sockets.listenerClosed)
    }
}
