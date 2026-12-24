package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType

/** What the network lets torrents do now, as a screen says it. */
public enum class TorrentAccess {
    OPEN,

    /** They work through the tunnel, which hides the address and leaves fewer people to connect to. */
    THROUGH_TUNNEL,

    /** They work through the proxy, which hides the address and leaves fewer people to connect to. */
    THROUGH_PROXY,

    /** They work and dial people directly, but with the app's resolver, which leaves fewer people and hides no address. */
    THROUGH_RESOLVER,

    /** The connection is mobile data or metered, and torrents wait for Wi-Fi. */
    NEEDS_WIFI,

    /** Neither a proxy nor the tunnel is on, and torrents wait for one. */
    NEEDS_ROUTE,

    /** The tunnel is on but not up. */
    ROUTE_DOWN,
    ;

    /** True while nothing leaves. */
    public val blocked: Boolean get() = this >= NEEDS_WIFI
}

/** Where the traffic goes under a [TorrentAccess]. */
internal sealed interface TorrentWay {
    data class By(val route: TorrentRoute) : TorrentWay

    /**
     * Through a loopback server of the app that dials as every request does, for what the engine cannot do itself ([TorrentBridge]).
     * [network] tells one bridge from the next, since a connection it already made keeps the proxy or resolver it was dialed with.
     */
    data class Bridge(val network: NetworkSettings) : TorrentWay
}

private const val LOOPBACK = "127.0.0.1"

/** What torrents may do under [network], with the settings and whether the connection is [metered]. */
internal fun torrentAccess(network: NetworkSettings, metered: Boolean, wifiOnly: Boolean, routedOnly: Boolean): TorrentAccess = when {
    wifiOnly && metered -> TorrentAccess.NEEDS_WIFI
    network.tunnel != null -> if (network.tunnel.port == null) TorrentAccess.ROUTE_DOWN else TorrentAccess.THROUGH_TUNNEL
    network.proxy != null -> TorrentAccess.THROUGH_PROXY
    routedOnly -> TorrentAccess.NEEDS_ROUTE
    network.routed -> TorrentAccess.THROUGH_RESOLVER
    else -> TorrentAccess.OPEN
}

/** The way [access] leaves under [network]: a SOCKS5 server is given to the engine, an HTTP proxy or a resolver goes through the bridge. */
internal fun torrentWay(access: TorrentAccess, network: NetworkSettings): TorrentWay {
    val tunnel = network.tunnel
    val proxy = network.proxy
    return when {
        access.blocked -> TorrentWay.By(TorrentRoute.Blocked)
        tunnel != null -> TorrentWay.By(tunnel.port?.let { TorrentRoute.Proxy(LOOPBACK, it, tunnel.user, tunnel.password, carriesUdp = true) } ?: TorrentRoute.Blocked)
        proxy?.type == ProxyType.SOCKS -> TorrentWay.By(TorrentRoute.Proxy(proxy.host, proxy.port, proxy.user, proxy.password))
        proxy != null || network.doh != DohProvider.OFF -> TorrentWay.Bridge(network)
        else -> TorrentWay.By(TorrentRoute.Direct)
    }
}

/** The app's own SOCKS5 server on 127.0.0.1, whose connections are dialed as the app dials ([io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork.dialLikeApp]). */
public interface TorrentBridge {
    /** Starts it if it is not running and returns the way in. */
    public suspend fun open(): TorrentRoute.Proxy

    /** Stops it with every connection it carries; does nothing when it is not running. */
    public suspend fun close()
}
