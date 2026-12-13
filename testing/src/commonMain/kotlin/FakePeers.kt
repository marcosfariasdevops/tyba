package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.openLoopbackProxy
import okio.IOException

/** Peers that relay as told, and fetch with the answer given, recording each request's url. */
public class FakePeers(public var relaying: List<String> = listOf("peer-1"), public var status: Int = 200) : RelayPeers {
    public val fetched: MutableList<String> = copyOnWriteList()
    override fun relaying(source: String): List<String> = relaying
    override fun relays(deviceId: String): Boolean = deviceId in relaying
    override suspend fun name(deviceId: String): String = "Desktop"
    override suspend fun proxy(deviceId: String): RelayProxy = RelayProxy(deviceId, "Desktop", openLoopbackProxy({ _, _ -> throw IOException("unused") }))
    override suspend fun fetcher(deviceId: String): HttpFetcher = HttpFetcher {
        fetched += it.url
        HttpResponse(it.url, status, emptyMap(), "")
    }
}
