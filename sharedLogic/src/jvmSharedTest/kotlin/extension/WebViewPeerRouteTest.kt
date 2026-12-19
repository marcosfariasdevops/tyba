package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import okio.IOException
import java.io.BufferedInputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val EXT = "peer.ext"
private const val PEER = "peer-1"
private const val REPO = "https://repo.test/index.json"
private val LOAD_CODE = """
    globalThis.extension = {
      async search() {
        const r = await webview.load("https://example.org/page");
        return { items: [{ id: r.url, type: "video", title: r.html, url: r.url }] };
      },
    };
""".trimIndent()

private fun peerManifest() = Manifest(
    id = EXT,
    name = "Peer",
    version = "1.0.0",
    minApi = "2.0.0",
    domains = listOf("example.org"),
    capabilities = setOf(Capability.SEARCH, Capability.WEBVIEW),
    audience = Audience.GENERAL,
)

private class SigningKeys {
    private val pair = generateEd25519KeyPair()
    val public: ByteArray get() = pair.second

    fun sign(manifest: ByteArray, bundle: ByteArray): String = Base64.encode(signEd25519(pair.first, signedMessage(manifest, bundle)))
}

private class RecordingPeers(
    private val proxies: LoopbackProxies,
    var relaysPeer: Boolean = true,
) : RelayPeers {
    var dial: suspend (String, Int) -> Upstream = { _, _ -> throw IOException("peer dial not configured") }

    override fun relaying(source: String): List<String> = if (relaysPeer) listOf(PEER) else emptyList()
    override fun relays(deviceId: String): Boolean = relaysPeer && deviceId == PEER
    override suspend fun name(deviceId: String): String = "Desktop"
    override suspend fun proxy(deviceId: String): RelayProxy = RelayProxy(deviceId, "Desktop", proxies, dial)
    override suspend fun fetcher(deviceId: String): HttpFetcher = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "") }
}

private fun graph(
    webView: FakeWebViewBackend,
    peers: RelayPeers,
    networkEngine: FakeNetworkEngine,
): TestGraph = TestGraph(
    db = testDatabase(),
    extensionHttp = HttpFetcher { HttpResponse(it.url, 500, emptyMap(), "") },
    scope = CoroutineScope(Dispatchers.Unconfined),
    clock = { 1_000_000L },
    pacers = Pacers { 0L },
    relayPeers = peers,
    webView = webView,
    networkEngine = NetworkEngine.Factory { _ -> networkEngine },
    loopbackProxies = SocketLoopbackProxies(AppNetwork { FakeNetworkEngine() }),
)

private suspend fun TestGraph.installWebView(keys: SigningKeys = SigningKeys()) {
    db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
    val m = peerManifest()
    val mBytes = lenientJson.encodeToString(m).encodeToByteArray()
    val cBytes = LOAD_CODE.encodeToByteArray()
    db.extensions().upsertInstalled(
        InstalledExtension(m.id, REPO, m.name, m.version, mBytes.decodeToString(), LOAD_CODE, keys.sign(mBytes, cBytes), 0),
    )
}

private suspend fun TestGraph.routeThroughPeer() {
    prefs.set(relayRoutePref(EXT), RelayRoute.Through(PEER))
}

private fun requestStatus(proxy: WebViewProxy, requestHead: String): String = Socket("127.0.0.1", proxy.port).use { socket ->
    socket.soTimeout = 5_000
    socket.getOutputStream().write(
        "${requestHead}Proxy-Authorization: ${proxy.authorization()}\r\n\r\n".toByteArray(),
    )
    readHead(BufferedInputStream(socket.getInputStream())).orEmpty().lineSequence().firstOrNull().orEmpty()
}

private fun connectTo(proxy: WebViewProxy, target: String): String = Socket("127.0.0.1", proxy.port).use { socket ->
    socket.soTimeout = 5_000
    socket.getOutputStream().write(
        "CONNECT $target HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\n".toByteArray(),
    )
    readHead(BufferedInputStream(socket.getInputStream())).orEmpty().lineSequence().firstOrNull().orEmpty()
}

private fun connectAndReadPayload(proxy: WebViewProxy, target: String): Pair<String, String> {
    return Socket("127.0.0.1", proxy.port).use { socket ->
        socket.soTimeout = 5_000
        socket.getOutputStream().write(
            "CONNECT $target HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\n".toByteArray(),
        )
        val input = BufferedInputStream(socket.getInputStream())
        val status = readHead(input).orEmpty().lineSequence().firstOrNull().orEmpty()
        if (!status.contains("200")) return status to ""
        val bytes = ByteArray(4)
        var read = 0
        while (read < bytes.size) {
            val n = input.read(bytes, read, bytes.size - read)
            if (n < 0) break
            read += n
        }
        status to String(bytes, 0, read, Charsets.ISO_8859_1)
    }
}

class WebViewPeerRouteTest {
    @Test fun routedWebViewProxyDialsThroughPeerRelay() = runBlocking {
        val origin = ServerSocket(0)
        try {
            thread(isDaemon = true) {
                origin.accept().use { socket ->
                    socket.getOutputStream().write("PEER".toByteArray())
                    socket.getOutputStream().flush()
                }
            }
            val peerDials = CopyOnWriteArrayList<Pair<String, Int>>()
            val peers = RecordingPeers(SocketLoopbackProxies(AppNetwork { FakeNetworkEngine() })).apply {
                dial = { host, port ->
                    peerDials += host to port
                    val socket = Socket("127.0.0.1", origin.localPort)
                    Upstream(socket, BufferedInputStream(socket.getInputStream()))
                }
            }
            val webView = FakeWebViewBackend(
                onLoadHeadless = { _, proxy, req, _, _ ->
                    val (status, payload) = connectAndReadPayload(proxy, "example.org:443")
                    WebViewLoadOutcome(WebViewResult(req.url, "$status|$payload", null, emptyList(), "UA"), userAgent = "UA")
                },
            )
            val networkEngine = FakeNetworkEngine()
            val lib = graph(webView, peers, networkEngine)
            lib.installWebView()
            lib.routeThroughPeer()

            val page = withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("q") } }
            assertEquals("HTTP/1.1 200 Connection established|PEER", page.items.single().title)
            assertEquals(listOf("example.org" to 443), peerDials)
            assertTrue(networkEngine.dialed.isEmpty())
        } finally {
            origin.close()
        }
    }

    @Test fun policyDenialHappensBeforePeerDial() = runBlocking {
        val peerDials = CopyOnWriteArrayList<Pair<String, Int>>()
        val peers = RecordingPeers(SocketLoopbackProxies(AppNetwork { FakeNetworkEngine() })).apply {
            dial = { host, port ->
                peerDials += host to port
                throw IOException("must not dial")
            }
        }
        val statuses = CopyOnWriteArrayList<String>()
        val webView = FakeWebViewBackend(
            onLoadHeadless = { _, proxy, req, _, _ ->
                statuses += connectTo(proxy, "evil.org:443")
                statuses += requestStatus(proxy, "GET http://evil.org/a HTTP/1.1\r\nHost: evil.org\r\n")
                WebViewLoadOutcome(WebViewResult(req.url, "ok", null, emptyList(), "UA"), userAgent = "UA")
            },
        )
        val networkEngine = FakeNetworkEngine()
        val lib = graph(webView, peers, networkEngine)
        lib.installWebView()
        lib.routeThroughPeer()

        withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("q") } }
        assertTrue(statuses.isNotEmpty() && statuses.all { it.startsWith("HTTP/1.1 403") }, statuses.toString())
        assertTrue(peerDials.isEmpty(), "peer dialed: $peerDials")
        assertTrue(networkEngine.dialed.isEmpty(), "direct dialed: ${networkEngine.dialed}")
    }

    @Test fun peerDialFailureDoesNotFallBackToDirectNetwork() = runBlocking {
        val peerDials = CopyOnWriteArrayList<Pair<String, Int>>()
        val peers = RecordingPeers(SocketLoopbackProxies(AppNetwork { FakeNetworkEngine() })).apply {
            dial = { host, port ->
                peerDials += host to port
                throw IOException("peer unreachable")
            }
        }
        val statuses = CopyOnWriteArrayList<String>()
        val webView = FakeWebViewBackend(
            onLoadHeadless = { _, proxy, req, _, _ ->
                val status = connectTo(proxy, "example.org:443")
                statuses += status
                WebViewLoadOutcome(WebViewResult(req.url, status, null, emptyList(), "UA"), userAgent = "UA")
            },
        )
        val networkEngine = FakeNetworkEngine()
        val lib = graph(webView, peers, networkEngine)
        lib.installWebView()
        lib.routeThroughPeer()

        withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("q") } }
        assertEquals(listOf("HTTP/1.1 502 Bad Gateway"), statuses)
        assertEquals(listOf("example.org" to 443), peerDials)
        assertTrue(networkEngine.dialed.isEmpty(), "peer failure fell back to direct: ${networkEngine.dialed}")
    }

    @Test fun aRouteThroughAnUnavailablePeerFailsClosedWithoutDirectDial() = runBlocking {
        val peers = RecordingPeers(SocketLoopbackProxies(AppNetwork { FakeNetworkEngine() }), relaysPeer = false)
        val webView = FakeWebViewBackend()
        val networkEngine = FakeNetworkEngine()
        val lib = graph(webView, peers, networkEngine)
        lib.installWebView()
        lib.routeThroughPeer()

        val runtime = lib.extensions.openRuntime(EXT) ?: error("not installed")
        val failure = runtime.use { withTimeout(5_000) { assertFailsWith<Exception> { it.search("q") } } }
        assertTrue("Desktop is not connected" in failure.message.orEmpty(), failure.message)
        assertTrue(webView.headlessCalls.isEmpty(), "headless load ran without a connected peer")
        assertTrue(networkEngine.dialed.isEmpty(), "unavailable peer fell back to direct: ${networkEngine.dialed}")
    }
}
