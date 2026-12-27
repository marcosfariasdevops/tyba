package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val EXT = "b.ext"
private const val PEER = "peer-1"
private const val BUNDLE = """globalThis.extension = { async uploads(id) {
  const r = await http.get("https://example.org/" + id);
  if (r.status !== 200) throw new Error(r.status === 500 ? "boom" : "HTTP " + r.status);
  return { items: [] };
} };"""

class SourceRelayTest {
    private val direct = CopyOnWriteArrayList<String>()
    private var directStatus = 403

    private suspend fun graph(peers: RelayPeers): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher {
                direct += it.url
                HttpResponse(it.url, directStatus, emptyMap(), "")
            },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            relayPeers = peers,
        )
        val keys = Keys()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(Manifest(EXT, EXT, "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
        l.db.extensions().upsertInstalled(InstalledExtension(EXT, "https://repo.test/index.json", EXT, "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())))
        return l
    }

    private suspend fun TestGraph.uploads(id: String) = sourceCalls.callSource(EXT) { it.uploads(id) }

    @Test fun `a blocked source retries once through a relaying peer and stays there`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = graph(peers)
        l.uploads("a")
        assertEquals(listOf("https://example.org/a"), direct)
        assertEquals(listOf("https://example.org/a"), peers.fetched)
        assertEquals(mapOf(EXT to PEER), l.sourceRelay.moved.value)
        assertEquals(PEER, l.sourceRelay.proxyFor(EXT)?.deviceId)

        l.uploads("b")
        assertEquals(1, direct.size)
        assertEquals("https://example.org/b", peers.fetched.last())
    }

    @Test fun `without a peer that has the source the block stands`() = runBlocking<Unit> {
        val peers = FakePeers(relaying = emptyList())
        val l = graph(peers)
        assertTrue(assertFailsWith<Exception> { l.uploads("a") }.message.orEmpty().contains("403"))
        assertTrue(peers.fetched.isEmpty())
        assertNull(l.sourceRelay.proxyFor(EXT))
    }

    @Test fun `a failure that is not a block is not retried`() = runBlocking<Unit> {
        directStatus = 500
        val peers = FakePeers()
        val l = graph(peers)
        assertFailsWith<Exception> { l.uploads("a") }
        assertTrue(peers.fetched.isEmpty())
    }

    @Test fun `a route turned off stays direct`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = graph(peers)
        l.prefs.set(relayRoutePref(EXT), RelayRoute.Off)
        assertFailsWith<Exception> { l.uploads("a") }
        assertTrue(peers.fetched.isEmpty())
    }

    @Test fun `with a proxy set here a block is not moved to a peer`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = graph(peers)
        l.prefs.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
        assertTrue(assertFailsWith<Exception> { l.uploads("a") }.message.orEmpty().contains("403"))
        assertTrue(peers.fetched.isEmpty())
        assertTrue(l.sourceRelay.moved.value.isEmpty())
        assertNull(l.sourceRelay.proxyFor(EXT))
    }

    @Test fun `a source moved to a peer comes back once a proxy is set here`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = graph(peers)
        l.uploads("a")
        l.prefs.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
        assertNull(l.sourceRelay.proxyFor(EXT))
        assertTrue(l.sourceRelay.moved.value.isEmpty())
    }

    @Test fun `a route through a device that is away fails closed`() = runBlocking<Unit> {
        val peers = FakePeers(relaying = emptyList())
        val l = graph(peers)
        l.prefs.set(relayRoutePref(EXT), RelayRoute.Through(PEER))
        assertEquals("Desktop is not connected", assertFailsWith<RelayUnavailable> { l.uploads("a") }.message)
        assertTrue(direct.isEmpty())
        assertFailsWith<RelayUnavailable> { l.sourceRelay.proxyFor(EXT) }

        peers.relaying = listOf(PEER)
        l.uploads("b")
        assertTrue(direct.isEmpty())
        assertEquals(listOf("https://example.org/b"), peers.fetched)
    }

    @Test fun `a source is ready once a device it may go through relays`() = runBlocking<Unit> {
        val peers = FakePeers(relaying = listOf("another"))
        val l = graph(peers)
        l.prefs.set(relayRoutePref(EXT), RelayRoute.Through(PEER))
        assertFalse(l.sourceRelay.isReady(EXT))
        peers.relaying = listOf("another", PEER)
        assertTrue(l.sourceRelay.isReady(EXT))

        l.prefs.set(relayRoutePref(EXT), RelayRoute.Auto)
        assertTrue(l.sourceRelay.isReady(EXT))
        peers.relaying = emptyList()
        assertFalse(l.sourceRelay.isReady(EXT))
        // why: with one of them set the source goes through no device, so there is nothing to wait for
        l.prefs.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
        assertTrue(l.sourceRelay.isReady(EXT))
        l.prefs.set(ProxyPref, null)
        l.prefs.set(relayRoutePref(EXT), RelayRoute.Off)
        assertTrue(l.sourceRelay.isReady(EXT))
    }

    @Test fun `a peer that fails too puts the source back on direct`() = runBlocking<Unit> {
        val peers = FakePeers(status = 403)
        val l = graph(peers)
        assertFailsWith<Exception> { l.uploads("a") }
        assertEquals(1, peers.fetched.size)
        assertTrue(l.sourceRelay.moved.value.isEmpty())
        assertNull(l.sourceRelay.proxyFor(EXT))
    }

    @Test fun `a peer that stops relaying drops the automatic route`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = graph(peers)
        l.uploads("a")
        peers.relaying = emptyList()
        assertNull(l.sourceRelay.proxyFor(EXT))
        assertTrue(l.sourceRelay.moved.value.isEmpty())
    }

    @Test fun `block messages and routes`() {
        listOf("Sign in to confirm you're not a bot", "This video is not available in your country", "HTTP 429", "blocked by the server")
            .forEach { assertTrue(looksBlocked(Exception(it)), it) }
        assertFalse(looksBlocked(Exception("boom")))
        listOf(RelayRoute.Off, RelayRoute.Auto, RelayRoute.Through("abc")).forEach { assertEquals(it, RelayRoute.parse(it.encode())) }
        assertNull(RelayRoute.parse("through:"))
        assertEquals(RelayRoute.Auto, relayRoutePref(EXT).default)
    }
}
