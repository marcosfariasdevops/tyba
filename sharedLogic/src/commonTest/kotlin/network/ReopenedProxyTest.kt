package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class ReopenedProxyTest {
    private val sockets = PipeSockets()

    private fun TestScope.proxy() = ReopenedProxy { ConnectionProxy(sockets, backgroundScope) { _, _ -> error("no dial") } }

    @Test fun oneProxyServesWhileItsSocketLives() = runTest {
        val proxy = proxy()
        assertEquals(proxy.address(), proxy.address())
        assertEquals("http://${proxy.user}:${proxy.password}@127.0.0.1:${proxy.port}", proxy.address())
        assertEquals(proxy.current().authorization(), proxy.authorization())
        assertEquals(1, sockets.listening)
    }

    @Test fun aLostSocketGivesAnotherProxyWithItsOwnPassword() = runTest {
        val proxy = proxy()
        val before = proxy.address()
        proxy.current().close()
        assertNotEquals(before, proxy.address())
        assertEquals(2, sockets.listening)
    }

    @Test fun aClosedProxyStaysClosed() = runTest {
        val proxy = proxy()
        proxy.port
        val last = proxy.current()
        proxy.close()
        assertFalse(last.open)
        assertFailsWith<IOException> { proxy.address() }
        assertEquals(1, sockets.listening)
    }
}
