package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import okio.IOException

/** Peers that relay as told, and fetch with the answer given, a 500 for the urls in [failing], recording each request's url; their relay proxies come from [proxies]. */
public class FakePeers(
    public var relaying: List<String> = listOf("peer-1"),
    public var status: Int = 200,
    private val proxies: LoopbackProxies = FakeLoopbackProxies(),
    private val failing: Set<String> = emptySet(),
) : RelayPeers {
    public val fetched: MutableList<String> = copyOnWriteList()
    override fun relaying(source: String): List<String> = relaying
    override fun relays(deviceId: String): Boolean = deviceId in relaying
    override suspend fun name(deviceId: String): String = "Desktop"
    override suspend fun proxy(deviceId: String): RelayProxy = RelayProxy(deviceId, "Desktop", proxies) { _, _ -> throw IOException("unused") }
    override suspend fun fetcher(deviceId: String): HttpFetcher = HttpFetcher {
        fetched += it.url
        HttpResponse(it.url, if (it.url in failing) 500 else status, emptyMap(), "")
    }
}
