package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.notOnIos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients
import kotlinx.coroutines.sync.Semaphore

// why: the dial given here may block its thread (NetworkEngine.dial), and the sockets it waits for need some of the dispatcher's 64
private const val MAX_BLOCKING_DIALS = 32

/** The loopback proxies of iOS, over POSIX sockets. A client through one is not written yet and fails. */
public class IosLoopbackProxies : LoopbackProxies {
    override fun open(dial: suspend (String, Int) -> Upstream, allowHost: (String) -> Boolean): LoopbackProxy = ReopenedProxy {
        ConnectionProxy(KtorSockets, KtorSockets.scope, Semaphore(MAX_BLOCKING_DIALS), allowHost) { host, port ->
            val upstream = dial(host, port)
            require(upstream is ConnectionUpstream)
            upstream.connection
        }
    }

    override fun relayClients(proxy: LoopbackProxy): RelayClients = notOnIos("clients through the loopback proxy")
}
