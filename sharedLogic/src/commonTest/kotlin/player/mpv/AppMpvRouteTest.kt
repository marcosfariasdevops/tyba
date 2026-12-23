package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppMpvRouteTest {
    private val engine = FakeNetworkEngine(HttpStatusCode.OK)
    private val network = AppNetwork { engine }
    private val proxies = FakeLoopbackProxies()
    private var obstacle: String? = null
    private val route = AppMpvRoute(network, proxies) { obstacle }
    private val source = MediaSource("https://h/live.m3u8", StreamKind.HLS, headers = mapOf("Referer" to "https://r/"), title = "v")

    @Test fun whatMpvAsksForIsDialedAsTheAppDoes() = runTest {
        assertEquals(proxies.opened.single().address(), route.proxy(source))
        // why: the fake network records the dial and reaches nobody
        assertFailsWith<IOException> { proxies.opened.single().dial("h", 443) }
        assertEquals(listOf(FakeNetworkEngine.Dial("h", 443, publicOnly = false)), engine.dialed.toList())
        assertTrue(proxies.opened.single().allowHost("h"))
    }

    @Test fun aRelayedSourceTakesOnlyItsRelay() = runTest {
        val relay = RelayProxy("d", "Desk", proxies) { _, _ -> error("no dial") }
        val relayed = source.copy(relay = relay)
        assertEquals(relay.url, route.proxy(relayed))
        assertNull(route.playlist("https://h/live.m3u8", relayed))
        assertEquals(0, engine.clients.size)
    }

    @Test fun aPlaylistComesThroughTheAppsClient() = runTest {
        assertEquals("", route.playlist("https://h/live.m3u8", source))
        assertEquals(1, engine.clients.size)
        engine.status = HttpStatusCode.Forbidden
        assertFailsWith<IllegalArgumentException> { route.playlist("https://h/live.m3u8", source) }
    }

    @Test fun theRulesComeBeforeWhatThePlayerLacks() {
        assertNull(route.refusal(source))
        obstacle = "no libmpv"
        assertEquals("no libmpv", route.refusal(source))
        assertTrue("https" in route.refusal(source.copy(url = "http://h/x")).orEmpty())
    }
}
