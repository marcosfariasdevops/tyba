package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.ktor.client.plugins.HttpTimeout

private const val MAX_PLAYLIST_BYTES = 1_000_000L
private const val PLAYLIST_TIMEOUT_MILLIS = 10_000L

/** How long a server may send nothing in the middle of an answer. */
private const val STALL_MILLIS = 30_000L

/**
 * mpv on the app's route: a loopback proxy whose requests the app's own client makes (through its proxy, its tunnel or its resolver, and not
 * before the stored settings apply). [obstacle] names what keeps the player from working at all, or is null.
 */
public class AppMpvRoute(private val network: AppNetwork, proxies: LoopbackProxies, private val obstacle: () -> String? = { null }) : MpvRoute {
    private val bridge by lazy {
        TlsBridge(
            network.httpClient {
                followRedirects = false
                install(HttpTimeout) { socketTimeoutMillis = STALL_MILLIS }
            },
        )
    }
    private val proxy = proxies.open(dial = { host, port -> bridge.dial(host, port) })
    private val http by lazy {
        network.httpClient {
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = PLAYLIST_TIMEOUT_MILLIS }
        }
    }

    override fun refusal(source: MediaSource): String? = routedRefusal(source) ?: obstacle()

    override fun proxy(source: MediaSource): String = proxy.address()

    override suspend fun playlist(url: String, source: MediaSource): String? = http.getCapped(url, MAX_PLAYLIST_BYTES, source.headers)?.decodeToString()
}
