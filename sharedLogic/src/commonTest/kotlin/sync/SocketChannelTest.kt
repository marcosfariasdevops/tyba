package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SocketChannelTest {
    /** A socket that gives back what was written to it. */
    private class Echo : TlsSocket {
        private val wire = Buffer()
        override val input: BufferedSource = wire
        override val output: BufferedSink = wire
        override val remoteHost: String? = null
        override var isClosed: Boolean = false
        override var soTimeout: Int = 0
        override fun connect(target: PeerAddress, timeoutMillis: Int) = Unit
        override fun startHandshake() = Unit
        override fun peerCertificate(): DeviceCertificate = error("no certificate")
        override fun asUpstream(): Upstream = error("no stream")
        override fun close() {
            isClosed = true
        }
    }

    // why: the session's own senders still run while a stop says goodbye, and the peer must hear nothing after it
    @Test fun theGoodbyeIsTheLastMessage() = runTest {
        val channel = SocketChannel(Echo())
        channel.send(Message.Ping)
        channel.send(Message.Bye(BYE_RESTART))
        assertFailsWith<IOException> { channel.send(Message.Ping) }
        assertEquals(Message.Ping, channel.receive())
        assertEquals(Message.Bye(BYE_RESTART), channel.receive())
        assertNull(channel.receive())
    }
}
