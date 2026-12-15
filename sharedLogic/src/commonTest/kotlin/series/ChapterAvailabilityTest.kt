package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SOURCE = "test.ext"

// why: v1 has an unavailable chapter in the middle and at the end; v2 starts with one, so navigation tests both skips and the section hop
private const val BUNDLE = """
const ch = (s, n, extra = {}) => ({ id: "c" + n, type: "comic", title: "Chapter " + n, url: "u",
  entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: "v" + s, section: s, number: n }, ...extra });
globalThis.extension = {
  series: (id) => ({ id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 }, { id: "v2", title: "Volume 2", number: 2 } ] }),
  section: (seriesId, sectionId) => sectionId === "v1"
    ? { items: [ch(1, 1, { stats: { views: 1200, likes: 34 } }), ch(1, 2, { unavailable: "Removed" }), ch(1, 3, { unavailable: "" }), ch(1, 4)] }
    : { items: [ch(2, 10, { unavailable: "Official release" }), ch(2, 11)] }
};"""

class ChapterAvailabilityTest {
    private val keys = Keys()

    private fun graph(): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "{}") },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            clock = { 1_000_000L },
        )
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
            )
        }
        return l
    }

    private fun ref(section: Int) = EntryRef("cm", "Comic", "v$section", section)

    @Test fun aListedUnavailableChapterKeepsItsPlaceAndItsCounts() = runBlocking<Unit> {
        val l = graph()
        val items = l.seriesRepository.sectionEntries(SOURCE, "cm", "v1").items
        assertEquals(listOf("c1", "c2", "c3", "c4"), items.map { it.id }, "unavailable chapters are listed, not dropped")
        assertEquals(ItemStats(views = 1200, likes = 34), items.first().stats)
        assertEquals("Removed", items[1].unavailable)
        assertEquals("", items[2].unavailable)
        assertNull(items[3].unavailable)
        l.scope.cancel()
    }

    @Test fun nextAndPreviousPassOverUnavailableChaptersAlsoAcrossSections() = runBlocking<Unit> {
        val l = graph()
        assertEquals("c1", l.seriesRepository.previousEntry(SOURCE, ref(1), "c4")!!.id)
        assertEquals("c4", l.seriesRepository.nextEntry(SOURCE, ref(1), "c1")!!.id, "two unavailable chapters in the middle")
        assertEquals("c11", l.seriesRepository.nextEntry(SOURCE, ref(1), "c4")!!.id, "the first entry of the next section is unavailable too")
        assertEquals("c4", l.seriesRepository.previousEntry(SOURCE, ref(2), "c11")!!.id)
        assertNull(l.seriesRepository.nextEntry(SOURCE, ref(2), "c11"), "nothing openable follows")
        l.scope.cancel()
    }

    @Test fun aFollowedSeriesFeedLeavesUnavailableChaptersOut() = runBlocking<Unit> {
        val l = graph()
        val series = l.seriesRepository.info(SOURCE, "cm").series
        l.seriesRepository.followSeries(SOURCE, series, emptySet())
        val stored = l.db.feed().observeByCreator(SOURCE, "cm").first()
        assertEquals(listOf("c11"), stored.map { it.itemId })
        l.scope.cancel()
    }

    @Test fun anUnavailableChapterIsNeverPlayedOrRead() {
        val item = PlayItem(SOURCE, "c2", ContentType.COMIC, "Chapter 2", "u", unavailable = "Removed")
        assertEquals(Opening.Unavailable, Opening.of(item))
        val play = item.copy(unavailable = null)
        assertEquals(Opening.Read, Opening.of(play))
        assertTrue(play.unavailable == null)
    }

    @Test fun itemToPlayItemCarriesStatsAndAvailability() {
        val item = io.gitlab.marcosfariasdev.tyba.extensionapi.Item(
            id = "c2",
            type = ContentType.COMIC,
            title = "Chapter 2",
            url = "u",
            stats = ItemStats(views = 7),
            unavailable = "Removed",
        )
        val play = item.toPlayItem(SOURCE)
        assertEquals(ItemStats(views = 7), play.stats)
        assertEquals("Removed", play.unavailable)
    }
}
