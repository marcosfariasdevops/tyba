package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private val BUNDLE = """
globalThis.extension = {
  async search(query, cursor) {
    const res = await http.get("https://example.org/search?q=" + encodeURIComponent(query));
    const links = html.select(res.body, "a.video");
    store.set("last", query);
    return {
      items: links.map((a) => ({ id: a.attrs["data-id"], type: "video", title: a.text, url: a.attrs.href })),
      nextCursor: cursor == null ? "2" : null,
    };
  },
  async feed() {
    await http.get("https://evil.com/");
    return { items: [] };
  },
  async detail() {
    throw new Error("sandbox:" + [typeof require, typeof process, typeof std, typeof os, typeof fetch, typeof XMLHttpRequest].join(","));
  },
};
"""

private val PAGE = """<a class="video" data-id="v1" href="https://example.org/v/1">First</a>
<a class="video" data-id="v2" href="https://example.org/v/2">Second</a>"""

class RuntimeTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private val requests = mutableListOf<String>()
    private val fetcher = HttpFetcher { req ->
        requests += req.url
        HttpResponse(req.url, 200, emptyMap(), PAGE)
    }

    private suspend fun load(store: ExtensionStore = MemoryStore()) = ExtensionRuntime.load(VerifiedExtension(manifest(), BUNDLE), fetcher, store)

    @Test fun searchUsesHttpHtmlAndStore() = runTest {
        val store = MemoryStore()
        load(store).use { rt ->
            val page = rt.search("cats & dogs")
            assertEquals(listOf("v1", "v2"), page.items.map { it.id })
            assertEquals("First", page.items[0].title)
            assertEquals(ContentType.VIDEO, page.items[0].type)
            assertEquals("2", page.nextCursor)
            assertEquals(listOf("https://example.org/search?q=cats%20%26%20dogs"), requests)
            assertEquals("cats & dogs", store.get("last"))
        }
    }

    @Test fun hungCallsTimeOut() = runTest {
        val hang = HttpFetcher { awaitCancellation() }
        val bundle = "globalThis.extension = { async search() { await http.get(\"https://example.org/hang\"); return { items: [] }; }, async feed() { return new Promise(() => {}); } };"
        ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), hang, MemoryStore(), callTimeoutMillis = 200).use { rt ->
            val e = assertFailsWith<ExtensionRejected> { withContext(threads.dispatcher) { withTimeout(5_000) { rt.search("x") } } }
            assertEquals("test.ext.search timed out", e.message)
            assertFails { withContext(threads.dispatcher) { withTimeout(5_000) { rt.feed() } } }
        }
    }

    @Test fun aTimedOutCallLeavesNothingForTheNextOne() = runTest {
        val hang = HttpFetcher { awaitCancellation() }
        val bundle = """
            globalThis.extension = {
              async search() { globalThis.leftover = "first call"; await http.get("https://example.org/hang"); globalThis.leftover = "after await"; return { items: [] }; },
              async feed() { return { items: [], nextCursor: String(globalThis.leftover ?? "clean") }; },
            };
        """.trimIndent()
        ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), hang, MemoryStore(), callTimeoutMillis = 200).use { rt ->
            assertFailsWith<ExtensionRejected> { withContext(threads.dispatcher) { withTimeout(5_000) { rt.search("x") } } }
            val page = withContext(threads.dispatcher) { withTimeout(5_000) { rt.feed() } }
            assertEquals("clean", page.nextCursor)
        }
    }

    @Test fun busyLoopIsInterrupted() = runTest {
        val bundle = "globalThis.extension = { async search() { while (true) {} } };"
        ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), HttpFetcher { awaitCancellation() }, MemoryStore(), callTimeoutMillis = 300).use { rt ->
            val e = assertFailsWith<ExtensionRejected> { withContext(threads.dispatcher) { withTimeout(10_000) { rt.search("x") } } }
            assertEquals("test.ext.search timed out", e.message)
        }
    }

    @Test fun busyLoopAtLoadIsInterrupted() = runTest {
        val bundle = "while (true) {}"
        assertFailsWith<ExtensionRejected> {
            withContext(threads.dispatcher) {
                withTimeout(10_000) { ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), HttpFetcher { awaitCancellation() }, MemoryStore(), callTimeoutMillis = 300) }
            }
        }
    }

    @Test fun offListRequestNeverReachesTheNetwork() = runTest {
        load().use { rt -> assertFails { rt.feed() } }
        assertTrue(requests.isEmpty())
    }

    @Test fun noAmbientCapabilities() = runTest {
        load().use { rt ->
            val e = assertFails { rt.detail("x") }
            assertTrue("undefined,undefined,undefined,undefined,undefined,undefined" in e.message.orEmpty(), e.message)
        }
    }

    @Test fun grantedDomainsAreReachableAndVisible() = runTest {
        val code = """
            globalThis.extension = {
              async search(q) {
                const host = grants.domains[0];
                const r = await http.get("https://" + host + "/api?q=" + q);
                return { items: [{ id: grants.domains.join(","), type: "video", title: r.body, url: r.url }] };
              },
            };
        """
        val ext = VerifiedExtension(manifest(domains = emptyList(), userDomains = true), code)
        ExtensionRuntime.load(ext, fetcher, MemoryStore(), listOf("tube.example.net", "b.example.com")).use { rt ->
            assertEquals("tube.example.net,b.example.com", rt.search("x").items.single().id)
        }
        assertEquals(listOf("https://tube.example.net/api?q=x"), requests)
    }

    @Test fun badStoredGrantsAreSkipped() = runTest {
        val js = """globalThis.extension = { async search() { await http.get("https://x.org/"); return { items: [{ id: "g:" + grants.domains.join(","), type: "video", title: "t", url: "https://example.org/" }] }; } };"""
        for ((m, grant) in listOf(manifest() to "x.org", manifest(userDomains = true) to "bad/host")) {
            ExtensionRuntime.load(VerifiedExtension(m, js), fetcher, MemoryStore(), listOf(grant)).use { rt ->
                assertFails { rt.search("q") }
            }
        }
        val rt = ExtensionRuntime.load(VerifiedExtension(manifest(userDomains = true), js), fetcher, MemoryStore(), listOf("bad/host", "x.org"))
        rt.use { assertEquals("g:x.org", it.search("q").items.single().id) }
    }

    @Test fun missingFunctionIsAnError() = runTest {
        load().use { rt -> assertFails { rt.streams("x") } }
    }
}
