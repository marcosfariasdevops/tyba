package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApiV30Test {
    @Test fun minApi() {
        assertEquals("1.31.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.30.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.32.0")) }
    }

    private val code = """
    globalThis.extension = {
      series: (id) => ({ id, title: "M", url: "u", genres: ["Action"], tags: [{ id: "t-action", name: "Action" }, { id: "t-isekai", name: "Isekai" }] }),
      tagged: (tagId, cursor) => cursor ? { items: [{ id: tagId + "-2", type: "comic", title: "Two", url: "u", kind: "series" }] }
        : { items: [{ id: tagId + "-1", type: "comic", title: "One", url: "u", kind: "series" }], nextCursor: "p2" }
    };
    """

    private suspend fun rt(c: String = code) =
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.30.0"), c), { error("no http") }, MemoryStore())

    @Test fun aSeriesTagsAreReadAndTaggedPagesThroughTheWorks() = runTest {
        rt().use { r ->
            assertEquals(listOf(Tag("t-action", "Action"), Tag("t-isekai", "Isekai")), r.series("m").tags)
            assertTrue(r.hasTagged())
            val first = r.tagged("t-isekai")
            assertEquals(listOf("t-isekai-1"), first.items.map { it.id })
            assertEquals("p2", first.nextCursor)
            assertEquals(listOf("t-isekai-2"), r.tagged("t-isekai", first.nextCursor).items.map { it.id })
        }
    }

    @Test fun anOlderExtensionHasNoTagsAndNoTagged() = runTest {
        rt("""globalThis.extension = { series: (id) => ({ id, title: "M", url: "u", genres: ["Action"] }) };""").use { r ->
            assertEquals(emptyList(), r.series("m").tags)
            assertFalse(r.hasTagged())
        }
    }
}
