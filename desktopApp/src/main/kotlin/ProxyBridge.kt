package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.core.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.core.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.core.network.LoopbackProxy
import io.gitlab.marcosfariasdev.tyba.core.network.Upstream
import io.gitlab.marcosfariasdev.tyba.core.network.dialLikeApp

/**
 * A loopback HTTP proxy for mpv and ffmpeg. They take only an HTTP proxy and ask the system resolver,
 * so they point here and every connection is dialed the way [AppNetwork] dials: through the SOCKS or HTTP proxy,
 * or to addresses from the DNS-over-HTTPS resolver.
 */
internal class ProxyBridge(dial: (String, Int) -> Upstream = ::dialLikeApp) {
    private val proxy = LoopbackProxy(dial)

    /** The proxy URL for mpv and ffmpeg, or null while the app connects directly through the system resolver. */
    fun url(): String? {
        val s = AppNetwork.settings
        return if (s.proxy == null && s.doh == DohProvider.OFF) null else address()
    }

    internal fun address() = proxy.address()

    companion object {
        val shared by lazy { ProxyBridge() }
    }
}
