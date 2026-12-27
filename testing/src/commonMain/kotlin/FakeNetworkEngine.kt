package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import okio.IOException
import kotlin.concurrent.Volatile

/**
 * A [NetworkEngine] that opens no socket: it records what its [AppNetwork] asks of it, looks names up in [addresses], refuses every dial
 * and answers every request of its clients with [answer], which is an empty body with [status] unless a test sets it. `AppNetwork { engine }` builds a network over it.
 */
public class FakeNetworkEngine(public var status: HttpStatusCode = HttpStatusCode.NotFound) : NetworkEngine {
    /** What the clients' requests get. */
    public var answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { respond("", status) }

    /** One connection the network asked for. */
    public data class Dial(val host: String, val port: Int, val publicOnly: Boolean)

    /** One client the network asked for. */
    public data class Client(val route: Route, val publicOnlyDns: Boolean)

    /** The settings passed to [reconfigure], in order. */
    public val reconfigured: MutableList<NetworkSettings> = copyOnWriteList()

    /** How many times the idle connections were dropped. */
    @Volatile public var evictions: Int = 0
        private set

    /** The addresses each name resolves to; a name missing here fails its lookup. */
    public val addresses: MutableMap<String, List<IpAddress>> = mutableMapOf()
    public val dialed: MutableList<Dial> = copyOnWriteList()
    public val clients: MutableList<Client> = copyOnWriteList()

    override fun reconfigure(settings: NetworkSettings) {
        reconfigured += settings
    }

    override fun evictConnections() {
        evictions++
    }

    override fun lookup(host: String): List<IpAddress> = addresses[host] ?: throw IOException("no address for $host")

    override fun dial(host: String, port: Int, publicOnly: Boolean): Upstream {
        dialed += Dial(host, port, publicOnly)
        throw IOException("cannot reach $host")
    }

    override fun httpClient(route: Route, publicOnlyDns: Boolean, block: HttpClientConfig<*>.() -> Unit): HttpClient {
        clients += Client(route, publicOnlyDns)
        return HttpClient(MockEngine { answer(it) }) { block() }
    }
}
