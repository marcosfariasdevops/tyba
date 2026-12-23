package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.ktor.client.plugins.HttpTimeout

private const val MAX_PLAYLIST_BYTES = 1_000_000L
private const val PLAYLIST_TIMEOUT_MILLIS = 10_000L

/**
 * mpv on the app's route: a loopback proxy that dials as [network] does (through its proxy, its tunnel or its resolver, and not before the
 * stored settings apply), or the relay of the source. [obstacle] names what keeps the player from working at all, or is null.
 */
public class AppMpvRoute(private val network: AppNetwork, proxies: LoopbackProxies, private val obstacle: () -> String? = { null }) : MpvRoute {
    private val proxy = proxies.open(network::dialLikeApp)
    private val http by lazy {
        network.httpClient {
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = PLAYLIST_TIMEOUT_MILLIS }
        }
    }

    override fun refusal(source: MediaSource): String? = routedRefusal(source) ?: obstacle()

    override fun proxy(source: MediaSource): String = source.relay?.url ?: proxy.address()

    // why: the app has no client of its own through a relay here, and asking directly would show this device to the server; mpv reads the
    // playlist through the relay by itself, only without the sizes and the rewind
    override suspend fun playlist(url: String, source: MediaSource): String? = if (source.relay == null) http.getCapped(url, MAX_PLAYLIST_BYTES, source.headers)?.decodeToString() else null
}
