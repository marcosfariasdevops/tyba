package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV17Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.17.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.32.0")) }
    }

    private val code = """
    globalThis.extension = {
      resolveUrl(url, source) {
        let m = /watch\?v=(\w+)(?:&t=(\d+))?/.exec(url);
        if (m) return { kind: "item", id: m[1], timeSeconds: m[2] ? Number(m[2]) : null };
        m = /\/@(\w+)/.exec(url);
        if (m) return { kind: "creator", id: m[1] + (source ? "@" + source : "") };
        if (url.includes("list=")) return { kind: "playlist", id: "PL" };
        if (url.includes("/clip/")) return { kind: "clip", id: "c" };
        if (url.includes("/gone/")) throw new Error("video is private");
        return null;
      },
    };
    """

    private suspend fun rt(c: String = code, sources: List<SourceSpec> = emptyList()) =
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.17.0").copy(sources = sources), c), { error("no http") }, MemoryStore())

    @Test fun resolvesEachKind() = runTest {
        rt().use { r ->
            assertEquals(UrlTarget(UrlKind.ITEM, "abc", 42.0), r.resolveUrl("https://example.org/watch?v=abc&t=42"))
            assertEquals(UrlTarget(UrlKind.ITEM, "abc"), r.resolveUrl("https://example.org/watch?v=abc"))
            assertEquals(UrlTarget(UrlKind.CREATOR, "me"), r.resolveUrl("https://example.org/@me"))
            assertEquals(UrlKind.PLAYLIST, r.resolveUrl("https://example.org/playlist?list=PL")?.kind)
            assertNull(r.resolveUrl("https://elsewhere.test/"))
            assertTrue("video is private" in assertFailsWith<Exception> { r.resolveUrl("https://example.org/gone/1") }.message.orEmpty())
        }
    }

    @Test fun anUnknownKindReadsAsOther() = runTest {
        rt().use { assertEquals(UrlKind.OTHER, it.resolveUrl("https://example.org/clip/1")?.kind) }
    }

    @Test fun theSourceIsTheLastArgument() = runTest {
        rt(sources = listOf(SourceSpec("main", "Main"))).use { assertEquals("me@main", it.resolveUrl("https://example.org/@me")?.id) }
    }

    @Test fun anExtensionWithoutItClaimsNothing() = runTest {
        rt("globalThis.extension = { search: () => ({ items: [] }) };").use { assertNull(it.resolveUrl("https://example.org/watch?v=abc")) }
    }
}
