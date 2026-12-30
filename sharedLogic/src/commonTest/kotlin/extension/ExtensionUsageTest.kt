package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.storeWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

private const val EXT = "test.ext"
private const val WAIT = 5_000L
private val OLD = WebViewCookie("sid", "old", "example.org")

/** Runs the search text as the body of `search`, so each test writes the calls it needs. */
private const val EVAL = """globalThis.extension = { async search(q) { await (new Function("return (async () => {" + q + "})()"))(); return { items: [] }; } };"""

/** Noon of the [n]th day of the tests where the device is, away from midnight and from a change of the clocks. */
private fun noon(n: Int): Long = LocalDate(2026, 5, 18).plus(n, DateTimeUnit.DAY).atStartOfDayIn(systemTimeZone()).plus(12.hours).toEpochMilliseconds()

private fun loaded(url: String, cookies: List<WebViewCookie> = emptyList()) = WebViewLoadOutcome(WebViewResult(url, "<html>ok</html>"), cookies, "UA/1")

class ExtensionUsageTest {
    private var now = noon(0)
    private val fake = FakeWebViewBackend()
    private lateinit var usage: ExtensionUsageRepository

    private suspend fun graph(http: HttpFetcher = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "ok") }): TestGraph = testGraph(
        extensionHttp = http,
        clock = { now },
        webView = fake,
        networkEngine = NetworkEngine.Factory { FakeNetworkEngine() },
        loopbackProxies = FakeLoopbackProxies(),
    ).also {
        it.install()
        usage = it.get()
    }

    private suspend fun TestGraph.install(version: String = "1.0.0") {
        val m = manifest(domains = listOf("example.org", "other.example")).copy(version = version, capabilities = setOf(Capability.SEARCH, Capability.WEBVIEW))
        val result = extensions.installUnsigned(parseUnsignedExtension(lenientJson.encodeToString(m).encodeToByteArray(), EVAL.encodeToByteArray()), m.domains.toSet(), approvedHiddenBrowser = true)
        assertEquals(InstallResult.Installed, result)
    }

    private suspend fun TestGraph.run(js: String) {
        checkNotNull(extensions.openRuntime(EXT)).use { it.search(js) }
    }

    private suspend fun TestGraph.used(): ExtensionUsage {
        storeWrites.await()
        return usage.usage(EXT).first()
    }

    /** What was counted, by kind and host. */
    private suspend fun TestGraph.counts(): Map<ExtensionUse, Map<String, Int>> = used().hosts.mapValues { (_, hosts) -> hosts.associate { it.host to it.count } }

    private fun visit(host: String = "example.org") = usage.record(EXT, host, setOf(ExtensionUse.HIDDEN_PAGE))

    @Test fun aPageCountsByHostWithTheTimeOfTheLastOne() = runBlocking<Unit> {
        val lib = graph()
        assertEquals(emptyMap(), lib.used().hosts)
        lib.run("""await webview.load("https://EXAMPLE.org/a?token=secret");""")
        now += 60_000
        lib.run("""await webview.load("https://example.org/b"); await webview.load("https://other.example/c");""")
        val hosts = lib.used().hosts
        assertEquals(setOf(ExtensionUse.HIDDEN_PAGE), hosts.keys)
        assertEquals(listOf(UsedHost("example.org", 2, now), UsedHost("other.example", 1, now)), hosts[ExtensionUse.HIDDEN_PAGE])
    }

    @Test fun eachThingAskedOfThePageIsCounted() = runBlocking<Unit> {
        val lib = graph()
        lib.run("""await webview.load("https://example.org/a", { initScript: "window.x = 1" });""")
        lib.run("""await webview.load("https://example.org/a", { intercept: ["list"] });""")
        lib.run("""await webview.load("https://other.example/a", { intercept: ["list"], captureResponseBody: true });""")
        assertEquals(
            mapOf(
                ExtensionUse.HIDDEN_PAGE to mapOf("example.org" to 2, "other.example" to 1),
                ExtensionUse.INIT_SCRIPT to mapOf("example.org" to 1),
                ExtensionUse.INTERCEPT to mapOf("example.org" to 1, "other.example" to 1),
                ExtensionUse.RESPONSE_BODY to mapOf("other.example" to 1),
            ),
            lib.counts(),
        )
    }

    // why: no request is read without a pattern, and the drivers run no blank script
    @Test fun whatAsksForNothingIsNotCounted() = runBlocking<Unit> {
        val lib = graph()
        lib.run("""await webview.load("https://example.org/a", { captureResponseBody: true, initScript: " ", intercept: [] });""")
        assertEquals(mapOf(ExtensionUse.HIDDEN_PAGE to mapOf("example.org" to 1)), lib.counts())
    }

    @Test fun aRefusedPageIsNotCounted() = runBlocking<Unit> {
        val lib = graph()
        assertFails { lib.run("""await webview.load("https://evil.test/a");""") }
        assertFails { lib.run("""await webview.load("https://example.org/a", { initScript: "x".repeat(${MAX_WEBVIEW_INIT_SCRIPT_CHARS + 1}) });""") }
        assertEquals(emptyMap(), lib.used().hosts)
    }

    @Test fun aPageTheRateLimitHoldsBackIsNotCounted() = runBlocking<Unit> {
        val lib = graph()
        lib.prefs.set(rateLimitPref(EXT), RateLimit.Fixed(1))
        lib.run("""await webview.load("https://example.org/a");""")
        assertFails { lib.run("""await webview.load("https://example.org/b");""") }
        assertEquals(1, fake.headlessCalls.size)
        assertEquals(mapOf(ExtensionUse.HIDDEN_PAGE to mapOf("example.org" to 1)), lib.counts())
    }

    @Test fun aPageThatTimesOutIsCounted() = runBlocking<Unit> {
        val lib = graph()
        fake.onLoadHeadless = { _, _, _, _, _ -> awaitCancellation() }
        assertFails { lib.run("""await webview.load("https://example.org/a", { timeoutMillis: 500 });""") }
        assertEquals(1, fake.headlessCalls.size)
        assertEquals(mapOf(ExtensionUse.HIDDEN_PAGE to mapOf("example.org" to 1)), lib.counts())
    }

    @Test fun aBrowserCheckThePersonFinishedIsCounted() = runBlocking<Unit> {
        val lib = graph()
        lib.extensions.openInteractiveWebView(EXT, "https://other.example/check?id=1", ChallengeKind.VERIFY)
        assertEquals(mapOf(ExtensionUse.BROWSER_CHECK to listOf(UsedHost("other.example", 1, now))), lib.used().hosts)
    }

    @Test fun aClosedCheckASignInAndAWindowThePersonOpenedAreNotCounted() = runBlocking<Unit> {
        val lib = graph()
        lib.extensions.openInteractiveWebView(EXT, "https://example.org/login", ChallengeKind.SIGN_IN)
        lib.extensions.openInteractiveWebView(EXT)
        fake.onOpenInteractive = { _, _, _, _, _, _ -> WebViewSessionSnapshot(cancelled = true) }
        lib.extensions.openInteractiveWebView(EXT, "https://example.org/check", ChallengeKind.VERIFY)
        assertEquals(3, fake.interactiveCalls.size)
        assertEquals(emptyMap(), lib.used().hosts)
    }

    @Test fun daysAddUpAndTheThirtyFirstLeaves() = runBlocking<Unit> {
        val lib = graph()
        visit()
        now = noon(29)
        visit()
        assertEquals(listOf(UsedHost("example.org", 2, noon(29))), lib.used().hosts[ExtensionUse.HIDDEN_PAGE])
        now = noon(30)
        assertEquals(listOf(UsedHost("example.org", 1, noon(29))), lib.used().hosts[ExtensionUse.HIDDEN_PAGE])
        now = noon(59)
        assertEquals(emptyMap(), lib.used().hosts)
    }

    // why: a clock set back shows what a prune left, which the reading alone would hide
    @Test fun oldDaysAreRemovedByTheDailyPruneAndByTheNextWrite() = runBlocking<Unit> {
        val lib = graph()
        visit()
        lib.storeWrites.await()
        now = noon(29)
        usage.startAndPrune()
        now = noon(0)
        assertEquals(mapOf(ExtensionUse.HIDDEN_PAGE to mapOf("example.org" to 1)), lib.counts())
        now = noon(30)
        usage.startAndPrune()
        now = noon(0)
        assertEquals(emptyMap(), lib.used().hosts)

        visit()
        lib.storeWrites.await()
        now = noon(30)
        visit("other.example")
        lib.storeWrites.await()
        now = noon(0)
        assertEquals(mapOf(ExtensionUse.HIDDEN_PAGE to mapOf("other.example" to 1)), lib.counts())
    }

    // why: a background refresh on Android runs extensions before the app has started
    @Test fun aRecordBeforeTheStartNotesItToo() = runBlocking<Unit> {
        val lib = graph()
        visit()
        assertEquals(noon(0), lib.used().sinceMillis)
        now = noon(3)
        visit()
        usage.startAndPrune()
        assertEquals(noon(0), lib.used().sinceMillis)
    }

    @Test fun theStartIsNotedOnce() = runBlocking<Unit> {
        val lib = graph()
        assertNull(lib.used().sinceMillis)
        usage.startAndPrune()
        now = noon(3)
        usage.startAndPrune()
        assertEquals(noon(0), lib.used().sinceMillis)
    }

    @Test fun anUpdateKeepsTheUsageAndAnUninstallRemovesIt() = runBlocking<Unit> {
        val lib = graph()
        visit()
        lib.install("1.1.0")
        assertEquals(1, lib.counts().size)
        visit()
        lib.extensions.uninstall(EXT)
        assertEquals(emptyMap(), lib.used().hosts)
        lib.install()
        assertEquals(emptyMap(), lib.used().hosts)
    }

    @Test fun aWriteThatComesAfterTheUninstallIsDropped() = runBlocking<Unit> {
        val lib = graph()
        lib.extensions.uninstall(EXT)
        visit()
        lib.storeWrites.await()
        lib.install()
        assertEquals(emptyMap(), lib.used().hosts)
        visit()
        assertEquals(mapOf(ExtensionUse.HIDDEN_PAGE to mapOf("example.org" to 1)), lib.counts())
    }

    @Test fun removingTheRepoRemovesTheUsage() = runBlocking<Unit> {
        val lib = graph()
        visit()
        lib.extensions.removeRepo(LOCAL_REPO)
        lib.install()
        assertEquals(emptyMap(), lib.used().hosts)
    }

    @Test fun clearingTheBrowserDataKeepsTheUsage() = runBlocking<Unit> {
        val lib = graph()
        lib.run("""await webview.load("https://example.org/a");""")
        lib.extensions.clearWebViewSession(EXT)
        assertEquals(mapOf(ExtensionUse.HIDDEN_PAGE to mapOf("example.org" to 1)), lib.counts())
    }

    @Test fun aLoadThatRunsDuringAClearDoesNotSaveTheOldCookiesAgain() = runBlocking<Unit> {
        val lib = graph()
        val old = WebViewCookie("sid", "old", "example.org")
        lib.prefs.set(webViewCookiesPref(EXT), listOf(old))
        lib.prefs.set(webViewUserAgentPref(EXT), "Old/1")
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        fake.onLoadHeadless = { _, _, request, cookies, _ ->
            if (request.url.endsWith("/first")) {
                started.complete(Unit)
                finish.await()
            }
            loaded(request.url, cookies)
        }
        val call = async { lib.run("""await webview.load("https://example.org/first"); await webview.load("https://example.org/second");""") }
        withTimeout(WAIT) { started.await() }
        val clear = async { lib.extensions.clearWebViewSession(EXT) }
        // why: the engine still uses the profile folder, so it goes only after the load
        assertNull(withTimeoutOrNull(300) { clear.await() })
        assertTrue(fake.clearedIds.isEmpty())
        finish.complete(Unit)
        withTimeout(WAIT) {
            clear.await()
            call.await()
        }
        lib.storeWrites.await()
        assertEquals(listOf(listOf(old), emptyList()), fake.headlessCalls.map { it.cookies })
        assertEquals(emptyList(), lib.prefs.prefValue(webViewCookiesPref(EXT)))
        assertNull(lib.prefs.prefValue(webViewUserAgentPref(EXT)))

        // The next call has a session of its own, which is saved.
        val fresh = WebViewCookie("sid", "new", "example.org")
        fake.onLoadHeadless = { _, _, request, _, _ -> loaded(request.url, listOf(fresh)) }
        lib.run("""await webview.load("https://example.org/third");""")
        lib.storeWrites.await()
        assertEquals(listOf(fresh), lib.prefs.prefValue(webViewCookiesPref(EXT)))
    }

    @Test fun aRequestThatRunsDuringAClearDoesNotRenewTheOldSession() = runBlocking<Unit> {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val sent = mutableListOf<String?>()
        val lib = graph(
            HttpFetcher { request ->
                sent += request.headers["Cookie"]
                if (request.url.endsWith("/first")) {
                    started.complete(Unit)
                    finish.await()
                }
                HttpResponse(request.url, 200, mapOf("set-cookie" to "renewed=1; Path=/"), "ok")
            },
        )
        lib.prefs.set(webViewCookiesPref(EXT), listOf(WebViewCookie("sid", "old", "example.org")))
        val call = async { lib.run("""await http.get("https://example.org/first"); await http.get("https://example.org/second");""") }
        withTimeout(WAIT) { started.await() }
        withTimeout(WAIT) { lib.extensions.clearWebViewSession(EXT) }
        finish.complete(Unit)
        withTimeout(WAIT) { call.await() }
        lib.storeWrites.await()
        assertEquals(listOf<String?>("sid=old", "renewed=1"), sent)
        assertEquals(emptyList(), lib.prefs.prefValue(webViewCookiesPref(EXT)))
    }

    /** Runs a hidden page that ends with the old cookies, and [during] while it is open. */
    private suspend fun TestGraph.duringALoad(during: suspend CoroutineScope.() -> Unit) = coroutineScope {
        prefs.set(webViewCookiesPref(EXT), listOf(OLD))
        prefs.set(webViewUserAgentPref(EXT), "Old/1")
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        fake.onLoadHeadless = { _, _, request, cookies, _ ->
            started.complete(Unit)
            finish.await()
            loaded(request.url, cookies)
        }
        val call = async { run("""await webview.load("https://example.org/a");""") }
        withTimeout(WAIT) { started.await() }
        during()
        finish.complete(Unit)
        withTimeout(WAIT) { call.await() }
        storeWrites.await()
    }

    private suspend fun TestGraph.assertNoSession() {
        assertEquals(emptyList(), prefs.prefValue(webViewCookiesPref(EXT)))
        assertNull(prefs.prefValue(webViewUserAgentPref(EXT)))
    }

    // why: the page that asks runs the clear in its own scope, so leaving it cancels the caller
    @Test fun aClearGoesOnAfterItsPageIsLeft() = runBlocking<Unit> {
        val lib = graph()
        lib.duringALoad {
            val page = launch { lib.extensions.clearWebViewSession(EXT) }
            withTimeout(WAIT) { lib.prefs.pref(webViewUserAgentPref(EXT)).first { it == null } }
            lib.assertNoSession()
            page.cancelAndJoin()
            assertTrue(fake.clearedIds.isEmpty())
        }
        // The clear waits for the lock from before, so it has run once this has it.
        withTimeout(WAIT) { lib.get<Pacers>().extensionLock(EXT).withLock { } }
        assertEquals(listOf(EXT), fake.clearedIds)
        lib.assertNoSession()
    }

    @Test fun aLoadThatEndsAfterTheUninstallSavesNoSession() = runBlocking<Unit> {
        val lib = graph()
        lib.duringALoad { lib.extensions.uninstall(EXT) }
        lib.assertNoSession()
    }

    @Test fun aLoadThatEndsAfterItsRepoIsRemovedSavesNoSession() = runBlocking<Unit> {
        val lib = graph()
        lib.duringALoad { lib.extensions.removeRepo(LOCAL_REPO) }
        lib.assertNoSession()
    }

    @Test fun aWindowThatClosesAfterAClearOrAnUninstallSavesNoSession() = runBlocking<Unit> {
        val lib = graph()
        for (drop in listOf<suspend () -> Unit>({ lib.extensions.clearWebViewSession(EXT) }, { lib.extensions.uninstall(EXT) })) {
            lib.prefs.set(webViewUserAgentPref(EXT), "Old/1")
            val opened = CompletableDeferred<Unit>()
            val close = CompletableDeferred<Unit>()
            fake.onOpenInteractive = { _, _, _, _, _, _ ->
                opened.complete(Unit)
                close.await()
                WebViewSessionSnapshot(listOf(OLD), "Old/1")
            }
            val window = async { lib.extensions.openInteractiveWebView(EXT) }
            withTimeout(WAIT) { opened.await() }
            val dropping = async { drop() }
            withTimeout(WAIT) { lib.prefs.pref(webViewUserAgentPref(EXT)).first { it == null } }
            close.complete(Unit)
            withTimeout(WAIT) {
                window.await()
                dropping.await()
            }
            lib.assertNoSession()
        }
    }

    @Test fun theStartShowsUntilEveryDayKeptWasCountedWhole() {
        val began = LocalDate(2026, 5, 18)
        val usage = ExtensionUsage(noon(0), emptyMap())
        assertEquals(began, usage.countedSince(noon(0)))
        assertEquals(began, usage.countedSince(noon(USAGE_DAYS - 1)))
        assertEquals(null, usage.countedSince(noon(USAGE_DAYS)))
    }

    @Test fun aCountThatHasNotStartedStartsToday() {
        assertEquals(LocalDate(2026, 5, 20), ExtensionUsage(null, emptyMap()).countedSince(noon(2)))
    }
}
