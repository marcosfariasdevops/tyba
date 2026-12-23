package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.RepositoryNavigation
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.yield
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "far.ext"

/** The pages an opening reads of a volume beside the way to the open chapter. */
private const val NEAR = 5

/**
 * The entry after and before one (docs/library.md), over a source whose volumes are long: each page is one request, `volume/page`, and holds two chapters named
 * `volume-number`.
 */
class SectionNeighboursTest {
    private val keys = Keys()
    private val asked = mutableListOf<String>()
    private val lock = Mutex()
    private var down = emptySet<String>()
    private var added = emptySet<String>()
    private var between = emptySet<String>()
    private var gate: CompletableDeferred<Unit>? = null
    private var now = 1_000_000L

    /** A source whose volumes have [pages] pages; [cursor] is the JavaScript for the cursor that page `p` of volume `v` gives, and [items] the one for what it holds. */
    private fun bundle(pages: Map<String, Int>, cursor: String = "p < size[v] ? String(p + 1) : undefined", items: String = "[ch(v, 2 * p - 1), ch(v, 2 * p)]") = """
const size = { ${pages.entries.joinToString { "${it.key}: ${it.value}" }} };
const ch = (v, n) => ({ id: v + "-" + n, type: "comic", title: "Chapter " + n, url: "https://example.org/c" + n,
  entry: { seriesId: "w", seriesTitle: "Work", sectionId: v, section: Number(v.slice(1)), number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Work", url: "https://example.org/w", type: "comic", sections: Object.keys(size).map((v) => ({ id: v, title: v, number: Number(v.slice(1)) })) }; },
  async section(seriesId, v, cursor) {
    const p = cursor ? Number(cursor) : 1;
    const more = (await http.get("https://example.org/" + v + "/" + p)).body;
    const items = $items;
    if (more === "between") items.splice(1, 0, ch(v, 2 * p - 0.5));
    return { items: more === "new" ? [...items, ch(v, 2 * p + 1)] : items, nextCursor: $cursor };
  } };"""

    private suspend fun graph(bundle: String): TestGraph {
        val http = HttpFetcher { request ->
            val page = request.url.removePrefix("https://example.org/")
            lock.withLock { asked += page }
            gate?.await()
            if (page in down) error("offline")
            HttpResponse(
                request.url,
                200,
                emptyMap(),
                if (page in added) {
                    "new"
                } else if (page in between) {
                    "between"
                } else {
                    "old"
                },
            )
        }
        val l = TestGraph(testDatabase(), extensionHttp = http, scope = CoroutineScope(UnconfinedTestDispatcher()), clock = { now })
        val mb = lenientJson.encodeToString(manifest().copy(id = SRC))
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        l.db.extensions().upsertInstalled(
            InstalledExtension(SRC, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
        )
        return l
    }

    private fun check(bundle: String, block: suspend (SeriesRepository, TestGraph) -> Unit) = runBlocking<Unit> {
        val l = graph(bundle)
        try {
            block(l.seriesRepository, l)
        } finally {
            l.scope.cancel()
        }
    }

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Default used in a body
    private fun elsewhere(dispatcher: CoroutineDispatcher = Dispatchers.Default) = CoroutineScope(dispatcher)

    private val long = bundle(mapOf("v1" to 12, "v2" to 8, "v3" to 1))

    private fun ref(id: String) = EntryRef("w", "Work", id.substringBefore('-'), id.substringBefore('-').drop(1).toInt())

    private suspend fun SeriesRepository.next(id: String, further: Boolean = true, skipRead: Boolean = false) = readerNext(SRC, ref(id), id, skipRead, further)?.id
    private suspend fun SeriesRepository.previous(id: String, further: Boolean = true) = readerPrevious(SRC, ref(id), id, further)?.id

    /** The pages asked for since the last call, in order. */
    private fun pages(): List<String> = asked.toList().also { asked.clear() }
    private fun pagesOf(volume: String, pages: IntRange) = pages.map { "$volume/$it" }

    @Test fun aChapterPastTheFirstPagesHasBothNeighbours() = check(long) { series, _ ->
        assertEquals("v1-14" to "v1-16", series.previous("v1-15") to series.next("v1-15"))
        assertEquals("v1-16" to "v1-18", series.previous("v1-17") to series.next("v1-17"), "over the page before it")
        assertEquals("v1-17" to "v1-19", series.previous("v1-18") to series.next("v1-18"), "onto the page after it")
        assertEquals("v1-14" to "v1-16", series.previousEntry(SRC, ref("v1-15"), "v1-15")?.id to series.nextEntry(SRC, ref("v1-15"), "v1-15")?.id)
    }

    @Test fun theVolumesOfAnyLengthFollowOneAnother() = check(long) { series, _ ->
        assertEquals("v2-1", series.next("v1-24"))
        assertEquals("v1-24", series.previous("v2-1"), "the last chapter of a volume of twelve pages, not of its fifth")
        assertEquals("v3-1", series.next("v2-16"))
        assertEquals("v2-16", series.previous("v3-1"))
        assertNull(series.previous("v1-1"))
        assertNull(series.next("v3-2"))
    }

    @Test fun anOpeningWithinTheFirstPagesAsksForThePagesUpToItOnce() = check(long) { series, _ ->
        assertEquals("v1-2" to "v1-4", series.previous("v1-3", further = false) to series.next("v1-3", further = false))
        assertEquals(pagesOf("v1", 1..2), pages())
        assertEquals("v1-3" to "v1-5", series.previous("v1-4", further = false) to series.next("v1-4", further = false))
        assertEquals(pagesOf("v1", 3..3), pages(), "the next chapter's opening asks only for the page it goes on to")
    }

    @Test fun twoLookupsAtOnceAskForAPageOnce() = check(long) { series, _ ->
        val both = elsewhere()
        assertEquals(listOf("v1-14", "v1-16"), listOf(both.async { series.previous("v1-15") }, both.async { series.next("v1-15") }).awaitAll())
        assertEquals(pagesOf("v1", 1..8), pages())
        both.cancel()
    }

    @Test fun anOpeningLeavesTheRestOfALongVolumeBeforeItForLater() = check(long) { series, _ ->
        assertFailsWith<WalkUnfinishedException> { series.previous("v2-1", further = false) }
        assertEquals(pagesOf("v2", 1..1) + pagesOf("v1", 1..NEAR), pages())
        assertEquals("v1-24", series.previous("v2-1"))
        assertEquals(pagesOf("v1", NEAR + 1..12), pages(), "it goes on from the pages there are")
    }

    @Test fun aCursorThatComesBackEndsTheVolume() = check(bundle(mapOf("v1" to 12, "v2" to 1), cursor = """v === "v1" && p === 12 ? "3" : p < size[v] ? String(p + 1) : undefined""")) { series, _ ->
        assertEquals("v1-23" to "v2-1", series.previous("v1-24") to series.next("v1-24"))
        assertEquals("v1-24", series.previous("v2-1"))
        assertTrue(pages().size <= 14, "each page once")
    }

    @Test fun pagesWithNothingNewDoNotGoOnForEver() = check(bundle(mapOf("v1" to 7, "v2" to 1), cursor = """v === "v1" ? String(p + 1) : undefined""", items = """p > size[v] ? [] : [ch(v, 2 * p - 1), ch(v, 2 * p)]""")) { series, _ ->
        assertEquals("v2-1", series.next("v1-14"))
        assertEquals("v1-14", series.previous("v2-1"))
        assertTrue(pages().size <= 7 + 20 + 1, "each page once, and twenty empty ones")
    }

    @Test fun aPageThatFailsIsNotTheEndAndIsAskedForAgain() = check(long) { series, _ ->
        down = setOf("v1/7")
        assertFails { series.next("v1-15") }
        assertFails { series.previous("v1-15") }
        assertEquals(pagesOf("v1", 1..7) + "v1/7", pages())
        down = emptySet()
        assertEquals("v1-14" to "v1-16", series.previous("v1-15") to series.next("v1-15"))
        assertEquals(pagesOf("v1", 7..8), pages(), "only from the page that failed")
        now += 61_000
        down = setOf("v1/9")
        assertFails { series.next("v1-16") }
        down = emptySet()
        pages()
        assertEquals("v1-17", series.next("v1-16"))
        assertEquals(pagesOf("v1", 1..9), pages(), "the cursor of an old page may be what failed")
    }

    @Test fun aChapterListedMeanwhileIsFound() = check(long) { series, _ ->
        assertEquals("v3-1", series.previous("v3-2"))
        assertNull(series.next("v3-2"))
        now += 61_000
        added = setOf("v3/1")
        assertEquals("v3-3", series.next("v3-2"), "the last page is asked for again")
        pages()
        assertEquals("v1-14", series.previous("v1-15"))
        now += 61_000
        added = setOf("v1/12")
        assertEquals("v1-24", series.previous("v1-25"), "a new chapter opened from the feed")
    }

    @Test fun aChapterTheVolumeDoesNotListCostsItsPagesOnce() = check(long) { series, _ ->
        assertNull(series.previous("v2-99"))
        assertNull(series.next("v2-99"))
        assertEquals(pagesOf("v2", 1..8), pages())
    }

    @Test fun aRefreshThatChangesTheVolumeDropsThePagesKept() = check(long) { series, _ ->
        series.next("v1-15")
        series.sectionEntries(SRC, "w", "v1")
        pages()
        assertEquals("v1-16", series.next("v1-15"))
        assertEquals(emptyList(), pages(), "the first page is as it was")
        added = setOf("v1/1")
        series.sectionEntries(SRC, "w", "v1")
        pages()
        assertEquals("v1-16", series.next("v1-15"))
        assertEquals(pagesOf("v1", 2..8), pages())
    }

    /** What Continue offers after [id], finished: the entry's id. */
    private suspend fun TestGraph.continueAfter(id: String): String? {
        finish(id)
        return continued()
    }

    private suspend fun TestGraph.continued(): String? = seriesRepository.seriesContinue(SRC, "w").first()?.item?.itemId

    private suspend fun TestGraph.finish(id: String) = history.markWatched(PlayItem(SRC, id, ContentType.COMIC, id, "https://example.org/$id", entry = ref(id).copy(number = id.substringAfter('-').toDouble())))

    @Test fun continueAsksForFivePagesAndGoesOnFromThemTheNextTime() = check(long) { _, l ->
        assertEquals("v1-21", l.continueAfter("v1-21"), "not the end: the entry read last, whose Next goes on")
        assertEquals(pagesOf("v1", 1..5), pages())
        assertEquals("v1-21", l.continued())
        assertEquals(emptyList(), pages(), "the page opened again")
        now += 61_000
        assertEquals("v1-21", l.continued())
        assertEquals(pagesOf("v1", 6..10), pages())
        now += 61_000
        assertEquals("v1-22", l.continued())
        assertEquals(pagesOf("v1", 11..11), pages())
        assertEquals("v1-22", l.continued())
        assertEquals(emptyList(), pages())
    }

    @Test fun continueFindsWhatAReaderReadMeanwhile() = check(long) { series, l ->
        assertEquals("v1-21", l.continueAfter("v1-21"))
        series.next("v1-21")
        pages()
        assertEquals("v1-22", l.continued())
        assertEquals(emptyList(), pages())
    }

    @Test fun continueCountsThePagesOfEveryVolumeTogether() = check(bundle(mapOf("v1" to 1, "v2" to 12))) { _, l ->
        assertEquals("v2-1", l.continueAfter("v1-2"), "found, though the volume has pages that were not asked for")
        assertEquals(pagesOf("v1", 1..1) + pagesOf("v2", 1..4), pages())
    }

    @Test fun twoContinuesAtOnceAreOneLookup() = check(long) { _, l ->
        l.finish("v1-21")
        val both = elsewhere()
        assertEquals(listOf("v1-21", "v1-21"), List(2) { both.async { l.continued() } }.awaitAll())
        assertEquals(pagesOf("v1", 1..5), pages())
        both.cancel()
    }

    @Test fun anEntryItsVolumeNoLongerListsIsNotLookedForAgain() = check(long) { series, l ->
        assertNull(series.next("v1-99"))
        assertEquals(pagesOf("v1", 1..12), pages())
        now += 61_000
        assertNull(l.continueAfter("v1-99"))
        assertEquals(emptyList(), pages(), "nobody asked")
        assertNull(series.next("v1-99"))
        assertEquals(pagesOf("v1", 12..12), pages(), "a person did: only the page where a new entry shows up")
        now += 31 * 60_000
        assertEquals("v1-99", l.continueAfter("v1-99"))
        assertEquals(pagesOf("v1", 1..5), pages(), "after the reuse window it is looked for once more")
    }

    @Test fun anEntryThatShowsUpIsNoLongerTakenForMissing() = check(long) { series, l ->
        assertNull(series.next("v1-25"))
        now += 61_000
        added = setOf("v1/12")
        assertEquals("v2-1", series.next("v1-25"))
        assertEquals("v2-1", l.continueAfter("v1-25"))
    }

    /** The volume read to its end by a lookup, then a chapter v1-13.5 added on its seventh page. */
    private suspend fun SeriesRepository.readBeforeAChapterCameBetween() {
        next("v1-24")
        now += 61_000
        between = setOf("v1/7")
        pages()
    }

    @Test fun aChapterAddedBetweenOthersIsFoundWhenAPersonAsks() = check(long) { series, _ ->
        series.next("v1-15")
        now += 1_000
        between = setOf("v1/7")
        pages()
        assertEquals("v1-13" to "v1-14", series.previous("v1-13.5") to series.next("v1-13.5"))
        assertEquals(pagesOf("v1", 9..12) + pagesOf("v1", 1..7), pages(), "the pages kept do not list it, so they are read once more")
    }

    @Test fun thePlayerFindsAnEntryAddedBetweenOthers() = check(long) { series, l ->
        series.readBeforeAChapterCameBetween()
        val player = RepositoryNavigation(l.queueRepository, series)
        val item = PlayItem(SRC, "v1-13.5", ContentType.VIDEO, "Chapter 13.5", "u", entry = ref("v1-13.5"))
        val page = checkNotNull(player.entries(item, ref("v1-13.5")))
        assertEquals(listOf("v1-13", "v1-13.5", "v1-14") to false, page.items.takeLast(3).map { it.id } to page.failed)
        val playing = NowPlaying(item, entryRef = ref("v1-13.5"), entries = page.items, entriesCursor = page.cursor)
        assertEquals("v1-13" to "v1-14", player.previousEntry(playing)?.itemId to player.nextEntry(playing)?.itemId)
    }

    @Test fun aChapterAddedBetweenOthersIsNotKnownToALookupNobodyAskedFor() = check(long) { series, l ->
        series.readBeforeAChapterCameBetween()
        assertEquals(EntriesAhead(emptyList(), complete = false), series.entriesAhead(SRC, ref("v1-13.5"), "v1-13.5", 3))
        assertEquals("v1-13.5", l.continueAfter("v1-13.5"))
        assertEquals(pagesOf("v1", 12..12), pages(), "only the page where a new entry mostly shows up")
        assertEquals("v1-14", series.entryToContinue(SRC, "w")?.itemId, "a press reads them again")
        assertEquals("v1-14", l.continued())
        assertEquals(listOf("v1-14", "v1-15") to true, series.entriesAhead(SRC, ref("v1-13.5"), "v1-13.5", 2).let { a -> a.items.map { it.id } to a.complete })
    }

    @Test fun whatFollowsAnEntryThatIsNotListedIsNotKnown() = check(long) { series, _ ->
        assertNull(series.next("v1-99"))
        assertEquals(EntriesAhead(emptyList(), complete = false), series.entriesAhead(SRC, ref("v1-99"), "v1-99", 3))
        assertEquals(EntriesAhead(emptyList(), complete = false), series.entriesAhead(SRC, EntryRef("w", "Work"), "v1-3", 3), "nor with no volume to look in")
    }

    @Test fun aRefreshAPersonAsksForShowsAChapterAddedBetweenOthers() = check(long) { series, _ ->
        series.readBeforeAChapterCameBetween()
        assertEquals("v1-14", series.next("v1-13"), "as the pages kept have it")
        series.forgetPages(SRC, "other")
        assertEquals("v1-14", series.next("v1-13"))
        series.forgetPages(SRC, "w")
        assertEquals("v1-13.5", series.next("v1-13"))
    }

    @Test fun aSeriesPageThatIsRefreshedShowsAChapterAddedBetweenOthers() = check(long) { series, _ ->
        series.readBeforeAChapterCameBetween()
        coroutineScope {
            val page = series.sections(this, SRC, "w")
            page.show(series.info(SRC, "w").series)
            page.reload()
            page.close()
        }
        assertEquals("v1-13.5", series.next("v1-13"))
    }

    @Test fun aRefreshAPersonAsksForLooksAgainForAnEntryThatWasNotListed() = check(long) { series, _ ->
        assertNull(series.next("v1-13.5"))
        between = setOf("v1/7")
        now += 61_000
        assertNull(series.next("v1-13.5"), "looked for just before")
        series.forgetPages(SRC, "w")
        assertEquals("v1-14", series.next("v1-13.5"))
    }

    @Test fun aPressOnContinueGoesAsFarAsItTakes() = check(long) { series, l ->
        l.finish("v1-21")
        val offered = checkNotNull(series.seriesContinue(SRC, "w").first())
        assertEquals("v1-21" to false, offered.item.itemId to offered.known)
        assertEquals("v1-22", series.entryToContinue(SRC, "w")?.itemId)
        assertEquals(pagesOf("v1", 1..11), pages(), "each page once")
        assertEquals("v1-22" to true, checkNotNull(series.seriesContinue(SRC, "w").first()).let { it.item.itemId to it.known })
    }

    @Test fun aPressOnContinueSaysWhenItCannotTell() = check(long) { series, l ->
        assertNull(series.entryToContinue(SRC, "w"), "nothing was read")
        l.finish("v3-2")
        assertNull(series.entryToContinue(SRC, "w"), "the very last one")
        now += 1
        l.finish("v1-21")
        down = setOf("v1/8")
        assertFails { series.entryToContinue(SRC, "w") }
    }

    @Test fun aPageOpenedAgainAndAgainStillGetsToTheNextEntry() = check(long) { _, l ->
        assertEquals("v1-21", l.continueAfter("v1-21"))
        repeat(4) {
            now += 31_000
            l.continued()
        }
        assertEquals("v1-22", l.continued())
        assertEquals(pagesOf("v1", 1..11), pages(), "a look that asks for nothing does not put off the next one")
    }

    @Test fun withPagesNeverReusedContinueLooksAtTheSameFiveAgain() = check(long) { series, l ->
        l.prefs.set(ReusePagesPref, ReusePages.OFF)
        repeat(2) {
            assertEquals("v1-21", l.continueAfter("v1-21"))
            assertEquals(pagesOf("v1", 1..5), pages())
            now += 61_000
        }
        assertEquals("v1-22", series.entryToContinue(SRC, "w")?.itemId)
    }

    @Test fun downloadAheadWalksOnceForAllItsChapters() = check(long) { series, l ->
        l.prefs.set(ReusePagesPref, ReusePages.OFF)
        val ahead = series.entriesAhead(SRC, ref("v1-3"), "v1-3", 5)
        assertEquals((4..8).map { "v1-$it" } to true, ahead.items.map { it.id } to ahead.complete)
        assertEquals(pagesOf("v1", 1..4), pages())
    }

    @Test fun downloadAheadStopsShortAndSaysSo() = check(long) { series, l ->
        l.finish("v1-6")
        val ahead = series.entriesAhead(SRC, ref("v1-5"), "v1-5", 20, skipRead = true)
        assertEquals((7..10).map { "v1-$it" } to false, ahead.items.map { it.id } to ahead.complete)
        assertEquals(pagesOf("v1", 1..5), pages())
        now += 61_000
        assertEquals((7..20).map { "v1-$it" }, series.entriesAhead(SRC, ref("v1-5"), "v1-5", 20, skipRead = true).items.map { it.id })
        assertEquals(pagesOf("v1", 6..10), pages())
    }

    @Test fun aLookupNobodyAskedForLeavesThePagesKeptWhenItFails() = check(long) { series, l ->
        series.next("v1-3")
        now += 61_000
        pages()
        down = setOf("v1/3")
        assertNull(l.continueAfter("v1-4"))
        down = emptySet()
        pages()
        assertEquals("v1-5", series.next("v1-4"))
        assertEquals(pagesOf("v1", 3..3), pages())
    }

    @Test fun pagesAreReusedAsLongAsTheSettingSays() = check(long) { series, l ->
        series.next("v1-15")
        now += 31 * 60_000
        pages()
        series.next("v1-15")
        assertEquals(pagesOf("v1", 1..8), pages())
        l.prefs.set(ReusePagesPref, ReusePages.OFF)
        series.next("v1-15")
        assertEquals(pagesOf("v1", 1..8), pages(), "never means always ask the source")
    }

    @Test fun aLookupLeftAsksForNothingMore() = check(long) { series, _ ->
        val held = CompletableDeferred<Unit>().also { gate = it }
        val lookup = elsewhere().launch {
            series.next("v1-15")
            awaitCancellation()
        }
        while (lock.withLock { asked.isEmpty() }) yield()
        lookup.cancelAndJoin()
        held.complete(Unit)
        assertEquals(pagesOf("v1", 1..1), pages())
    }

    @Test fun finishedChaptersArePassedOverHoweverMany() = check(bundle(mapOf("v1" to 120))) { series, l ->
        for (n in 2..210) l.history.markWatched(PlayItem(SRC, "v1-$n", ContentType.COMIC, "Chapter $n", "https://example.org/c$n", entry = ref("v1-$n").copy(number = n.toDouble())))
        assertFailsWith<WalkUnfinishedException> { series.next("v1-1", further = false, skipRead = true) }
        assertEquals("v1-211", series.next("v1-1", skipRead = true))
        assertEquals(pagesOf("v1", 1..106), pages(), "each page once")
    }

    @Test fun aWalkGoesOnFromThePagesItIsGiven() = check(long) { series, _ ->
        val walk = series.walk(SRC, ref("v1-1"), listOf(Item("v1-1", ContentType.COMIC, "Chapter 1", "u")), "2")
        assertEquals(listOf("v1-1", "v1-3", "v1-4"), walk.more().items.map { it.id })
    }
}
