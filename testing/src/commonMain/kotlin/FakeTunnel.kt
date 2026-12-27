package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import kotlinx.coroutines.awaitCancellation
import kotlin.concurrent.Volatile

/** A [Tunnel] that starts no process: it records the servers it was asked to start and answers with [port]. */
public class FakeTunnel(override val available: Boolean = true, private val port: Int = 1080) : Tunnel {
    /** The names of the servers started, in order. */
    public val started: MutableList<String> = copyOnWriteList()

    /** The configs started, in order. */
    public val configs: MutableList<WireGuardConfig> = copyOnWriteList()

    /** When true the next [start] throws [TunnelDownException] and clears this. */
    @Volatile public var failNext: Boolean = false

    /** When true the next [start] clears this and waits until it is cancelled, as one that the system suspended. */
    @Volatile public var hangNext: Boolean = false

    /** Endpoint ports that never answer: a [start] on one throws [TunnelNoAnswerException], as a server whose handshake never completes. */
    @Volatile public var noAnswerPorts: Set<Int> = emptySet()

    @Volatile private var running = false

    override val localPort: Int? get() = port.takeIf { running }

    override suspend fun start(server: WireGuardConfig): TunnelRoute {
        started += server.name
        configs += server
        if (hangNext) {
            hangNext = false
            awaitCancellation()
        }
        if (failNext) {
            failNext = false
            running = false
            throw TunnelDownException("No answer from ${server.name}")
        }
        if (server.peer.endpointPort in noAnswerPorts) {
            running = false
            throw TunnelNoAnswerException("No answer from ${server.name}")
        }
        running = true
        return TunnelRoute(port, "tyba", "pw")
    }

    override suspend fun stop() {
        running = false
    }
}
