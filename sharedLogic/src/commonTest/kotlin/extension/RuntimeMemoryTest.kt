package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import com.dokar.quickjs.QuickJsException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private val PAGE_BUNDLE = """
globalThis.extension = {
  async uploads(id) {
    const res = await http.get("https://example.org/c/" + id);
    return { items: [{ id: id + ":" + res.body.length, type: "video", title: "t", url: "https://example.org/v/" + id }], nextCursor: null };
  },
  async search() {
    const parts = [];
    for (let i = 0; i < 1e8; i++) parts.push("item " + i);
    return { items: [], nextCursor: null };
  },
  async detail() {
    const deeper = (n) => deeper(n + 1) + 1;
    return deeper(0);
  },
};
"""

class RuntimeMemoryTest {
    private val page = "x".repeat(1_000_000)
    private val fetcher = HttpFetcher { req -> HttpResponse(req.url, 200, emptyMap(), page) }

    private suspend fun load() = ExtensionRuntime.load(VerifiedExtension(manifest(), PAGE_BUNDLE), fetcher, MemoryStore())

    @Test fun oneRuntimeFetchesTwoHundredMegabytePages() = runTest {
        load().use { rt ->
            repeat(200) { i -> assertEquals("c$i:${page.length}", rt.uploads("c$i").items.single().id) }
        }
    }

    @Test fun aCallOverTheMemoryLimitSaysSoAndTheRuntimeGoesOn() = runTest {
        load().use { rt ->
            val e = assertFailsWith<ExtensionRejected> { rt.search("q") }
            assertEquals("test.ext.search ran out of memory", e.message)
            assertEquals("c:${page.length}", rt.uploads("c").items.single().id)
        }
    }

    @Test fun endlessRecursionFailsTheCallAndTheRuntimeGoesOn() = runTest {
        load().use { rt ->
            val e = assertFailsWith<QuickJsException> { rt.detail("d") }
            assertContains(e.message.orEmpty(), "stack overflow")
            assertEquals("c:${page.length}", rt.uploads("c").items.single().id)
        }
    }

    @Test fun aBundleThatReplacesInternalErrorStillFailsWithItsOwnMessage() = runTest {
        val bundle = """
            globalThis.InternalError = 1;
            globalThis.extension = { async search() { throw new Error("no such page"); } };
        """
        ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), fetcher, MemoryStore()).use { rt ->
            val e = assertFailsWith<QuickJsException> { rt.search("q") }
            assertContains(e.message.orEmpty(), "no such page")
        }
    }
}
