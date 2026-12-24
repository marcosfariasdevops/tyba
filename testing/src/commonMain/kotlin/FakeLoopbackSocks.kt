package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import kotlin.concurrent.Volatile

/** [LoopbackSocks] that bind no socket: each [open] answers with a port of its own. */
public class FakeLoopbackSocks : LoopbackSocks {
    /** The addresses given, in order. */
    public val opened: MutableList<SocksAddress> = copyOnWriteList()

    @Volatile public var isOpen: Boolean = false
        private set

    override suspend fun open(): SocksAddress {
        isOpen = true
        return SocksAddress("127.0.0.1", FIRST_PORT + opened.size, "tyba", "fake").also { opened += it }
    }

    override suspend fun close() {
        isOpen = false
    }

    private companion object {
        const val FIRST_PORT = 40_000
    }
}
