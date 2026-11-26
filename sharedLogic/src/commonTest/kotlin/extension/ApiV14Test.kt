package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEndpoint
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentPosition
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV14Test {
    private val all = setOf(Capability.SEARCH, Capability.FEED, Capability.LIVE)
    private fun m(sources: List<SourceSpec> = listOf(SourceSpec("videos", "Videos"), SourceSpec("live", "Live", capabilities = setOf(Capability.LIVE))), minApi: String = "1.14.0", caps: Set<Capability> = all) =
        manifest(minApi = minApi).copy(capabilities = caps, sources = sources)

    // each function returns [arguments.length, last argument]: the source must come last, after the call's own (null) arguments
    private val code = """
    const r = (...a) => ({ n: a.length, last: a[a.length - 1] });
    const page = (...a) => ({ items: [{ id: JSON.stringify(r(...a)), type: "video", title: "t", url: "https://example.org/x" }] });
    const item = { id: "i", type: "video", title: "t", url: "https://example.org/x" };
    globalThis.extension = {
      search: (...a) => page(...a), feed: (...a) => page(...a), feeds: (...a) => [{ id: JSON.stringify(r(...a)), title: "t" }],
      creator: (...a) => ({ id: JSON.stringify(r(...a)), name: "n", url: "https://example.org/c" }),
      uploads: (...a) => page(...a), tabItems: (...a) => page(...a), playlists: (...a) => ({ items: [{ id: JSON.stringify(r(...a)), title: "t", url: "https://example.org/p" }] }),
      playlist: (...a) => page(...a), resolvePlaylist: (...a) => ({ id: JSON.stringify(r(...a)), title: "t", url: "https://example.org/p" }),
      posts: (...a) => ({ items: [{ id: JSON.stringify(r(...a)), url: "https://example.org/p" }] }),
      detail: (...a) => ({ item: { ...item, id: JSON.stringify(r(...a)) }, parts: [{ id: "p1", title: "P1" }], partsKind: "episodes" }),
      streams: (...a) => ({ streams: [{ url: "https://example.org/" + JSON.stringify(r(...a)), kind: "progressive" }] }),
      segments: (...a) => [{ startSeconds: r(...a).n, endSeconds: 9, category: "sponsor" }],
      chat: (...a) => ({ unavailable: JSON.stringify(r(...a)) }),
      chatParse: (...a) => ({ reply: [JSON.stringify(r(...a))] }),
      timedComments: (...a) => ({ comments: [{ id: JSON.stringify(r(...a)), text: "t", atSeconds: 1.5, position: "sideways" }], untilSeconds: 61 }),
    };
    """

    private suspend fun rt(sourceId: String? = null, sources: List<SourceSpec> = m().sources) =
        ExtensionRuntime.load(VerifiedExtension(m(sources), code), { error("no http") }, MemoryStore(), sourceId = sourceId)

    private fun arity(id: String, n: Int, last: String?) =
        assertEquals("""{"n":$n${last?.let { ",\"last\":\"$it\"" } ?: ""}}""", id)

    @Test fun everyCallEndsWithTheSource() = runTest {
        rt("live").use { r ->
            assertEquals("live", r.sourceId)
            arity(r.search("q").items.single().id, 3, "live")
            arity(r.feed().items.single().id, 3, "live")
            arity(r.feeds().single().id, 1, "live")
            arity(r.creator("c").id, 2, "live")
            arity(r.uploads("c").items.single().id, 3, "live")
            arity(r.tabItems("c", CreatorTab.SHORTS).items.single().id, 4, "live")
            arity(r.playlists("c").items.single().id, 3, "live")
            arity(r.playlist("p").items.single().id, 3, "live")
            arity(r.resolvePlaylist("u")!!.id, 2, "live")
            arity(r.posts("c").items.single().id, 3, "live")
            arity(r.detail("d").item.id, 2, "live")
            arity(r.streams("s").streams.single().url.substringAfterLast('/'), 2, "live")
            assertEquals(4.0, r.segments("youtube", "i", "u").single().startSeconds)
            arity(r.chat("c").unavailable!!, 2, "live")
            arity(r.chatParse(listOf("f")).reply.single(), 2, "live")
            arity(r.timedComments("t", 0.0).comments.single().id, 3, "live")
        }
    }

    @Test fun sourceResolution() = runTest {
        rt().use { assertEquals("videos", it.sourceId) } // default: the first declared
        assertFailsWith<ExtensionRejected> { rt("nope") }
        rt("videos", sources = emptyList()).use { r ->
            assertNull(r.sourceId) // without sources a passed id is ignored and nothing is appended
            assertEquals(1, r.feeds().size)
            arity(r.feeds().single().id, 0, null)
        }
    }

    @Test fun newTypesDecode() = runTest {
        rt("live").use { r ->
            val d: Detail = r.detail("d")
            assertEquals(PartsKind.EPISODES, d.parts.let { d.partsKind })
            val c = r.timedComments("t", 0.0)
            assertEquals(CommentPosition.SCROLL, c.comments.single().position) // unknown reads as SCROLL
            assertEquals(61.0, c.untilSeconds)
        }
        val j = Json { ignoreUnknownKeys = true }
        assertEquals(PartsKind.PARTS, j.decodeFromString<Detail>("""{"item":{"id":"i","type":"video","title":"t","url":"u"},"partsKind":"future"}""").partsKind)
        assertEquals("bcc", j.decodeFromString<Subtitle>("""{"url":"u","language":"zh","format":"bcc"}""").format)
        assertTrue(j.decodeFromString<ChatEndpoint>("""{"url":"wss://a","binary":true}""").binary)
        assertTrue(j.decodeFromString<Manifest>("""{"id":"a","name":"A","version":"1.0.0","minApi":"1.14.0","domains":[],"capabilities":["timed-comments"],"sources":[{"id":"x","name":"X"}]}""").sources.single().capabilities.isEmpty())
    }

    @Test fun manifestValidation() {
        requireLoadable(m())
        assertFailsWith<ExtensionRejected> { requireLoadable(m(caps = all + Capability.TIMED_COMMENTS, minApi = "1.13.0")) }
        requireLoadable(m(caps = all + Capability.TIMED_COMMENTS))
        assertFailsWith<ExtensionRejected> { requireLoadable(m(sources = listOf(SourceSpec("Bad", "x")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(m(sources = listOf(SourceSpec("1a", "x")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(m(sources = listOf(SourceSpec("a", "x"), SourceSpec("a", "y")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(m(sources = listOf(SourceSpec("a", " ")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(m(sources = listOf(SourceSpec("a", "x", capabilities = setOf(Capability.CHAT))))) }
    }

    @Test fun capabilitiesOfSource() {
        val mf = m()
        assertEquals(setOf(Capability.LIVE), mf.capabilitiesOf("live"))
        assertEquals(all, mf.capabilitiesOf("videos")) // none declared: the manifest's
        assertEquals(all, mf.capabilitiesOf("unknown"))
        assertEquals(all, mf.capabilitiesOf(null))
        assertEquals("videos", mf.defaultSource())
        assertNull(m(sources = emptyList()).defaultSource())
    }
}
