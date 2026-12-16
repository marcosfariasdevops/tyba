package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkResolution
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkResolver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TrustedLinkDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.storeWrites
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource

// why: each bundle counts its calls in its store, so a test can tell a cached answer from a new lookup
private fun watchBundle(tag: String) = """globalThis.extension = {
  async resolveUrl(url) {
    store.set("calls", String(Number(store.get("calls") ?? "0") + 1));
    const m = /watch\?v=(\w+)(?:&t=(\d+))?/.exec(url);
    if (m) return { kind: "item", id: m[1] + "@$tag", timeSeconds: m[2] ? Number(m[2]) : null };
    if (url.includes("/private/")) throw new Error("video is private");
    return null;
  } };"""

private const val CHANNEL_BUNDLE = """globalThis.extension = {
  async resolveUrl(url) {
    const m = /other\.test\/c\/(\w+)/.exec(url);
    if (m) return { kind: "creator", id: m[1] };
    if (url.includes("other.test/clip/")) return { kind: "clip", id: "x" };
    return null;
  } };"""

private const val SLOW_BUNDLE = """globalThis.extension = {
  async resolveUrl(url) { await http.get("https://example.org/slow"); return { kind: "item", id: "late" }; } };"""

// why: detail names the item after the id it was asked for; resolvePlaylist answers with the id after "list=", has none without it and fails on "private"
private const val DETAIL_BUNDLE = """globalThis.extension = {
  async detail(id) {
    if (id === "boom") throw new Error("detail down");
    return { item: { id: id, type: "video", title: "T-" + id, url: "https://example.org/" + id } };
  },
  async resolvePlaylist(url) {
    if (url.includes("private")) throw new Error("playlist is private");
    const m = /list=(\w+)/.exec(url);
    return m ? { id: m[1], title: "P", url: url } : null;
  } };"""

private const val OLD_BUNDLE = """globalThis.extension = { async search(q) { return { items: [] }; } };"""

class LinkResolverTest {
    private suspend fun graph(fetcher: HttpFetcher = HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") }, vararg exts: Triple<String, String?, String>): TestGraph {
        val l = testGraph(extensionHttp = fetcher)
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        exts.forEachIndexed { i, (id, space, code) ->
            val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.DETAIL), audience = Audience.GENERAL, idSpace = space))
            l.db.extensions().upsertInstalled(InstalledExtension(id, repo, id, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray()), installedAtMillis = 10L + i))
        }
        return l
    }

    private val standard = arrayOf(
        Triple("a.old", null, OLD_BUNDLE),
        Triple("yt", "youtube", watchBundle("yt")),
        Triple("ytm", "youtube", watchBundle("ytm")),
        Triple("other", null, CHANNEL_BUNDLE),
    )

    private fun LinkResolution.target() = (this as LinkResolution.Claimed).claim.target

    @Test fun theFirstInstalledClaimWinsWithoutContext() = runTest {
        val r = LinkResolver(graph(exts = standard))
        val c = r.resolve("https://www.youtube.com/watch?v=abc&t=42") as LinkResolution.Claimed
        assertEquals(LinkClaim("yt", null, UrlTarget(UrlKind.ITEM, "abc@yt", 42.0)), c.claim)
        assertEquals(UrlTarget(UrlKind.CREATOR, "me"), r.resolve("https://other.test/c/me").target())
    }

    @Test fun theCurrentItemsIdSpaceWins() = runTest {
        val r = LinkResolver(graph(exts = standard))
        assertEquals("abc@ytm", r.resolve("https://youtube.com/watch?v=abc", LinkContext("ytm")).target().id)
        assertEquals("abc@yt", r.resolve("https://youtube.com/watch?v=abc", LinkContext("yt")).target().id)
        assertEquals("abc@yt", r.resolve("https://youtube.com/watch?v=abc", LinkContext("other")).target().id)
    }

    @Test fun nobodyAndUnknownKindsAreUnclaimed() = runTest {
        val r = LinkResolver(graph(exts = standard))
        assertEquals(LinkResolution.Unclaimed, r.resolve("https://nothing.test/x"))
        assertEquals(LinkResolution.Unclaimed, r.resolve("https://other.test/clip/1"))
    }

    @Test fun aRecognisedFailureIsReported() = runTest {
        val r = LinkResolver(graph(exts = standard))
        val f = r.resolve("https://youtube.com/private/1") as LinkResolution.Failed
        assertEquals("yt", f.source)
        assertTrue("video is private" in f.error)
    }

    @Test fun answersAreCachedForTheSession() = runTest {
        val lib = graph(exts = standard)
        val r = LinkResolver(lib)
        repeat(3) { r.resolve("https://youtube.com/watch?v=abc") }
        // why: store writes are fire-and-forget, so the database lags the bundle's own count
        lib.storeWrites.await()
        assertEquals("1", lib.db.extensions().storeOf("yt").firstOrNull { it.key == "calls" }?.value)
        r.resolve("https://youtube.com/watch?v=abc", LinkContext("ytm"))
        lib.storeWrites.await()
        assertEquals("1", lib.db.extensions().storeOf("ytm").firstOrNull { it.key == "calls" }?.value)
    }

    private fun claim(id: String) = LinkClaim("det", null, UrlTarget(UrlKind.ITEM, id))

    @Test fun anItemClaimLoadsTheSourcesDetail() = runTest {
        val r = LinkResolver(graph(exts = arrayOf(Triple("det", null, DETAIL_BUNDLE))))
        val item = r.item(claim("abc"))
        assertEquals("abc", item.itemId)
        assertEquals("det", item.source)
        assertEquals("T-abc", item.title)
    }

    @Test fun anItemClaimWhoseSourceFailsThrows() = runTest {
        val r = LinkResolver(graph(exts = arrayOf(Triple("det", null, DETAIL_BUNDLE))))
        assertTrue("detail down" in assertFailsWith<Exception> { r.item(claim("boom")) }.message.orEmpty())
    }

    @Test fun aPlaylistIsReturnedWhenItsIdMatchesTheClaim() = runTest {
        val r = LinkResolver(graph(exts = arrayOf(Triple("det", null, DETAIL_BUNDLE))))
        assertEquals("pl1", r.playlist(claim("pl1"), "https://example.org/p?list=pl1")?.id)
    }

    @Test fun aPlaylistNamingAnotherIdIsDropped() = runTest {
        val r = LinkResolver(graph(exts = arrayOf(Triple("det", null, DETAIL_BUNDLE))))
        assertNull(r.playlist(claim("pl1"), "https://example.org/p?list=other"))
    }

    @Test fun aPlaylistTheSourceDoesNotKnowOrFailsOnIsNull() = runTest {
        val r = LinkResolver(graph(exts = arrayOf(Triple("det", null, DETAIL_BUNDLE))))
        assertNull(r.playlist(claim("pl1"), "https://example.org/none"))
        assertNull(r.playlist(claim("pl1"), "https://example.org/private?list=pl1"))
        assertNull(r.playlist(LinkClaim("missing", null, UrlTarget(UrlKind.ITEM, "pl1")), "https://example.org/p?list=pl1"))
    }

    @Test fun aSlowExtensionTimesOutAsUnclaimed() = runTest {
        val hang = HttpFetcher { awaitCancellation() }
        val r = LinkResolver(graph(hang, Triple("slow", null, SLOW_BUNDLE), Triple("yt", "youtube", watchBundle("yt"))), limitMillis = 300)
        val started = TimeSource.Monotonic.markNow()
        assertEquals(LinkResolution.Unclaimed, r.resolve("https://youtube.com/watch?v=abc"))
        assertTrue(started.elapsedNow().inWholeMilliseconds < 5_000)
    }

    @Test fun trustedDomains() = runTest {
        val lib = testGraph()
        assertEquals("example.com", linkDomain("https://www.Example.com:8080/a?b#c"))
        assertEquals("docs.example.com", linkDomain("http://user@docs.example.com/"))
        assertNull(linkDomain("not a url"))
        assertFalse(lib.gatekeeper.isTrustedLink("https://example.com/x"))
        lib.gatekeeper.setLinkDomainTrusted("example.com", true)
        lib.gatekeeper.setLinkDomainTrusted("b.test", true)
        assertTrue(lib.gatekeeper.isTrustedLink("https://www.example.com/x"))
        assertFalse(lib.gatekeeper.isTrustedLink("https://docs.example.com/x"))
        lib.gatekeeper.setLinkDomainTrusted("example.com", false)
        assertEquals(setOf("b.test"), lib.prefs.pref(TrustedLinkDomains).first())
    }
}
