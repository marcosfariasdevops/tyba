package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.dialLikeApp

/**
 * A loopback HTTP proxy for mpv and ffmpeg. They take only an HTTP proxy and ask the system resolver,
 * so they point here and every connection is dialed the way [AppNetwork] dials: through the SOCKS or HTTP proxy,
 * the WireGuard tunnel, or to addresses from the DNS-over-HTTPS resolver.
 */
internal class ProxyBridge(dial: (String, Int) -> Upstream = ::dialLikeApp) {
    private val proxy = LoopbackProxy(dial)

    /** The proxy URL for mpv and ffmpeg, or null while the app connects directly through the system resolver. */
    fun url(): String? {
        return if (!AppNetwork.settings.routed) null else address()
    }

    internal fun address() = proxy.address()

    companion object {
        val shared by lazy { ProxyBridge() }
    }
}
