package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients
import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.coroutines.sync.Semaphore

// why: the dial given here may block its thread (NetworkEngine.dial), and the sockets it waits for need some of the dispatcher's 64
private const val MAX_BLOCKING_DIALS = 32

// why: Send runs for every request that leaves, a redirect or a retry included
private val FailAsIo = createClientPlugin("TybaRelay") { on(Send) { request -> asIoFailure { proceed(request) } } }

/** The loopback proxies of iOS, over POSIX sockets, and the NSURLSession clients that go only through one. */
public class IosLoopbackProxies : LoopbackProxies {
    override fun open(dial: suspend (String, Int) -> Upstream, allowHost: (String) -> Boolean): LoopbackProxy = ReopenedProxy {
        ConnectionProxy(KtorSockets, KtorSockets.scope, Semaphore(MAX_BLOCKING_DIALS), allowHost) { host, port ->
            val upstream = dial(host, port)
            require(upstream is ConnectionUpstream)
            upstream.connection
        }
    }

    override fun relayClients(proxy: LoopbackProxy): RelayClients {
        require(proxy is ReopenedProxy)
        return RelayClients { block ->
            HttpClient(RoutedDarwinEngine.Factory({ proxy.current() }, onOpen = {}, onClose = {})) {
                block()
                install(FailAsIo)
            }
        }
    }
}
