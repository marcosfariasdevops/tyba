package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Route
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppMpvRouteTest {
    private val engine = FakeNetworkEngine(HttpStatusCode.OK)
    private val network = AppNetwork { engine }
    private val proxies = FakeLoopbackProxies()
    private var obstacle: String? = null
    private val route = AppMpvRoute(network, proxies) { obstacle }
    private val source = MediaSource("https://h/live.m3u8", StreamKind.HLS, headers = mapOf("Referer" to "https://r/"), title = "v")

    @Test fun whatMpvAsksForGoesThroughTheAppsClient() = runTest {
        val proxy = proxies.opened.single()
        assertEquals(proxy.address(), route.proxy(source))
        assertTrue(proxy.allowHost("h"))
        proxy.dial("h", 443).use { }
        assertEquals(listOf(FakeNetworkEngine.Client(Route.APP, publicOnlyDns = false)), engine.clients.toList())
        assertEquals(emptyList(), engine.dialed.toList())
    }

    @Test fun aPlaylistComesThroughTheAppsClient() = runTest {
        assertEquals("", route.playlist("https://h/live.m3u8", source))
        assertEquals(1, engine.clients.size)
        engine.status = HttpStatusCode.Forbidden
        assertFailsWith<IllegalArgumentException> { route.playlist("https://h/live.m3u8", source) }
    }

    @Test fun aSourceThroughAnotherDeviceNeverTakesTheAppsRoute() = runTest {
        val theirs = FakeLoopbackProxies(HttpStatusCode.OK)
        val relayed = source.copy(relay = RelayProxy("d", "Desk", theirs) { _, _ -> error("no dial") })
        assertNull(route.refusal(relayed))
        val address = route.proxy(relayed)
        assertNotEquals(route.proxy(source), address)
        assertEquals(address, route.proxy(relayed))
        proxies.opened.single { it.address() == address }.dial("h", 443).use { }
        assertEquals("", route.playlist("https://h/live.m3u8", relayed))
        theirs.status = HttpStatusCode.Forbidden
        assertFailsWith<IllegalArgumentException> { route.playlist("https://h/live.m3u8", relayed) }
        assertEquals(emptyList(), engine.clients.toList())
    }

    @Test fun theRulesComeBeforeWhatThePlayerLacks() {
        assertNull(route.refusal(source))
        obstacle = "no libmpv"
        assertEquals("no libmpv", route.refusal(source))
        assertTrue("https" in route.refusal(source.copy(url = "http://h/x")).orEmpty())
    }
}
