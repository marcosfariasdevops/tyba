package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class TelegramWayTest {
    private val socks = ProxySetting(ProxyType.SOCKS, "proxy.example", 1080, "u", "p")
    private val http = ProxySetting(ProxyType.HTTP, "proxy.example", 8080, "u", "p")

    @Test fun goesByItselfWithNothingSet() = assertEquals(TelegramWay.By(TelegramRoute.Direct), telegramWay(NetworkSettings()))

    @Test fun givesASocksProxyToTheLibrary() = assertEquals(TelegramWay.By(TelegramRoute.Socks("proxy.example", 1080, "u", "p")), telegramWay(NetworkSettings(proxy = socks)))

    @Test fun aTunnelWinsOverTheProxyAndTheResolver() = assertEquals(
        TelegramWay.By(TelegramRoute.Socks("127.0.0.1", 9000, "tyba", "pw")),
        telegramWay(NetworkSettings(proxy = http, doh = DohProvider.QUAD9, tunnel = TunnelRoute(9000, "tyba", "pw"))),
    )

    @Test fun aTunnelThatIsDownBlocks() = assertEquals(TelegramWay.By(TelegramRoute.Blocked), telegramWay(NetworkSettings(proxy = socks, tunnel = TunnelRoute(null))))

    @Test fun anHttpProxyAndAResolverGoThroughTheLoopbackServer() = listOf(NetworkSettings(proxy = http), NetworkSettings(doh = DohProvider.QUAD9)).forEach { assertEquals(TelegramWay.Loopback(it), telegramWay(it)) }

    @Test fun anotherResolverIsAnotherWay() = assertNotEquals(telegramWay(NetworkSettings(doh = DohProvider.QUAD9)), telegramWay(NetworkSettings(doh = DohProvider.CLOUDFLARE)))
}
