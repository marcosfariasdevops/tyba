package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV24Test {
    @Test fun minApi() {
        requireLoadable(manifest())
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "3.0.0")) }
    }

    private val code = """
    const ep = (s, n) => ({ id: "e" + s + "-" + n, type: "video", title: "Ep " + n, url: "https://example.org/e",
      entry: { seriesId: "show", seriesTitle: "Show", sectionId: "s" + s, section: s, number: n } });
    globalThis.extension = {
      series: (id) => ({ id, title: "Show", url: "https://example.org/show", genres: ["Drama"], year: 2024, ongoing: false,
        sections: [{ id: "s1", title: "Section 1", number: 1, entryCount: 2 }, { id: "sp", title: "Specials" }] }),
      section: (seriesId, sectionId, cursor) => cursor === "p2" ? { items: [ep(1, 2)] } : { items: [ep(1, 1), ep(1, 1.5)], nextCursor: "p2" },
      feed: () => ({ items: [
        { id: "show", type: "video", kind: "series", title: "Show", url: "https://example.org/show" },
        { id: "film", type: "video", kind: "work", title: "Film", url: "https://example.org/film" },
        { id: "x", type: "video", kind: "reel", title: "X", url: "https://example.org/x" },
        ep(1, 1),
      ] }),
      resolveUrl: (url) => ({ kind: "series", id: "show" }),
    };
    """

    private suspend fun rt(c: String = code) = ExtensionRuntime.load(VerifiedExtension(manifest(), c), { error("no http") }, MemoryStore())

    @Test fun readsASeriesAndItsSections() = runTest {
        rt().use { r ->
            assertTrue(r.hasSeries())
            val s = r.series("show")
            assertEquals(listOf(Section("s1", "Section 1", 1, 2), Section("sp", "Specials")), s.sections)
            assertEquals(listOf("Drama"), s.genres)
            assertEquals(false, s.ongoing)
        }
    }

    @Test fun pagesASectionsEntries() = runTest {
        rt().use { r ->
            val first = r.section("show", "s1")
            assertEquals("p2", first.nextCursor)
            assertEquals(EntryRef("show", "Show", "s1", 1, 1.5), first.items[1].entry)
            assertEquals(listOf("e1-2"), r.section("show", "s1", "p2").items.map { it.id })
        }
    }

    @Test fun itemKindsReadAndAnUnknownOneIsMedia() = runTest {
        rt().use { r ->
            assertEquals(listOf(ItemKind.SERIES, ItemKind.WORK, ItemKind.MEDIA, ItemKind.MEDIA), r.feed().items.map { it.kind })
            assertNull(r.feed().items[0].entry)
        }
    }

    @Test fun resolvesASeriesLink() = runTest {
        rt().use { assertEquals(UrlKind.SERIES, it.resolveUrl("https://example.org/show")?.kind) }
    }

    @Test fun anOlderExtensionHasNoSeries() = runTest {
        rt("globalThis.extension = { search: () => ({ items: [] }) };").use { assertFalse(it.hasSeries()) }
    }
}
