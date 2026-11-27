package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.util.concurrent.CopyOnWriteArrayList

/** A [Tunnel] that starts no process: it records the servers it was asked to start and answers with [port]. */
public class FakeTunnel(override val available: Boolean = true, private val port: Int = 1080) : Tunnel {
    /** The names of the servers started, in order. */
    public val started: MutableList<String> = CopyOnWriteArrayList()

    /** The configs started, in order. */
    public val configs: MutableList<WireGuardConfig> = CopyOnWriteArrayList()

    /** When true the next [start] throws [TunnelDownException] and clears this. */
    @Volatile public var failNext: Boolean = false

    @Volatile private var running = false

    override val localPort: Int? get() = port.takeIf { running }

    override suspend fun start(server: WireGuardConfig): TunnelRoute {
        started += server.name
        configs += server
        if (failNext) {
            failNext = false
            running = false
            throw TunnelDownException("No answer from ${server.name}")
        }
        running = true
        return TunnelRoute(port, "tyba", "pw")
    }

    override suspend fun stop() {
        running = false
    }
}
