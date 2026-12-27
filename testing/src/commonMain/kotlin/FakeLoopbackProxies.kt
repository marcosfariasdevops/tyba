package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.concurrent.Volatile

/**
 * [LoopbackProxies] that bind no socket: each proxy keeps the dial and the host rule it was given, and the clients through one answer
 * every request with [status]. Records the proxies opened.
 */
public class FakeLoopbackProxies(public var status: HttpStatusCode = HttpStatusCode.NotFound) : LoopbackProxies {
    /** The proxies opened, in order. */
    public val opened: MutableList<FakeLoopbackProxy> = copyOnWriteList()

    override fun open(dial: suspend (String, Int) -> Upstream, allowHost: (String) -> Boolean): LoopbackProxy = FakeLoopbackProxy(opened.size + 1, dial, allowHost).also { opened += it }

    override fun relayClients(proxy: LoopbackProxy): RelayClients = RelayClients { block -> HttpClient(MockEngine { respond("", status) }) { block() } }
}

/** A [LoopbackProxy] of [FakeLoopbackProxies]: nothing listens on [port]; [dial] and [allowHost] are what a real one would use. */
public class FakeLoopbackProxy(
    override val port: Int,
    public val dial: suspend (String, Int) -> Upstream,
    public val allowHost: (String) -> Boolean,
) : LoopbackProxy {
    override val user: String = "tyba"
    override val password: String = "fake"

    @Volatile public var isClosed: Boolean = false
        private set

    override fun authorization(): String = "Basic dHliYTpmYWtl"

    override fun close() {
        isClosed = true
    }
}
