package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType

/** How the client goes out under the app's network. */
internal sealed interface TelegramWay {
    data class By(val route: TelegramRoute) : TelegramWay

    /**
     * Through the app's [LoopbackSocks][io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks], for what the library cannot do
     * itself. [network] tells one from the next, since a connection already made keeps the proxy or resolver it was dialed with.
     */
    data class Loopback(val network: NetworkSettings) : TelegramWay
}

/** A SOCKS5 server is given to the library, an HTTP proxy or a resolver goes through the loopback server, and a tunnel that is down blocks (ADR 0009). */
internal fun telegramWay(network: NetworkSettings): TelegramWay {
    val tunnel = network.tunnel
    val proxy = network.proxy
    return when {
        tunnel != null -> TelegramWay.By(tunnel.port?.let { TelegramRoute.Socks("127.0.0.1", it, tunnel.user, tunnel.password) } ?: TelegramRoute.Blocked)
        proxy?.type == ProxyType.SOCKS -> TelegramWay.By(TelegramRoute.Socks(proxy.host, proxy.port, proxy.user, proxy.password))
        proxy != null || network.doh != DohProvider.OFF -> TelegramWay.Loopback(network)
        else -> TelegramWay.By(TelegramRoute.Direct)
    }
}
