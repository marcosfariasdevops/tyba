package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemStats
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ApiV29Test {
    @Test fun minApi() {
        assertEquals("1.31.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.29.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.32.0")) }
    }

    private val code = """
    globalThis.extension = { section: () => ({ items: [
      { id: "c1", type: "comic", title: "Chapter 1", url: "u", stats: { views: 1234, likes: 56, comments: 0 } },
      { id: "c2", type: "comic", title: "Chapter 2", url: "u", unavailable: "Official release, not readable here" },
      { id: "c3", type: "comic", title: "Chapter 3", url: "u", unavailable: "" }
    ] }) };
    """

    private suspend fun rt(c: String = code) =
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.29.0"), c), { error("no http") }, MemoryStore())

    @Test fun chapterStatsAndUnavailableReasonsAreRead() = runTest {
        rt().use { r ->
            val (c1, c2, c3) = r.section("s", "sec").items
            assertEquals(ItemStats(views = 1234, likes = 56, comments = 0), c1.stats)
            assertNull(c1.unavailable)
            assertNull(c2.stats)
            assertEquals("Official release, not readable here", c2.unavailable)
            assertEquals("", c3.unavailable, "an empty reason still marks the entry unavailable")
        }
    }

    @Test fun anOlderExtensionHasNeither() = runTest {
        rt("""globalThis.extension = { section: () => ({ items: [{ id: "c1", type: "comic", title: "C", url: "u" }] }) };""").use { r ->
            val c = r.section("s", "sec").items.single()
            assertNull(c.stats)
            assertNull(c.unavailable)
        }
    }
}
