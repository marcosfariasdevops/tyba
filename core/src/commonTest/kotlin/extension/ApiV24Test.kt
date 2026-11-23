package io.gitlab.marcosfariasdev.tyba.core.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.EpisodeRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Season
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
        requireLoadable(manifest(minApi = "1.24.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.25.0")) }
    }

    private val code = """
    const ep = (s, n) => ({ id: "e" + s + "-" + n, type: "video", title: "Ep " + n, url: "https://example.org/e",
      episode: { seriesId: "show", seriesTitle: "Show", seasonId: "s" + s, season: s, number: n } });
    globalThis.extension = {
      series: (id) => ({ id, title: "Show", url: "https://example.org/show", genres: ["Drama"], year: 2024, ongoing: false,
        seasons: [{ id: "s1", title: "Season 1", number: 1, episodeCount: 2 }, { id: "sp", title: "Specials" }] }),
      season: (seriesId, seasonId, cursor) => cursor === "p2" ? { items: [ep(1, 2)] } : { items: [ep(1, 1), ep(1, 1.5)], nextCursor: "p2" },
      feed: () => ({ items: [
        { id: "show", type: "video", kind: "series", title: "Show", url: "https://example.org/show" },
        { id: "x", type: "video", kind: "reel", title: "X", url: "https://example.org/x" },
        ep(1, 1),
      ] }),
      resolveUrl: (url) => ({ kind: "series", id: "show" }),
    };
    """

    private suspend fun rt(c: String = code) = ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.24.0"), c), { error("no http") }, MemoryStore())

    @Test fun readsASeriesAndItsSeasons() = runTest {
        rt().use { r ->
            assertTrue(r.hasSeries())
            val s = r.series("show")
            assertEquals(listOf(Season("s1", "Season 1", 1, 2), Season("sp", "Specials")), s.seasons)
            assertEquals(listOf("Drama"), s.genres)
            assertEquals(false, s.ongoing)
        }
    }

    @Test fun pagesASeasonsEpisodes() = runTest {
        rt().use { r ->
            val first = r.season("show", "s1")
            assertEquals("p2", first.nextCursor)
            assertEquals(EpisodeRef("show", "Show", "s1", 1, 1.5), first.items[1].episode)
            assertEquals(listOf("e1-2"), r.season("show", "s1", "p2").items.map { it.id })
        }
    }

    @Test fun itemKindsReadAndAnUnknownOneIsMedia() = runTest {
        rt().use { r ->
            assertEquals(listOf(ItemKind.SERIES, ItemKind.MEDIA, ItemKind.MEDIA), r.feed().items.map { it.kind })
            assertNull(r.feed().items[0].episode)
        }
    }

    @Test fun resolvesASeriesLink() = runTest {
        rt().use { assertEquals(UrlKind.SERIES, it.resolveUrl("https://example.org/show")?.kind) }
    }

    @Test fun anOlderExtensionHasNoSeries() = runTest {
        rt("globalThis.extension = { search: () => ({ items: [] }) };").use { assertFalse(it.hasSeries()) }
    }
}
