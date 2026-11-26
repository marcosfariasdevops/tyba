package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV18Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.18.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.32.0")) }
    }

    private val code = """
    globalThis.extension = {
      comments(id, cursor, source) {
        if (id === "gone") throw new Error("comments are turned off");
        if (cursor === "r1") return { items: [{ id: "c1.a", text: "a reply" + (source ? " @" + source : "") }] };
        if (cursor === "p2") return { items: [{ id: "c2", text: "second page" }] };
        return {
          items: [{ id: "c1", text: "first", author: { id: "UC1", name: "@me" }, likes: 12, replies: 1, repliesCursor: "r1", pinned: true, byCreator: true, hearted: true, publishedAtMillis: 1000 }],
          nextCursor: "p2",
        };
      },
    };
    """

    private suspend fun rt(c: String = code, sources: List<SourceSpec> = emptyList()) =
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.18.0").copy(sources = sources), c), { error("no http") }, MemoryStore())

    @Test fun pagesCommentsAndTheirReplies() = runTest {
        rt().use { r ->
            val first = r.comments("v")!!
            assertEquals("p2", first.nextCursor)
            val c = first.items.single()
            assertEquals(listOf("@me", 12L, 1L, "r1", 1000L), listOf(c.author?.name, c.likes, c.replies, c.repliesCursor, c.publishedAtMillis))
            assertTrue(c.pinned && c.byCreator && c.hearted)
            assertEquals("second page", r.comments("v", "p2")!!.items.single().text)
            assertEquals("a reply", r.comments("v", c.repliesCursor)!!.items.single().text)
        }
    }

    @Test fun theSourceIsTheLastArgument() = runTest {
        rt(sources = listOf(SourceSpec("main", "Main"))).use { assertEquals("a reply @main", it.comments("v", "r1")!!.items.single().text) }
    }

    @Test fun aFailureCarriesTheSourcesReason() = runTest {
        rt().use { r -> assertTrue("turned off" in assertFailsWith<Exception> { r.comments("gone") }.message.orEmpty()) }
    }

    @Test fun anExtensionWithoutItHasNone() = runTest {
        rt("globalThis.extension = { search: () => ({ items: [] }) };").use { assertNull(it.comments("v")) }
    }
}
