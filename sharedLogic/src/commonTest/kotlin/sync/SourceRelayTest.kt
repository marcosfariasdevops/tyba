package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import java.io.IOException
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

/** Peers that relay as told, and fetch with the answer given, recording each request's url. */
private class FakePeers(var relaying: List<String> = listOf(PEER), var status: Int = 200) : RelayPeers {
    val fetched = CopyOnWriteArrayList<String>()
    override fun relaying(source: String) = relaying
    override fun relays(deviceId: String) = deviceId in relaying
    override suspend fun name(deviceId: String) = "Desktop"
    override suspend fun proxy(deviceId: String) = RelayProxy(deviceId, "Desktop", LoopbackProxy { _, _ -> throw IOException("unused") })
    override suspend fun fetcher(deviceId: String) = HttpFetcher {
        fetched += it.url
        HttpResponse(it.url, status, emptyMap(), "")
    }
}

class SourceRelayTest {
    private val direct = CopyOnWriteArrayList<String>()
    private var directStatus = 403

    private suspend fun library(peers: RelayPeers): Library {
        val l = Library(
            testDatabase(),
            extensionHttp = HttpFetcher {
                direct += it.url
                HttpResponse(it.url, directStatus, emptyMap(), "")
            },
            scope = CoroutineScope(Dispatchers.Unconfined),
            relayPeers = peers,
        )
        val keys = Keys()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(Manifest(EXT, EXT, "1.0.0", "1.0.0", listOf("example.org"), setOf(Capability.CREATOR)))
        l.db.extensions().upsertInstalled(InstalledExtension(EXT, "https://repo.test/index.json", EXT, "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())))
        return l
    }

    private suspend fun Library.uploads(id: String) = callSource(EXT) { it.uploads(id) }

    @Test fun `a blocked source retries once through a relaying peer and stays there`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = library(peers)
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
        val l = library(peers)
        assertTrue(assertFailsWith<Exception> { l.uploads("a") }.message.orEmpty().contains("403"))
        assertTrue(peers.fetched.isEmpty())
        assertNull(l.sourceRelay.proxyFor(EXT))
    }

    @Test fun `a failure that is not a block is not retried`() = runBlocking<Unit> {
        directStatus = 500
        val peers = FakePeers()
        val l = library(peers)
        assertFailsWith<Exception> { l.uploads("a") }
        assertTrue(peers.fetched.isEmpty())
    }

    @Test fun `a route turned off stays direct`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = library(peers)
        l.set(relayRoutePref(EXT), RelayRoute.Off)
        assertFailsWith<Exception> { l.uploads("a") }
        assertTrue(peers.fetched.isEmpty())
    }

    @Test fun `with a proxy set here a block is not moved to a peer`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = library(peers)
        l.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
        assertTrue(assertFailsWith<Exception> { l.uploads("a") }.message.orEmpty().contains("403"))
        assertTrue(peers.fetched.isEmpty())
        assertTrue(l.sourceRelay.moved.value.isEmpty())
        assertNull(l.sourceRelay.proxyFor(EXT))
    }

    @Test fun `a source moved to a peer comes back once a proxy is set here`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = library(peers)
        l.uploads("a")
        l.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
        assertNull(l.sourceRelay.proxyFor(EXT))
        assertTrue(l.sourceRelay.moved.value.isEmpty())
    }

    @Test fun `a route through a device that is away fails closed`() = runBlocking<Unit> {
        val peers = FakePeers(relaying = emptyList())
        val l = library(peers)
        l.set(relayRoutePref(EXT), RelayRoute.Through(PEER))
        assertEquals("Desktop is not connected", assertFailsWith<RelayUnavailable> { l.uploads("a") }.message)
        assertTrue(direct.isEmpty())
        assertFailsWith<RelayUnavailable> { l.sourceRelay.proxyFor(EXT) }

        peers.relaying = listOf(PEER)
        l.uploads("b")
        assertTrue(direct.isEmpty())
        assertEquals(listOf("https://example.org/b"), peers.fetched)
    }

    @Test fun `a peer that fails too puts the source back on direct`() = runBlocking<Unit> {
        val peers = FakePeers(status = 403)
        val l = library(peers)
        assertFailsWith<Exception> { l.uploads("a") }
        assertEquals(1, peers.fetched.size)
        assertTrue(l.sourceRelay.moved.value.isEmpty())
        assertNull(l.sourceRelay.proxyFor(EXT))
    }

    @Test fun `a peer that stops relaying drops the automatic route`() = runBlocking<Unit> {
        val peers = FakePeers()
        val l = library(peers)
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
