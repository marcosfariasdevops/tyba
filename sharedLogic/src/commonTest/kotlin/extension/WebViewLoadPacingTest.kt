package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.FakePeers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.testing.FakeWebViewBackend
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import okio.IOException
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val EXT = "test.ext"
private const val OTHER = "other.ext"
private const val PEER = "peer-1"
private const val REPO = "https://repo.test/index.json"

private fun webViewManifest(id: String = EXT, domains: List<String> = listOf("example.org", "other.example")) = manifest(domains = domains).copy(
    id = id,
    name = if (id == EXT) "Test" else "Other",
    capabilities = setOf(Capability.SEARCH, Capability.WEBVIEW),
)

private val PACED_CODE = """
    globalThis.extension = {
      async search(q) {
        const i = q.indexOf("|");
        const kind = q.slice(0, i);
        const host = q.slice(i + 1);
        if (kind === "web") {
          await webview.load("https://" + host + "/page");
        } else if (kind === "http") {
          await http.get("https://" + host + "/api");
        } else if (kind === "httpThenWeb") {
          const res = await http.get("https://" + host + "/limited");
          if (res.status !== 429) throw new Error("unexpected status " + res.status);
          await webview.load("https://" + host + "/page");
        }
        return { items: [{ id: q, type: "video", title: "ok", url: "https://example.org/v" }] };
      },
    };
""".trimIndent()

private val SERIAL_CODE = """
    globalThis.extension = {
      async search(q) {
        await http.get("https://example.org/" + q + "/enter");
        const r = await webview.load("https://example.org/" + q);
        return { items: [{ id: r.url, type: "video", title: r.html, url: r.url }] };
      },
    };
""".trimIndent()

private fun webViewLoadCode(timeoutMillis: Long?) = """
    globalThis.extension = {
      async search() {
        const r = await webview.load("https://example.org/page"${timeoutMillis?.let { ", { timeoutMillis: $it }" }.orEmpty()});
        return { items: [{ id: r.url, type: "video", title: r.html, url: r.url }] };
      },
    };
""".trimIndent()

private const val HANG_CODE = """globalThis.extension = { async search() { return new Promise(() => {}); } };"""

private fun testGraph(
    extensionHttp: HttpFetcher = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "") },
    webView: FakeWebViewBackend = FakeWebViewBackend(),
    pacers: Pacers = Pacers { 0L },
): TestGraph = TestGraph(
    db = testDatabase(),
    extensionHttp = extensionHttp,
    scope = CoroutineScope(Dispatchers.Unconfined),
    clock = { 1_000_000L },
    pacers = pacers,
    relayPeers = FakePeers(),
    webView = webView,
    networkEngine = NetworkEngine.Factory { _ -> FakeNetworkEngine() },
    loopbackProxies = FakeLoopbackProxies(),
)

private suspend fun TestGraph.install(vararg extensions: Pair<Manifest, String>, keys: Keys = Keys()) {
    db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
    for ((m, code) in extensions) {
        val mBytes = lenientJson.encodeToString(m).encodeToByteArray()
        val cBytes = code.encodeToByteArray()
        db.extensions().upsertInstalled(
            InstalledExtension(m.id, REPO, m.name, m.version, mBytes.decodeToString(), code, keys.sign(mBytes, cBytes), 0),
        )
    }
}

class WebViewLoadPacingTest {
    @Test fun webViewLoadSharesHttpPacersByExtensionHostAndRoute() = runBlocking {
        val pacers = Pacers { 0L }
        val fake = FakeWebViewBackend()
        val httpRequests = mutableListOf<String>()
        val lib = testGraph(
            extensionHttp = HttpFetcher { req ->
                httpRequests += req.url
                HttpResponse(req.url, 200, emptyMap(), "ok")
            },
            webView = fake,
            pacers = pacers,
        )
        lib.install(webViewManifest(EXT) to PACED_CODE, webViewManifest(OTHER) to PACED_CODE)
        lib.prefs.set(rateLimitPref(EXT), RateLimit.Fixed(1))
        lib.prefs.set(rateLimitPref(OTHER), RateLimit.Fixed(1))
        lib.prefs.set(relayRoutePref(EXT), RelayRoute.Through(PEER))
        lib.prefs.set(relayRoutePref(OTHER), RelayRoute.Through(PEER))

        withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("web|example.org") } }
        assertEquals(listOf("https://example.org/page"), fake.headlessCalls.map { it.request.url })
        assertTrue(pacers.of(EXT, "example.org", PEER).blockedFor() > 0L)
        assertEquals(0L, pacers.of(EXT, "example.org").blockedFor())
        assertEquals(0L, pacers.of(EXT, "other.example", PEER).blockedFor())
        assertEquals(0L, pacers.of(OTHER, "example.org", PEER).blockedFor())

        // Another host for the same extension has its own pace.
        withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("web|other.example") } }
        assertEquals(2, fake.headlessCalls.size)

        // Another extension has its own pace for the same host and route.
        withTimeout(5_000) { lib.sourceCalls.callSource(OTHER) { it.search("web|example.org") } }
        assertEquals(3, fake.headlessCalls.size)

        // HTTP shares the route-keyed pacer slot that webview.load consumed.
        val refused = assertFails {
            withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("http|example.org") } }
        }
        assertTrue("rate limited by example.org" in refused.message.orEmpty(), refused.message)
        assertTrue(httpRequests.isEmpty())

        // The direct route has a separate slot and is not poisoned by the relayed route's pace.
        lib.prefs.set(relayRoutePref(EXT), RelayRoute.Off)
        withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("http|example.org") } }
        assertEquals(listOf("https://example.org/api"), httpRequests)
    }

    @Test fun httpPacerRefusalBlocksTheNextWebViewLoad() = runBlocking {
        val fetches = mutableListOf<String>()
        val fake = FakeWebViewBackend()
        val lib = testGraph(
            extensionHttp = HttpFetcher { req ->
                fetches += req.url
                HttpResponse(req.url, 429, mapOf("retry-after" to "120"), "")
            },
            webView = fake,
        )
        lib.install(webViewManifest() to PACED_CODE)
        lib.prefs.set(relayRoutePref(EXT), RelayRoute.Off)

        val refused = assertFails {
            withTimeout(5_000) { lib.sourceCalls.callSource(EXT) { it.search("httpThenWeb|example.org") } }
        }
        assertTrue("rate limited by example.org" in refused.message.orEmpty(), refused.message)
        assertEquals(listOf("https://example.org/limited"), fetches)
        assertTrue(fake.headlessCalls.isEmpty())
    }

    @Test fun headlessLoadsSerializePerExtensionAcrossCalls() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val secondHttpReached = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val otherStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val seen = mutableListOf<String>()
        val lock = Mutex()
        val active = AtomicInt(0)
        var maxActive = 0

        val fake = FakeWebViewBackend(
            onLoadHeadless = { _, _, req, _, _ ->
                val otherExtension = req.url.endsWith("/other")
                if (!otherExtension) {
                    lock.withLock {
                        active.incrementAndFetch()
                        maxActive = maxOf(maxActive, active.load())
                    }
                }
                lock.withLock { seen += req.url }
                try {
                    when {
                        req.url.endsWith("/first") -> {
                            firstStarted.complete(Unit)
                            releaseFirst.await()
                        }

                        otherExtension -> otherStarted.complete(Unit)

                        req.url.endsWith("/second") -> secondStarted.complete(Unit)
                    }
                    WebViewLoadOutcome(WebViewResult(req.url, "<html>ok</html>", null, emptyList(), "FakeWebView/1.0"), userAgent = "FakeWebView/1.0")
                } finally {
                    if (!otherExtension) lock.withLock { active.decrementAndFetch() }
                }
            },
        )
        val lib = testGraph(
            extensionHttp = HttpFetcher { req ->
                if (req.url.endsWith("/second/enter")) secondHttpReached.complete(Unit)
                HttpResponse(req.url, 200, emptyMap(), "ok")
            },
            webView = fake,
        )
        lib.install(webViewManifest(EXT) to SERIAL_CODE, webViewManifest(OTHER) to SERIAL_CODE)

        val first = async(Dispatchers.Default) { lib.sourceCalls.callSource(EXT) { it.search("first") } }
        try {
            withTimeout(5_000) { firstStarted.await() }
            val second = async(Dispatchers.Default) { lib.sourceCalls.callSource(EXT) { it.search("second") } }
            val other = async(Dispatchers.Default) { lib.sourceCalls.callSource(OTHER) { it.search("other") } }
            try {
                withTimeout(5_000) { secondHttpReached.await() }
                assertNull(withTimeoutOrNull(400) { secondStarted.await() })

                withTimeout(5_000) { otherStarted.await() }
                withTimeout(5_000) { other.await() }

                releaseFirst.complete(Unit)
                withTimeout(5_000) { first.await() }
                withTimeout(5_000) { second.await() }
                assertTrue(secondStarted.isCompleted)
                assertEquals(1, maxActive)
                assertEquals(
                    setOf("https://example.org/first", "https://example.org/other", "https://example.org/second"),
                    seen.toSet(),
                )
                assertTrue(seen.indexOf("https://example.org/first") < seen.indexOf("https://example.org/second"))
            } finally {
                releaseFirst.complete(Unit)
                second.cancel()
                other.cancel()
            }
        } finally {
            releaseFirst.complete(Unit)
            first.cancel()
        }
    }

    @Test fun aFailedHeadlessLoadReleasesTheExtensionSlot() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val failNow = CompletableDeferred<Unit>()
        val secondHttpReached = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val seen = mutableListOf<String>()
        val lock = Mutex()
        val fake = FakeWebViewBackend(
            onLoadHeadless = { _, _, req, _, _ ->
                lock.withLock { seen += req.url }
                if (req.url.endsWith("/fail")) {
                    firstStarted.complete(Unit)
                    failNow.await()
                    throw IOException("load failed")
                }
                secondStarted.complete(Unit)
                WebViewLoadOutcome(WebViewResult(req.url, "<html>ok</html>", null, emptyList(), "FakeWebView/1.0"), userAgent = "FakeWebView/1.0")
            },
        )
        val lib = testGraph(
            extensionHttp = HttpFetcher { req ->
                if (req.url.endsWith("/ok/enter")) secondHttpReached.complete(Unit)
                HttpResponse(req.url, 200, emptyMap(), "ok")
            },
            webView = fake,
        )
        lib.install(webViewManifest() to SERIAL_CODE)

        val first = async(Dispatchers.Default) { runCatching { lib.sourceCalls.callSource(EXT) { it.search("fail") } } }
        try {
            withTimeout(5_000) { firstStarted.await() }
            val second = async(Dispatchers.Default) { lib.sourceCalls.callSource(EXT) { it.search("ok") } }
            try {
                withTimeout(5_000) { secondHttpReached.await() }
                assertNull(withTimeoutOrNull(400) { secondStarted.await() })

                failNow.complete(Unit)
                val failed = withTimeout(5_000) { first.await() }
                assertTrue(failed.isFailure)
                withTimeout(5_000) { second.await() }
                assertTrue(secondStarted.isCompleted)
                assertEquals(listOf("https://example.org/fail", "https://example.org/ok"), seen)
            } finally {
                failNow.complete(Unit)
                second.cancel()
            }
        } finally {
            failNow.complete(Unit)
            first.cancel()
        }
    }

    @Test fun webViewCallBudgetIs60sWhileADefaultLoadStays30s() = runTest {
        assertEquals(30_000L, CALL_TIMEOUT_MILLIS)
        assertEquals(30_000L, seenRepositoryLoadTimeout(timeoutMillis = null))
        assertEquals(30_000L, seenRepositoryLoadTimeout(timeoutMillis = 45_000L))
        assertEquals(30_000L, seenRepositoryLoadTimeout(timeoutMillis = 120_000L))
        assertEquals(5_000L, seenDirectLoadTimeout(timeoutMillis = 120_000L, callTimeoutMillis = 5_000L))
    }

    @Test fun webViewCapableOuterCallTimesOutAt60s() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        hangingRuntime(webViewManifest(), dispatcher).use { runtime ->
            val call = async { runCatching { runtime.search("q") } }
            runCurrent()
            advanceTimeBy(30_001)
            runCurrent()
            assertFalse(call.isCompleted, "WebView-capable call timed out at the ordinary 30s budget")
            advanceTimeBy(30_000)
            runCurrent()
            assertTrue(call.isCompleted, "WebView-capable call did not time out at the 60s budget")
            val result = call.await()
            assertTrue(result.isFailure)
            assertTrue("timed out" in result.exceptionOrNull()?.message.orEmpty(), result.exceptionOrNull()?.message)
        }
    }

    @Test fun ordinaryOuterCallTimesOutAt30s() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        hangingRuntime(manifest(), dispatcher).use { runtime ->
            val call = async { runCatching { runtime.search("q") } }
            runCurrent()
            advanceTimeBy(29_999)
            runCurrent()
            assertFalse(call.isCompleted, "ordinary call timed out before 30s")
            advanceTimeBy(2)
            runCurrent()
            assertTrue(call.isCompleted, "ordinary call did not time out at 30s")
            val result = call.await()
            assertTrue(result.isFailure)
            assertTrue("timed out" in result.exceptionOrNull()?.message.orEmpty(), result.exceptionOrNull()?.message)
        }
    }

    private suspend fun hangingRuntime(m: Manifest, dispatcher: CoroutineDispatcher): ExtensionRuntime {
        val proxies = WebViewProxies(AppNetwork { FakeNetworkEngine() }, FakeLoopbackProxies())
        val webView = if (Capability.WEBVIEW in m.capabilities) FakeWebViewBackend() else null
        return ExtensionRuntime.load(
            VerifiedExtension(m, HANG_CODE),
            HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "") },
            MemoryStore(),
            dispatcher = dispatcher,
            webView = webView,
            webViewProxies = proxies,
        )
    }

    private suspend fun seenRepositoryLoadTimeout(timeoutMillis: Long?): Long {
        val fake = FakeWebViewBackend()
        val lib = testGraph(webView = fake)
        lib.install(webViewManifest() to webViewLoadCode(timeoutMillis))
        lib.sourceCalls.callSource(EXT) { it.search("q") }
        return checkNotNull(fake.headlessCalls.single().request.timeoutMillis)
    }

    private suspend fun seenDirectLoadTimeout(timeoutMillis: Long?, callTimeoutMillis: Long): Long {
        val fake = FakeWebViewBackend()
        val proxies = WebViewProxies(AppNetwork { FakeNetworkEngine() }, FakeLoopbackProxies())
        val extension = VerifiedExtension(webViewManifest(), webViewLoadCode(timeoutMillis))
        ExtensionRuntime.load(
            extension,
            HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "") },
            MemoryStore(),
            callTimeoutMillis = callTimeoutMillis,
            webView = fake,
            webViewProxies = proxies,
        ).use { it.search("q") }
        return checkNotNull(fake.headlessCalls.single().request.timeoutMillis)
    }
}
