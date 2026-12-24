package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

private const val SRC = "c.ext"

/** A series' shelf (docs/library.md), over fake sources that are JS bundles. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesShelfTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private var db = testDatabase()

    // why: one section that pages its chapters 10 at a time, so the walk must follow every cursor; [failAfter] makes a later page throw
    private fun pagedCode(count: Int, sectionOf: String = "null", failAfter: Boolean = false, type: String = "comic") = """
const sectionOf = (n) => $sectionOf;
const ch = (n) => ({ id: "c" + n, type: "$type", title: "Ch " + n, url: "https://c.test/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "all", section: sectionOf(n), number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "$type", sections: [ { id: "all", title: "All", entryCount: $count } ] }; },
  async section(seriesId, sectionId, cursor) {
    if ($failAfter && cursor) throw new Error("boom");
    const from = cursor ? Number(cursor) : 1;
    const to = Math.min(from + 9, $count);
    const items = [];
    for (let n = from; n <= to; n++) items.push(ch(n));
    return to < $count ? { items, nextCursor: String(to + 1) } : { items };
  } };"""

    private fun sectionsCode(secondTitle: String = "Volume 2") = """
const ch = (v, n) => ({ id: "c" + v + "-" + n, type: "comic", title: "Ch " + v + "-" + n, url: "https://c.test/" + v + "/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v" + v, section: v, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sections: [
    { id: "v1", title: "Volume 1", number: 1, entryCount: 2 },
    { id: "v2", title: "$secondTitle", number: 2, entryCount: 3 } ] }; },
  async section(seriesId, sectionId) { return sectionId === "v1" ? { items: [ch(1, 1), ch(1, 2)] } : { items: [ch(2, 3), ch(2, 4), ch(2, 5)] }; } };"""

    private val pagedSectionsCode = """
const ch = (v, n) => ({ id: "c" + v + "-" + n, type: "comic", title: "Ch " + v + "-" + n, url: "https://c.test/" + v + "/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v" + v, section: v, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sections: [
    { id: "v1", title: "Volume 1", number: 1, entryCount: 4 },
    { id: "v2", title: "Volume 2", number: 2, entryCount: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "v2") return { items: [ch(2, 1)] };
    if (cursor === "v1:2") return { items: [ch(1, 3), ch(1, 4)] };
    return { items: [ch(1, 1), ch(1, 2)], nextCursor: "v1:2" };
  } };"""

    // why: chapter 1 and 2 of v1 come in translations over two pages (c2-en and c2-pt arrive on the second), v2 has one; [single] leaves only v1 so the shelf walks
    private fun translationsCode(single: Boolean = false) = """
const ch = (id, v, n, language) => ({ id, type: "comic", title: id, url: "https://c.test/" + id, language,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v" + v, section: v, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sections: [
    { id: "v1", title: "Volume 1", number: 1, entryCount: 2 }${if (single) {
        ""
    } else {
        """,
    { id: "v2", title: "Volume 2", number: 2, entryCount: 1 }"""
    }} ] }; },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "v2") return { items: [ch("c3-en", 2, 3, "en")] };
    if (cursor) return { items: [ch("c2-en", 1, 2, "en"), ch("c2-pt", 1, 2, "pt-br")] };
    return { items: [ch("c1-ja", 1, 1, "ja"), ch("c1-en", 1, 1, "en"), ch("c2-ja", 1, 2, "ja")], nextCursor: "2" };
  } };"""

    private fun graph(code: String): TestGraph {
        val lib = testGraph(db = db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        return lib
    }

    private fun history(id: String, finished: Boolean, section: String = "all") = runBlocking {
        db.history().upsert(
            HistoryEntry(SRC, id, ContentType.COMIC, id, "https://c.test/$id", lastWatchedAtMillis = 1, finished = finished, entry = EntryRef("m", "Manga", section, null, null)),
        )
    }

    private fun shelf(lib: TestGraph, chosen: String? = null, selectable: Boolean = false, scope: CoroutineScope): SeriesShelf = runBlocking {
        val series: Series = lib.seriesRepository.info(SRC, "m").series
        on(scope) { lib.seriesRepository.shelf(scope, SRC, series, chosen, selectable) }
    }

    private fun run(code: String, body: suspend (TestGraph, CoroutineScope, (String?, Boolean) -> SeriesShelf) -> Unit) = runBlocking {
        db = testDatabase()
        val lib = graph(code)
        val scope = CoroutineScope(threads.dispatcher.limitedParallelism(1) + SupervisorJob())
        try {
            body(lib, scope) { chosen, selectable -> shelf(lib, chosen, selectable, scope) }
        } finally {
            scope.cancel()
            lib.scope.cancel()
        }
    }

    private suspend fun SeriesShelf.until(p: (ShelfState) -> Boolean): ShelfState = withTimeoutOrNull(10_000) { state.first(p) } ?: fail("never got there: ${state.value}")

    // why: the shelf is not thread-safe, so it is made and asked on its own dispatcher, or the page and the walk could both ask first
    private suspend fun <T> on(scope: CoroutineScope, block: suspend () -> T): T = withContext(scope.coroutineContext.minusKey(Job)) { block() }

    private fun ShelfState.volume(id: String) = volumes.first { it.id == id }

    @Test fun aSingleSectionWalksEverything() = run(pagedCode(25)) { _, _, make ->
        val s = make(null, false).until { it.walk == ShelfWalk.DONE }
        assertEquals(listOf(VolumeKind.BLOCK, VolumeKind.BLOCK, VolumeKind.BLOCK), s.volumes.map { it.volume.kind })
        assertEquals(listOf(10, 10, 5), s.volumes.map { it.chapters.size })
        assertEquals((1..25).map { "c$it" }, s.volumes.flatMap { v -> v.chapters.map { it.id } })
    }

    @Test fun aWorksSizeBeatsTheGlobalPref() = run(pagedCode(25)) { lib, _, make ->
        lib.prefs.set(VolumeBlockPref, 10)
        lib.seriesRepository.setGrouping(SRC, "m", 20, false)
        val s = make(null, false).until { it.walk == ShelfWalk.DONE && it.grouping != null }
        assertEquals(listOf(20, 5), s.volumes.map { it.chapters.size })
        assertEquals(10, s.blockSize)
    }

    @Test fun forcingOverSourceSectionsWalksAndBlocks() = run(sectionsCode()) { lib, _, make ->
        val shelf = make(null, false)
        assertEquals(ShelfWalk.NOT_NEEDED, shelf.until { it.open?.chapters?.isNotEmpty() == true }.walk)
        lib.seriesRepository.setGrouping(SRC, "m", 5, true)
        val s = shelf.until { it.walk == ShelfWalk.DONE && it.volumes.all { v -> v.volume.kind == VolumeKind.BLOCK } }
        assertEquals(listOf(5), s.volumes.map { it.chapters.size })
    }

    @Test fun clearingTheGroupingFallsBackToTheGlobalSize() = run(pagedCode(25)) { lib, _, make ->
        lib.prefs.set(VolumeBlockPref, 10)
        lib.seriesRepository.setGrouping(SRC, "m", 20, false)
        val shelf = make(null, false)
        shelf.until { it.walk == ShelfWalk.DONE && it.volumes.size == 2 }
        lib.seriesRepository.clearGrouping(SRC, "m")
        val s = shelf.until { it.volumes.size == 3 }
        assertEquals(listOf(10, 10, 5), s.volumes.map { it.chapters.size })
    }

    @Test fun aVideoSeriesBlocksByTheEpisodePref() = run(pagedCode(60, type = "video")) { lib, _, make ->
        lib.prefs.set(VolumeBlockPref, 10)
        val s = make(null, false).until { it.walk == ShelfWalk.DONE && it.volumes.size == 5 }
        assertEquals(List(5) { 12 }, s.volumes.map { it.chapters.size })
        lib.prefs.set(EpisodeBlockPref, 50)
        val wider = make(null, false).until { it.walk == ShelfWalk.DONE && it.volumes.size == 2 }
        assertEquals(listOf(50, 10), wider.volumes.map { it.chapters.size })
    }

    @Test fun aWorkWithNoChaptersHasNoEntries() = run(pagedCode(0)) { _, _, make ->
        val s = make(null, false).until { it.walk == ShelfWalk.DONE && it.noEntries }
        assertTrue(s.noEntries)
    }

    @Test fun theSourcesGroupsAreKnownWhateverIsShownInTheirPlace() = run(sectionsCode()) { lib, _, make ->
        val shelf = make(null, false)
        assertEquals(SourceGroups(2, null), shelf.until { it.volumes.isNotEmpty() }.sourceGroups)
        lib.seriesRepository.setGrouping(SRC, "m", 5, true)
        assertEquals(SourceGroups(2, null), shelf.until { it.volumes.all { v -> v.volume.kind == VolumeKind.BLOCK } }.sourceGroups)
        lib.seriesRepository.addCustomVolume(SRC, "m", "Mine", 1.0, 2.0)
        assertEquals(SourceGroups(2, null), shelf.until { it.custom.isNotEmpty() && it.walk == ShelfWalk.DONE }.sourceGroups)
    }

    @Test fun aSourceOfOneSectionSetsGroupsOnlyWhenItsEntriesSaySo() {
        run(pagedCode(12, sectionOf = "n <= 6 ? 1 : 2")) { _, _, make ->
            assertEquals(SourceGroups(2, 6), make(null, false).until { it.walk == ShelfWalk.DONE }.sourceGroups)
        }
        run(pagedCode(12)) { _, _, make ->
            val none = make(null, false).until { it.walk == ShelfWalk.DONE }
            assertEquals(null to true, none.sourceGroups to none.groupsKnown)
        }
    }

    // why: a source out of reach says nothing, which is not the same as setting no groups
    @Test fun theGroupsOfASourceOfOneSectionAreUnknownUntilItsWalkEnds() = run(pagedCode(12, sectionOf = "n <= 6 ? 1 : 2")) { lib, scope, _ ->
        val asked = mutableListOf<String?>()
        var down = true
        val shelf = recorded(lib, scope, asked) { down && asked.last() != null }
        val failed = shelf.until { it.walk == ShelfWalk.FAILED }
        assertEquals(null to false, failed.sourceGroups to failed.groupsKnown)
        down = false
        on(scope) { shelf.retryWalk() }
        val done = shelf.until { it.walk == ShelfWalk.DONE }
        assertEquals(SourceGroups(2, 6) to true, done.sourceGroups to done.groupsKnown)
    }

    @Test fun severalSectionsAreTheSourcesGroupsThoughAWalkFails() = run(pagedSectionsCode.replace("if (cursor", "if (cursor) throw new Error('down');\n    if (cursor")) { lib, _, make ->
        lib.seriesRepository.addCustomVolume(SRC, "m", "Mine", 1.0, 2.0)
        val failed = make(null, false).until { it.walk == ShelfWalk.FAILED }
        assertEquals(SourceGroups(2, null) to true, failed.sourceGroups to failed.groupsKnown)
    }

    @Test fun oneBlockIsStillAVolume() = run(pagedCode(8)) { _, _, make ->
        val s = make(null, false).until { it.walk == ShelfWalk.DONE && it.volumes.isNotEmpty() }
        assertEquals(listOf(VolumeKind.BLOCK), s.volumes.map { it.volume.kind })
        assertEquals(false, s.noEntries)
    }

    @Test fun severalSectionsWithoutOwnVolumesAreTheSourcesSectionsAndNeverWalk() = run(sectionsCode()) { _, _, make ->
        val shelf = make(null, false)
        val s = shelf.until { it.open?.chapters?.isNotEmpty() == true }
        assertEquals(ShelfWalk.NOT_NEEDED, s.walk)
        assertEquals(listOf(VolumeTitle.Named("Volume 1"), VolumeTitle.Named("Volume 2")), s.volumes.map { it.title })
        assertEquals(listOf(VolumeKind.SOURCE, VolumeKind.SOURCE), s.volumes.map { it.volume.kind })
        assertEquals(listOf("c1-1", "c1-2"), s.open!!.chapters.map { it.id })
    }

    @Test fun aWalkFailureFallsBackToSourceSections() = run(pagedCode(25, failAfter = true)) { _, _, make ->
        val s = make(null, false).until { it.walk == ShelfWalk.FAILED && it.open?.chapters?.isNotEmpty() == true }
        assertNotNull(s.walkError)
        assertEquals(listOf(VolumeKind.SOURCE), s.volumes.map { it.volume.kind })
        assertEquals((1..10).map { "c$it" }, s.volumes.single().chapters.map { it.id })
    }

    @Test fun anOwnVolumeMadeLaterStartsTheWalk() = run(sectionsCode()) { lib, _, make ->
        val shelf = make(null, false)
        shelf.until { it.open?.chapters?.isNotEmpty() == true }
        lib.seriesRepository.addCustomVolume(SRC, "m", "Mine", 1.0, 2.0)
        val s = shelf.until { it.walk == ShelfWalk.DONE && it.volumes.any { v -> v.volume.kind == VolumeKind.CUSTOM } }
        assertEquals(listOf(VolumeKind.CUSTOM, VolumeKind.LOOSE), s.volumes.map { it.volume.kind })
        assertEquals(listOf(VolumeTitle.Named("Mine"), VolumeTitle.Other()), s.volumes.map { it.title })
    }

    @Test fun resumeOpensTheVolumeHoldingTheContinueItem() {
        run(pagedCode(25)) { _, _, make ->
            history("c14", finished = false)
            val s = make(null, false).until { it.walk == ShelfWalk.DONE && it.open?.id == "block:2" }
            assertEquals("block:2", s.open?.id)
        }
        run(sectionsCode()) { _, _, make ->
            history("c2-3", finished = false, section = "v2")
            assertEquals("v2", make(null, false).until { it.open?.id == "v2" }.open?.id)
        }
    }

    @Test fun theItemToContinueHasItsProgressWhateverVolumeIsOpen() = run(sectionsCode()) { _, _, make ->
        history("c2-3", finished = false, section = "v2")
        val s = make("v1", false).until { "c2-3" in it.progress && it.open?.chapters?.isNotEmpty() == true }
        assertEquals("v1", s.open?.id)
        assertTrue(s.volume("v2").chapters.isEmpty(), "its volume was not asked for")
    }

    @Test fun aChosenVolumeWinsAndIsKept() = run(pagedCode(25)) { _, _, make ->
        val shelf = make("block:3", false)
        assertEquals("block:3", shelf.until { it.walk == ShelfWalk.DONE }.open?.id)
        shelf.open("block:1")
        val s = shelf.until { it.chosen == "block:1" }
        assertEquals("block:1", s.open?.id)
    }

    @Test fun choosingIsIgnoredWhileChaptersAreSelected() = run(pagedCode(25)) { _, _, make ->
        val shelf = make(null, true)
        shelf.until { it.walk == ShelfWalk.DONE }
        shelf.toggle("c1")
        shelf.until { it.selected == listOf("c1") }
        shelf.open("block:2")
        assertEquals("block:1", shelf.until { it.selected == listOf("c1") }.open?.id)
        shelf.clearSelection()
        shelf.until { it.selected.isEmpty() }
        shelf.open("block:2")
        assertEquals("block:2", shelf.until { it.open?.id == "block:2" }.open?.id)

        val plain = make(null, false)
        plain.toggle("c1")
        assertTrue(plain.until { it.walk == ShelfWalk.DONE }.selected.isEmpty())
    }

    @Test fun downloadOfABlockQueuesExactlyItsChapters() {
        run(pagedCode(25)) { _, _, make ->
            val shelf = make(null, false)
            shelf.until { it.walk == ShelfWalk.DONE }
            assertEquals((11..20).map { "c$it" }, shelf.toDownload("block:2").map { it.itemId })
        }
        run(sectionsCode()) { _, _, make ->
            val shelf = make(null, false)
            assertEquals(listOf("c2-3", "c2-4", "c2-5"), shelf.toDownload("v2").map { it.itemId })
        }
    }

    @Test fun titlesOfEveryKind() {
        run(pagedCode(15, sectionOf = "n <= 6 ? 1 : n <= 12 ? 2 : null")) { _, _, make ->
            val s = make(null, false).until { it.walk == ShelfWalk.DONE }
            assertEquals(listOf(VolumeTitle.Numbered(1), VolumeTitle.Numbered(2), VolumeTitle.Other()), s.volumes.map { it.title })
        }
        run(pagedCode(25)) { _, _, make ->
            val s = make(null, false).until { it.walk == ShelfWalk.DONE }
            assertEquals(listOf(VolumeTitle.Numbered(1), VolumeTitle.Numbered(2), VolumeTitle.Numbered(3)), s.volumes.map { it.title })
            assertEquals(chapterRanges((1..10).map { it.toDouble() }), s.volumes.first().numbers)
        }
        run(sectionsCode(secondTitle = "")) { _, _, make ->
            assertEquals(VolumeTitle.Numbered(2), make(null, false).until { it.volumes.size == 2 }.volumes.last().title)
        }
    }

    private fun seasonsCode(vararg sections: String) = """
const ep = (s, n) => ({ id: s + "-" + n, type: "video", title: s + " " + n, url: "https://c.test/" + s + "/" + n,
  entry: { seriesId: "m", seriesTitle: "Show", sectionId: s, section: s === "s1" ? 1 : s === "s2" ? 2 : null, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://c.test/m", type: "video", sections: [ ${sections.joinToString()} ] }; },
  async section(seriesId, sectionId) { return { items: [1, 2, 3, 4].map((n) => ep(sectionId, n)) }; } };"""

    @Test fun aNamelessSectionBesideNumberedOnesIsNotNumberedByItsPlace() {
        run(seasonsCode("""{ id: "sp", title: "" }""", """{ id: "s1", title: "", number: 1 }""")) { _, _, make ->
            assertEquals(listOf(VolumeTitle.Other(), VolumeTitle.Numbered(1)), make(null, false).until { it.volumes.size == 2 }.volumes.map { it.title })
        }
        run(seasonsCode("""{ id: "a", title: "" }""", """{ id: "b", title: "" }""")) { _, _, make ->
            assertEquals(listOf(VolumeTitle.Numbered(1), VolumeTitle.Numbered(2)), make(null, false).until { it.volumes.size == 2 }.volumes.map { it.title }, "nothing is numbered, so the place is")
        }
    }

    @Test fun blocksOfAShowNumberedPerSeasonSayTheirFirstAndLastEntry() = run(seasonsCode("""{ id: "s1", title: "", number: 1 }""", """{ id: "s2", title: "", number: 2 }""")) { lib, _, make ->
        lib.seriesRepository.setGrouping(SRC, "m", 5, true)
        val s = make(null, false).until { it.walk == ShelfWalk.DONE && it.volumes.all { v -> v.volume.kind == VolumeKind.BLOCK } }
        val ends = s.volumes.mapNotNull { it.span }.map { listOf(it.first.section to it.first.number, it.last.section to it.last.number) }
        assertEquals(listOf(listOf(1 to 1.0, 2 to 1.0), listOf(2 to 2.0, 2 to 4.0)), ends)
        assertEquals(listOf(VolumeTitle.Numbered(1), VolumeTitle.Numbered(2)), s.volumes.map { it.title })
        assertEquals(listOf(null, null), s.volumes.map { it.numbers }, "a number alone does not say the season")
    }

    @Test fun namelessSectionsBesideNumberedOnesAreToldApart() = run(seasonsCode("""{ id: "a", title: "" }""", """{ id: "s1", title: "", number: 1 }""", """{ id: "b", title: "" }""")) { _, _, make ->
        assertEquals(listOf(VolumeTitle.Other(1), VolumeTitle.Numbered(1), VolumeTitle.Other(2)), make(null, false).until { it.volumes.size == 3 }.volumes.map { it.title })
    }

    @Test fun aBlockOverSectionsWithoutANumberSaysWhichSection() = run(seasonsCode("""{ id: "a", title: "The Drowned Choir" }""", """{ id: "b", title: "" }""")) { lib, _, make ->
        lib.seriesRepository.setGrouping(SRC, "m", 5, true)
        val s = make(null, false).until { it.walk == ShelfWalk.DONE && it.volumes.all { v -> v.volume.kind == VolumeKind.BLOCK } }
        val sections = s.volumes.mapNotNull { it.span }.map { it.firstIn to it.lastIn }
        assertEquals(listOf<Pair<VolumeTitle?, VolumeTitle?>>(VolumeTitle.Named("The Drowned Choir") to VolumeTitle.Numbered(2), VolumeTitle.Numbered(2) to null), sections)
    }

    @Test fun readsCountFinishedChapters() = run(pagedCode(25)) { _, _, make ->
        history("c1", finished = true)
        history("c2", finished = true)
        history("c3", finished = false)
        val first = make(null, false).until { s -> s.walk == ShelfWalk.DONE && s.volumes.first().finished == 2 }.volume("block:1")
        assertTrue(first.started)
        assertEquals(10, first.count)
    }

    @Test fun translationsOfAChapterAreOneEntryInTheLanguageOrder() = run(translationsCode()) { lib, _, make ->
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        val open = make(null, false).until { s -> s.open?.entries?.firstOrNull()?.shown?.id == "c1-en" }.open
        assertNotNull(open)
        assertEquals(2, open.entries.size)
    }

    @Test fun aLaterPageRetryKeepsLoadedChaptersAndRepeatsTheCursor() = run(pagedSectionsCode) { lib, scope, _ ->
        val calls = mutableListOf<String?>()
        var fail = false
        val repo = object : SeriesRepository by lib.seriesRepository {
            override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> {
                if (sectionId == "v1") calls += cursor
                if (fail && sectionId == "v1" && cursor != null) {
                    fail = false
                    throw IllegalStateException("down")
                }
                return lib.seriesRepository.sectionEntries(source, seriesId, sectionId, cursor, series)
            }
        }
        val series = lib.seriesRepository.info(SRC, "m").series
        val shelf = SeriesShelf(scope, repo, lib.prefs, SRC, series, null, false)
        val first = shelf.until { it.open?.chapters?.map { c -> c.id } == listOf("c1-1", "c1-2") }
        assertEquals(listOf<String?>(null), calls)
        assertEquals("v1", first.open?.id)
        fail = true
        shelf.more("v1")
        val failed = shelf.until { it.open?.error != null }
        assertEquals(listOf("c1-1", "c1-2"), failed.open!!.chapters.map { it.id })
        assertEquals("down", failed.open.error)
        assertEquals(listOf<String?>(null, "v1:2"), calls)
        shelf.retry("v1")
        val done = shelf.until { st ->
            st.open?.chapters?.lastOrNull()?.id == "c1-4" ||
                (calls.size == 3 && calls.last() == null && st.open?.error == null)
        }
        assertEquals(listOf("c1-1", "c1-2", "c1-3", "c1-4"), done.open!!.chapters.map { it.id })
        assertEquals(listOf<String?>(null, "v1:2", "v1:2"), calls)
    }

    @Test fun aLaterPageJoinsTheEntryAlreadyShown() = run(translationsCode()) { lib, _, make ->
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        val s = make(null, false)
        s.until { it.open?.entries?.size == 2 }
        s.more("v1")
        val open = s.until { st -> st.open?.entries?.getOrNull(1)?.translations?.size == 3 }.open
        assertNotNull(open)
        assertEquals(2, open.entries.size)
        assertEquals(listOf("c2-pt", "c2-en", "c2-ja"), open.entries[1].itemIds)
        assertEquals("c2-pt", open.entries[1].shown.id)
    }

    @Test fun togglingAnEntrySelectsEveryTranslation() = run(translationsCode()) { lib, _, make ->
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        val s = make(null, true)
        s.until { it.open?.entries?.size == 2 }
        s.more("v1")
        val entry2 = s.until { st -> st.open?.entries?.getOrNull(1)?.translations?.size == 3 }.open!!.entries[1]
        s.toggle(entry2)
        val picked = s.until { it.selected.size == 3 }
        assertEquals(entry2.itemIds.toSet(), picked.selected.toSet())
        assertEquals(1, picked.selectedEntries)
        s.toggle(entry2)
        assertEquals(emptyList(), s.until { it.selected.isEmpty() }.selected)
    }

    @Test fun changingTheOrderReordersTheRows() = run(translationsCode()) { lib, _, make ->
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        val s = make(null, false)
        s.until { it.open?.entries?.firstOrNull()?.shown?.id == "c1-en" }
        lib.prefs.set(ReadingLanguagesPref, "ja,en,pt")
        s.until { it.open?.entries?.firstOrNull()?.shown?.id == "c1-ja" }
    }

    @Test fun countAndReadsArePerEntry() = run(translationsCode(single = true)) { lib, _, make ->
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        history("c1-en", true, "v1")
        val v = make(null, false).until { st -> st.walk == ShelfWalk.DONE && st.volumes.firstOrNull()?.let { it.finished == 1 && it.count == 2 } == true }.volumes.first()
        assertEquals(2, v.count)
        assertEquals(1, v.finished)
    }

    @Test fun readStartsWithTheFirstLanguage() = run(translationsCode()) { lib, _, make ->
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        val s = make(null, false).until { it.first?.id == "c1-en" }
        assertEquals("c1-en", s.first?.id)
    }

    /** [lib]'s repository, telling [asked] each page it is asked for and failing while [down] says so. */
    private fun recording(lib: TestGraph, asked: MutableList<String?>, down: () -> Boolean = { false }) = object : SeriesRepository by lib.seriesRepository {
        override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> {
            asked += cursor
            if (down()) throw IllegalStateException("down")
            return lib.seriesRepository.sectionEntries(source, seriesId, sectionId, cursor, series)
        }

        override suspend fun allChapters(source: String, series: Series): List<Item> {
            asked += "all"
            return lib.seriesRepository.allChapters(source, series)
        }
    }

    private suspend fun recorded(lib: TestGraph, scope: CoroutineScope, asked: MutableList<String?>, down: () -> Boolean = { false }): SeriesShelf {
        val series = lib.seriesRepository.info(SRC, "m").series
        return on(scope) { SeriesShelf(scope, recording(lib, asked, down), lib.prefs, SRC, series, null, false) }
    }

    @Test fun aSectionThatFitsOnePageIsAskedForOnce() = run(pagedCode(8)) { lib, scope, _ ->
        val asked = mutableListOf<String?>()
        val shelf = recorded(lib, scope, asked)
        assertEquals(8, shelf.until { it.walk == ShelfWalk.DONE }.total)
        assertEquals(listOf<String?>(null), asked)
    }

    @Test fun theWalkOfOneSectionGoesOnFromItsFirstPage() = run(pagedCode(25)) { lib, scope, _ ->
        val asked = mutableListOf<String?>()
        val shelf = recorded(lib, scope, asked)
        assertEquals(25, shelf.until { it.walk == ShelfWalk.DONE }.total)
        assertEquals(listOf(null, "11", "21"), asked)
    }

    @Test fun aFailedFirstPageIsAskedForOnceMoreByTheRetry() = run(pagedCode(8)) { lib, scope, _ ->
        val asked = mutableListOf<String?>()
        var down = true
        val shelf = recorded(lib, scope, asked) { down }
        val failed = shelf.until { it.walk == ShelfWalk.FAILED }
        assertEquals("down", failed.walkError)
        assertEquals(null, failed.first)
        assertEquals(listOf<String?>(null), asked)
        down = false
        on(scope) { shelf.retryAll("all") }
        assertEquals(8, shelf.until { it.walk == ShelfWalk.DONE }.total)
        assertEquals(listOf<String?>(null, null), asked)
    }

    @Test fun aPageThatFailsKeepsThoseBeforeItAndTheRetryGoesOnFromThere() = run(pagedCode(35)) { lib, scope, _ ->
        val asked = mutableListOf<String?>()
        var down = true
        val shelf = recorded(lib, scope, asked) { down && asked.last() == "21" }
        val failed = shelf.until { it.walk == ShelfWalk.FAILED }
        assertEquals("down", failed.walkError)
        assertEquals((1..20).map { "c$it" }, failed.open?.chapters?.map { it.id })
        assertEquals(true, failed.open?.more)
        assertEquals(listOf(null, "11", "21"), asked)
        down = false
        on(scope) { shelf.retryWalk() }
        assertEquals((1..35).map { "c$it" }, shelf.until { it.walk == ShelfWalk.DONE }.volumes.flatMap { v -> v.chapters.map { it.id } })
        assertEquals(listOf(null, "11", "21", "21", "31"), asked)
    }

    @Test fun restLoadsEveryPageAVolumeHasLeft() = run(pagedSectionsCode) { _, _, make ->
        val shelf = make(null, false)
        assertEquals(true, shelf.until { it.open?.chapters?.size == 2 }.open?.more)
        shelf.rest("v1")
        val open = assertNotNull(shelf.until { it.open?.complete == true }.open)
        assertEquals(listOf("c1-1", "c1-2", "c1-3", "c1-4"), open.chapters.map { it.id })
        assertEquals(false, open.more)
    }

    @Test fun loadAllSaysWhileItRunsAndStopsAtItsLimit() = run(pagedSectionsCode) { lib, scope, _ ->
        val held = CompletableDeferred<Unit>()
        var asked = 0
        val endless = object : SeriesRepository by lib.seriesRepository {
            override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> {
                if (cursor == null) return lib.seriesRepository.sectionEntries(source, seriesId, sectionId, null, series)
                held.await()
                asked++
                return Page(listOf(Item("x$asked", ContentType.COMIC, "More", "https://c.test/x$asked", entry = EntryRef("m", "Manga", "v1", 1, 100.0 + asked))), "next$asked")
            }
        }
        val series = lib.seriesRepository.info(SRC, "m").series
        val shelf = on(scope) { SeriesShelf(scope, endless, lib.prefs, SRC, series, null, false) }
        shelf.until { it.open?.chapters?.size == 2 }
        on(scope) { shelf.rest("v1", 3) }
        assertEquals(true, shelf.until { it.open?.loadingRest == true }.open?.more)
        held.complete(Unit)
        val open = assertNotNull(shelf.until { it.open?.loadingRest == false && it.open.chapters.size == 5 }.open)
        assertEquals(3, asked)
        assertEquals(true, open.more)
    }

    @Test fun chaptersPickedDuringTheWalkStayPickedOnceTheVolumesAreKnown() = run(pagedCode(25)) { lib, scope, _ ->
        history("c14", finished = false)
        lib.seriesRepository.setGrouping(SRC, "m", 5, false)
        val held = CompletableDeferred<Unit>()
        val slow = object : SeriesRepository by lib.seriesRepository {
            override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> {
                if (cursor != null) held.await()
                return lib.seriesRepository.sectionEntries(source, seriesId, sectionId, cursor, series)
            }
        }
        val series = lib.seriesRepository.info(SRC, "m").series
        val shelf = on(scope) { SeriesShelf(scope, slow, lib.prefs, SRC, series, null, true) }
        shelf.until { it.walk == ShelfWalk.WALKING && it.open?.chapters?.size == 10 }
        on(scope) {
            shelf.toggle("c3")
            shelf.toggle("c8")
        }
        assertEquals(2, shelf.until { it.selected.size == 2 }.selectedEntries)
        held.complete(Unit)
        val s = shelf.until { it.walk == ShelfWalk.DONE && it.volumes.size == 5 && it.chosen == "block:1" }
        assertEquals("block:1", s.open?.id)
        assertEquals(listOf("c3", "c8"), s.picked.map { it.shown.id })
        on(scope) { shelf.clearSelection() }
        assertEquals("block:1", shelf.until { it.selected.isEmpty() }.open?.id)
    }

    @Test fun pickingRowsSelectsEveryReleaseOfEach() = run(translationsCode()) { lib, _, make ->
        // why: the host lists only the releases in a language the user reads
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        val shelf = make(null, true)
        val rows = shelf.until { it.open?.entries?.size == 2 }.open!!.entries
        shelf.toggle(rows.first())
        shelf.pick(rows)
        val s = shelf.until { it.selectedEntries == 2 }
        assertEquals(rows.map { it.key }, s.picked.map { it.key })
        assertEquals(rows.flatMap { it.itemIds }.toSet(), s.selected.toSet())

        val plain = make(null, false)
        plain.pick(plain.until { it.open?.entries?.size == 2 }.open!!.entries)
        assertTrue(plain.until { it.open != null }.selected.isEmpty())
    }

    @Test fun anEntryReadInAnotherLanguageIsRead() = run(translationsCode(single = true)) { lib, _, make ->
        lib.prefs.set(ReadingLanguagesPref, "pt,en,ja")
        history("c1-ja", true, "v1")
        history("c1-en", true, "v1")
        val s = make(null, false).until { st -> st.walk == ShelfWalk.DONE && st.finished > 0 }
        assertEquals(1, s.finished)
        assertEquals(2, s.total)
    }

    @Test fun theWorkCountsEveryVolumeAndSaysSoOnlyWhenItKnows() {
        run(sectionsCode()) { _, _, make ->
            history("c1-1", true, "v1")
            history("c2-3", true, "v2")
            val s = make(null, false).until { it.finished == 2 }
            assertEquals(5, s.total)
        }
        run(sectionsCode().replace("number: 2, entryCount: 3", "number: 2")) { _, _, make ->
            assertEquals(null, make(null, false).until { it.open?.complete == true }.total)
        }
        // why: more entries listed than the source counts, so its count says nothing
        run(pagedSectionsCode.replace("entryCount: 4", "entryCount: 1")) { _, _, make ->
            assertEquals(null, make(null, false).until { it.open?.chapters?.size == 2 }.total)
        }
    }

    @Test fun pickingAChapterKeepsItsVolumeOpenOnceItIsRead() = run(sectionsCode()) { _, _, make ->
        val shelf = make(null, true)
        val v1 = assertNotNull(shelf.until { it.open?.entries?.size == 2 }.open)
        shelf.pick(v1.entries)
        shelf.until { it.selectedEntries == 2 }
        shelf.clearSelection()
        history("c2-3", false, "v2")
        val s = shelf.until { it.selected.isEmpty() && it.started() }
        assertEquals("v1", s.open?.id)
    }

    private fun ShelfState.started() = volumes.any { it.started }
}
