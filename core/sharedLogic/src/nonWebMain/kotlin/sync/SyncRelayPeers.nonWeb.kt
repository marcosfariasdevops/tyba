package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import kotlinx.coroutines.flow.first

/** [RelayPeers] backed by device sync. */
public class SyncRelayPeers(private val sync: () -> SyncService) : RelayPeers {
    private val fetchers = concurrentMap<String, HttpFetcher>()

    override fun relaying(source: String): List<String> = sync().offers.value.filter { (_, o) -> o.relay && source in o.extensions }.keys.sorted()
    override fun relays(deviceId: String): Boolean = sync().offers.value[deviceId]?.relay == true
    override suspend fun name(deviceId: String): String = sync().devices().first().firstOrNull { it.id == deviceId }?.name ?: deviceId
    override suspend fun proxy(deviceId: String): RelayProxy = sync().relayProxy(deviceId)
    override suspend fun fetcher(deviceId: String): HttpFetcher {
        fetchers[deviceId]?.let { return it }
        val p = proxy(deviceId)
        return fetchers.getOrCreate(deviceId) {
            KtorFetcher(
                p.httpClient {
                    followRedirects = false
                    expectSuccess = false
                },
            )
        }
    }
}
