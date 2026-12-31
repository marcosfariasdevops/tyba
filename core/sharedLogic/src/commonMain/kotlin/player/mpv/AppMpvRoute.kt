package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout

private const val MAX_PLAYLIST_BYTES = 1_000_000L
private const val PLAYLIST_TIMEOUT_MILLIS = 10_000L

/** How long a server may send nothing in the middle of an answer. */
private const val STALL_MILLIS = 30_000L

/** One way out for mpv: a loopback proxy whose requests a client of [clients] makes, and another of its clients for playlists. */
private class WayOut(proxies: LoopbackProxies, private val clients: (HttpClientConfig<*>.() -> Unit) -> HttpClient) {
    private val bridge by lazy {
        TlsBridge(
            clients {
                followRedirects = false
                install(HttpTimeout) { socketTimeoutMillis = STALL_MILLIS }
            },
        )
    }
    val proxy = proxies.open(dial = { host, port -> bridge.dial(host, port) })
    val http by lazy {
        clients {
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = PLAYLIST_TIMEOUT_MILLIS }
        }
    }
}

/**
 * mpv on the app's route: a loopback proxy whose requests the app's own client makes (through its proxy, its tunnel or its resolver, and not
 * before the stored settings apply). A source that goes through a paired device has a proxy of its own, whose requests that device carries
 * and which has no other way out. [obstacle] names what keeps the player from working at all, or is null.
 */
public class AppMpvRoute(network: AppNetwork, private val proxies: LoopbackProxies, private val obstacle: () -> String? = { null }) : MpvRoute {
    private val app = WayOut(proxies) { network.httpClient(block = it) }

    // why: device sync makes one RelayProxy per device and run, so this stays as small as the group
    private val relayed = concurrentMap<RelayProxy, WayOut>()

    private fun wayOf(source: MediaSource): WayOut = source.relay?.let { relay -> relayed.getOrCreate(relay) { WayOut(proxies, relay::httpClient) } } ?: app

    override fun refusal(source: MediaSource): String? = routedRefusal(source) ?: obstacle()

    override fun proxy(source: MediaSource): String = wayOf(source).proxy.address()

    override suspend fun playlist(url: String, source: MediaSource): String? = wayOf(source).http.getCapped(url, MAX_PLAYLIST_BYTES, source.headers)?.decodeToString()
}
