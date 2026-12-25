package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.isRelayableHost
import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.coroutines.sync.Semaphore
import okio.IOException

// why: the dial given here may block its thread (NetworkEngine.dial), and the sockets it waits for need some of the dispatcher's 64
private const val MAX_BLOCKING_DIALS = 32

// why: Send runs for every request that leaves, a redirect or a retry included
private val FailAsIo = createClientPlugin("TybaRelay") { on(Send) { request -> asIoFailure { proceed(request) } } }

/** The proxy a request for [host] goes through to the peer. */
private fun ReopenedProxy.forRelay(host: String): ConnectionProxy {
    // why: NSURLSession connects to this device's own addresses by itself, past the proxy it was given, so the peer would never get to refuse them
    if (!isRelayableHost(host)) throw IOException("$host is not on the internet, so no other device relays it")
    return current()
}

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
            HttpClient(RoutedDarwinEngine.Factory({ host -> proxy.forRelay(host) }, onOpen = {}, onClose = {})) {
                block()
                install(FailAsIo)
            }
        }
    }
}
