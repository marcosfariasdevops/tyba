package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream

/**
 * A loopback HTTP proxy for mpv and ffmpeg, opened by [proxies]. They take only an HTTP proxy and ask the system resolver,
 * so they point here and every connection is dialed the way [network] dials: through the SOCKS or HTTP proxy,
 * the WireGuard tunnel, or to addresses from the DNS-over-HTTPS resolver. `desktopModule` builds one per process.
 */
internal class ProxyBridge(
    private val network: AppNetwork,
    proxies: LoopbackProxies,
    dial: suspend (String, Int) -> Upstream = { host, port -> network.dialLikeApp(host, port) },
) {
    private val proxy = proxies.open(dial)

    /**
     * The proxy URL for mpv and ffmpeg, or null while the app connects directly through the system resolver. Until the stored settings
     * apply it is the bridge, whose dials wait for them.
     */
    fun url(): String? = if (!network.routed) null else address()

    internal fun address() = proxy.address()
}
