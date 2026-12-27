package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "test.ext"

// why: s1 has two chapters on one page, s2 three over two pages, s3 is empty; entries leave sectionId out for s2 to prove the section fills it
private const val VOLUMES_BUNDLE = """
const ep = (s, n, full) => ({ id: "e" + s + n, type: "video", title: "S" + s + "E" + n, url: "https://example.org/e" + s + n,
  entry: full ? { seriesId: "sr", seriesTitle: "Show", sectionId: "s" + s, section: s, number: n } : { seriesId: "sr", seriesTitle: "Show", sectionId: "", section: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 }, { id: "s2", title: "Section 2", number: 2 }, { id: "s3", title: "Section 3", number: 3 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "s1") return { items: [ep(1, 1, true), ep(1, 2, true)] };
    if (sectionId === "s3") return { items: [] };
    return cursor === "p2" ? { items: [ep(2, 3, false)] } : { items: [ep(2, 1, false), ep(2, 2, false)], nextCursor: "p2" };
  } };"""

private const val BROKEN_BUNDLE = """
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 } ] }; },
  async section() { throw new Error("gone"); } };"""

class VolumesTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private val keys = Keys()

    private fun graph(bundle: String = VOLUMES_BUNDLE): TestGraph {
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
                InstalledExtension(SRC, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        return l
    }

    private fun section(n: Int) = Section("s$n", "Section $n", n)
    private fun chapter(id: String, number: Double? = null, section: Int? = null, language: String? = null) = Item(id = id, type = ContentType.VIDEO, title = id, url = "https://example.org/$id", language = language, entry = EntryRef("sr", "Show", "s", section, number))
    private fun plain(id: String) = Item(id = id, type = ContentType.VIDEO, title = id, url = "https://example.org/$id")
    private fun custom(id: String, position: Int, from: Double? = null, to: Double? = null, ids: List<String> = emptyList()) = CustomVolume(SRC, "sr", id, "Vol $id", position, from, to, ids)

    private fun List<Volume>.ids() = map { it.id }
    private fun Volume.chapters() = itemIds

    // volumesOf: null cases

    @Test fun aSourceWithSeveralSectionsAndNoOwnVolumesReturnsItsSections() {
        val sections = listOf(section(1), section(2))
        assertEquals(sourceVolumes(sections), volumesOf(sections, listOf(chapter("a", 1.0)), emptyList(), 10))
        assertEquals(listOf(VolumeKind.SOURCE, VolumeKind.SOURCE), sourceVolumes(sections).map { it.kind })
    }

    @Test fun ownVolumesWinOverSeveralSections() {
        val v = volumesOf(listOf(section(1), section(2)), listOf(chapter("a", 1.0)), listOf(custom("x", 0)), 10)
        assertEquals(listOf("custom:x"), v.ids().filter { it.startsWith("custom:") })
    }

    @Test fun noChaptersAndNoOwnVolumesIsEmpty() {
        assertEquals(emptyList(), volumesOf(emptyList(), emptyList(), emptyList(), 10))
        assertEquals(emptyList(), volumesOf(listOf(section(1)), emptyList(), emptyList(), 10))
    }

    // volumesOf: forced blocks

    @Test fun forcedBlocksReplaceSeveralSections() {
        val chapters = (1..7).map { chapter("c$it", it.toDouble()) }
        val v = volumesOf(listOf(section(1), section(2)), chapters, emptyList(), 5, forceBlocks = true)
        assertEquals(listOf("block:1", "block:2"), v.ids())
        assertEquals(listOf(5, 2), v.map { it.itemIds.size })
    }

    @Test fun forcedBlocksReplaceVolumeNumbers() {
        val chapters = (1..4).map { chapter("c$it", it.toDouble(), section = it) }
        assertEquals(listOf("volume:1", "volume:2", "volume:3", "volume:4"), volumesOf(emptyList(), chapters, emptyList(), 5).ids())
        assertEquals(listOf("block:1"), volumesOf(emptyList(), chapters, emptyList(), 5, forceBlocks = true).ids())
    }

    @Test fun ownVolumesStillWinOverForcedBlocks() {
        val v = volumesOf(listOf(section(1), section(2)), listOf(chapter("a", 1.0)), listOf(custom("x", 0)), 5, forceBlocks = true)
        assertEquals(listOf("custom:x", "loose"), v.ids())
    }

    @Test fun withoutForceTheOrderIsUnchanged() {
        val sections = listOf(section(1), section(2))
        val chapters = listOf(chapter("a", 1.0))
        assertEquals(sourceVolumes(sections), volumesOf(sections, chapters, emptyList(), 5, forceBlocks = false))
        assertEquals(listOf("volume:1"), volumesOf(emptyList(), listOf(chapter("a", 1.0, section = 1)), emptyList(), 5).ids())
    }

    // volumesOf: own volumes

    @Test fun ownVolumesAreListedByPositionWithTheirTitleAndIndexNumber() {
        val v = volumesOf(emptyList(), emptyList(), listOf(custom("b", 5), custom("a", 2)), 10)
        assertEquals(listOf("custom:a", "custom:b"), v.ids())
        assertEquals(listOf(VolumeKind.CUSTOM, VolumeKind.CUSTOM), v.map { it.kind })
        assertEquals(listOf("Vol a", "Vol b"), v.map { it.title })
        assertEquals(listOf(1, 2), v.map { it.number })
        assertEquals(listOf(emptyList(), emptyList()), v.map { it.itemIds })
    }

    @Test fun aRangeTakesTheChaptersWhoseNumberIsInsideItInclusively() {
        val chapters = listOf(chapter("c1", 1.0), chapter("c5", 5.0), chapter("c6", 6.0), chapter("c10", 10.0), chapter("c11", 11.0))
        val v = volumesOf(emptyList(), chapters, listOf(custom("a", 0, 1.0, 5.0), custom("b", 1, 6.0, 10.0)), 10)
        assertEquals(listOf("c1", "c5"), v[0].itemIds)
        assertEquals(listOf("c6", "c10"), v[1].itemIds)
        assertEquals(VolumeKind.LOOSE, v[2].kind)
        assertEquals(listOf("c11"), v[2].itemIds)
    }

    @Test fun aNullBoundIsOpenOnThatSide() {
        val chapters = listOf(chapter("c1", 1.0), chapter("c50", 50.0), chapter("c99", 99.0))
        val v = volumesOf(emptyList(), chapters, listOf(custom("low", 0, null, 10.0), custom("high", 1, 50.0, null)), 10)
        assertEquals(listOf("c1"), v[0].itemIds)
        assertEquals(listOf("c50", "c99"), v[1].itemIds)
        assertEquals(2, v.size)
    }

    @Test fun aVolumeWithNoRangeAndNoIdsTakesNothing() {
        val v = volumesOf(emptyList(), listOf(chapter("c1", 1.0)), listOf(custom("a", 0)), 10)
        assertEquals(emptyList(), v[0].itemIds)
        assertEquals("loose", v[1].id)
        assertEquals(listOf("c1"), v[1].itemIds)
    }

    @Test fun anOverlappingRangeGoesToTheFirstVolumeByPosition() {
        val v = volumesOf(emptyList(), listOf(chapter("c3", 3.0)), listOf(custom("late", 2, 1.0, 5.0), custom("early", 1, 2.0, 4.0)), 10)
        assertEquals(listOf("custom:early", "custom:late"), v.ids())
        assertEquals(listOf("c3"), v[0].itemIds)
        assertEquals(emptyList(), v[1].itemIds)
    }

    @Test fun aChapterMovedByHandBeatsAnyRange() {
        val v = volumesOf(emptyList(), listOf(chapter("c3", 3.0)), listOf(custom("range", 0, 1.0, 5.0), custom("hand", 1, ids = listOf("c3"))), 10)
        assertEquals(emptyList(), v[0].itemIds)
        assertEquals(listOf("c3"), v[1].itemIds)
    }

    @Test fun aChapterWithoutANumberOrIdMatchNeverFitsARangeAndGoesLoose() {
        val v = volumesOf(emptyList(), listOf(plain("n"), chapter("c1", 1.0)), listOf(custom("a", 0, null, 100.0)), 10)
        assertEquals(listOf("c1"), v[0].itemIds)
        assertEquals(VolumeKind.LOOSE, v.last().kind)
        assertEquals(listOf("n"), v.last().itemIds)
        assertNull(v.last().title)
        assertNull(v.last().number)
    }

    @Test fun theLooseVolumeIsAbsentWhenEveryChapterFits() {
        val v = volumesOf(emptyList(), listOf(chapter("c1", 1.0)), listOf(custom("a", 0, 1.0, 1.0)), 10)
        assertEquals(listOf("custom:a"), v.ids())
    }

    @Test fun chaptersKeepTheirListOrderInsideAnOwnVolume() {
        val chapters = listOf(chapter("c3", 3.0), chapter("c1", 1.0), chapter("c2", 2.0))
        val v = volumesOf(emptyList(), chapters, listOf(custom("a", 0, 1.0, 3.0)), 10)
        assertEquals(listOf("c3", "c1", "c2"), v[0].itemIds)
    }

    // volumesOf: the series' own numbering

    @Test fun oneSectionWithEntrySectionNumbersMakesOneVolumePerNumberAscending() {
        val chapters = listOf(chapter("b1", 1.0, 2), chapter("a1", 1.0, 1), chapter("b2", 2.0, 2), chapter("a2", 2.0, 1))
        val v = volumesOf(listOf(section(1)), chapters, emptyList(), 10)
        assertEquals(listOf("volume:1", "volume:2"), v.ids())
        assertEquals(listOf(VolumeKind.NUMBERED, VolumeKind.NUMBERED), v.map { it.kind })
        assertEquals(listOf(1, 2), v.map { it.number })
        assertEquals(listOf(null, null), v.map { it.title })
        assertEquals(listOf("a1", "a2"), v[0].itemIds)
        assertEquals(listOf("b1", "b2"), v[1].itemIds)
    }

    @Test fun noSectionsAtAllStillGroupsByEntrySection() {
        val v = volumesOf(emptyList(), listOf(chapter("a", 1.0, 3)), emptyList(), 10)
        assertEquals(listOf("volume:3"), v.ids())
    }

    @Test fun chaptersWithoutAnEntrySectionGoLooseAfterTheNumberedVolumes() {
        val v = volumesOf(listOf(section(1)), listOf(plain("x"), chapter("a", 1.0, 1)), emptyList(), 10)
        assertEquals(listOf("volume:1", "loose"), v.ids())
        assertEquals(VolumeKind.LOOSE, v[1].kind)
        assertEquals(listOf("x"), v[1].itemIds)
    }

    @Test fun numberedVolumesHaveNoLooseVolumeWhenEveryChapterHasASection() {
        val v = volumesOf(listOf(section(1)), listOf(chapter("a", 1.0, 1)), emptyList(), 10)
        assertEquals(listOf("volume:1"), v.ids())
    }

    // volumesOf: blocks

    @Test fun blocksCountEntriesNotTranslations() {
        val chapters = (1..3).flatMap { n -> listOf(chapter("c$n-en", n.toDouble(), language = "en"), chapter("c$n-ja", n.toDouble(), language = "ja")) }
        val v = volumesOf(listOf(section(1)), chapters, emptyList(), 2)
        assertEquals(listOf("block:1", "block:2"), v.ids())
        assertEquals(listOf("c1-en", "c1-ja", "c2-en", "c2-ja"), v[0].itemIds)
        assertEquals(listOf("c3-en", "c3-ja"), v[1].itemIds)
    }

    @Test fun chaptersWithoutANumberAreOneEntryEach() {
        val v = volumesOf(listOf(section(1)), listOf(chapter("a"), chapter("b"), chapter("c")), emptyList(), 2)
        assertEquals(listOf(listOf("a", "b"), listOf("c")), v.map { it.itemIds })
    }

    @Test fun chaptersWithoutAnySectionNumberAreChunkedIntoBlocksOfTheGivenSize() {
        val chapters = (1..5).map { chapter("c$it", it.toDouble()) }
        val v = volumesOf(listOf(section(1)), chapters, emptyList(), 2)
        assertEquals(listOf("block:1", "block:2", "block:3"), v.ids())
        assertEquals(List(3) { VolumeKind.BLOCK }, v.map { it.kind })
        assertEquals(listOf(1, 2, 3), v.map { it.number })
        assertEquals(listOf(null, null, null), v.map { it.title })
        assertEquals(listOf(listOf("c1", "c2"), listOf("c3", "c4"), listOf("c5")), v.map { it.itemIds })
    }

    @Test fun blocksAreSortedByNumberNullsLastAndStable() {
        val chapters = listOf(chapter("c3", 3.0), plain("n1"), chapter("c1", 1.0), plain("n2"), chapter("c2", 2.0))
        val v = volumesOf(emptyList(), chapters, emptyList(), 10)
        assertEquals(listOf("block:1"), v.ids())
        assertEquals(listOf("c1", "c2", "c3", "n1", "n2"), v[0].itemIds)
    }

    @Test fun sortedOrderDecidesWhichBlockAChapterFallsIn() {
        val chapters = listOf(chapter("c4", 4.0), chapter("c1", 1.0), chapter("c3", 3.0), chapter("c2", 2.0))
        val v = volumesOf(emptyList(), chapters, emptyList(), 2)
        assertEquals(listOf(listOf("c1", "c2"), listOf("c3", "c4")), v.map { it.itemIds })
    }

    @Test fun anExactMultipleOfTheBlockSizeLeavesNoEmptyBlock() {
        val v = volumesOf(emptyList(), (1..4).map { chapter("c$it", it.toDouble()) }, emptyList(), 2)
        assertEquals(2, v.size)
    }

    // volumesOf: numbers that start again in every section

    private fun episode(season: Int?, number: Double?, id: String = "s$season-$number") = Item(id = id, type = ContentType.VIDEO, title = id, url = "https://example.org/$id", entry = EntryRef("sr", "Show", "s$season", season, number))
    private val seasons = listOf(section(1), section(2), section(3))

    @Test fun blocksOfAShowNumberedPerSeasonFollowTheSourcesOrder() {
        val chapters = (1..3).flatMap { s -> (1..4).map { episode(s, it.toDouble()) } }
        val v = volumesOf(seasons, chapters, emptyList(), 5, forceBlocks = true)
        assertEquals(listOf(5, 5, 2), v.map { it.itemIds.size })
        assertEquals(chapters.map { it.id }, v.flatMap { it.itemIds })
    }

    @Test fun anUnnumberedSpecialStaysWhereTheSourceListsItInAShowNumberedPerSeason() {
        val chapters = listOf(episode(1, 1.0), episode(1, 2.0), episode(null, null, "special"), episode(2, 1.0), episode(2, 2.0))
        assertEquals(chapters.map { it.id }, volumesOf(seasons, chapters, emptyList(), 5, forceBlocks = true).flatMap { it.itemIds })
    }

    @Test fun blocksOfAShowNumberedThroughGoByNumberWithTheUnnumberedSpecialLast() {
        val chapters = listOf(episode(null, null, "special"), episode(2, 4.0), episode(2, 3.0), episode(1, 1.0), episode(1, 2.0))
        assertEquals(listOf("s1-1.0", "s1-2.0", "s2-3.0", "s2-4.0", "special"), volumesOf(seasons, chapters, emptyList(), 5, forceBlocks = true).flatMap { it.itemIds })
    }

    @Test fun numbersThatRepeatAreSortedInsideTheirSectionInTheSourcesSectionOrder() {
        // why: numbered through and listed newest first, with specials that start again from 1
        val chapters = listOf(episode(1, 3.0), episode(1, 2.0), episode(1, 1.0), episode(2, 2.0), episode(2, null, "extra"), episode(2, 1.0))
        assertEquals(listOf("s1-1.0", "s1-2.0", "s1-3.0", "s2-1.0", "s2-2.0", "extra"), volumesOf(seasons, chapters, emptyList(), 5, forceBlocks = true).flatMap { it.itemIds })
    }

    @Test fun theReleasesOfAnEntryShareABlockInAShowNumberedPerSeason() {
        val chapters = listOf(episode(1, 1.0), episode(1, 2.0), episode(2, 1.0), episode(1, 1.0, "other-release"))
        val v = volumesOf(seasons, chapters, emptyList(), 2, forceBlocks = true)
        assertEquals(listOf(listOf("s1-1.0", "other-release", "s1-2.0"), listOf("s2-1.0")), v.map { it.itemIds })
    }

    @Test fun ownVolumesKeepTheirOrderInAShowNumberedPerSeason() {
        val chapters = (1..2).flatMap { s -> (1..2).map { episode(s, it.toDouble()) } }
        val own = listOf(custom("late", 0, ids = listOf("s2-1.0", "s2-2.0")), custom("early", 1, ids = listOf("s1-1.0", "s1-2.0")))
        val v = volumesOf(seasons, chapters, own, 5, forceBlocks = true)
        assertEquals(listOf("custom:late", "custom:early"), v.ids())
        assertEquals(listOf(listOf("s2-1.0", "s2-2.0"), listOf("s1-1.0", "s1-2.0")), v.map { it.itemIds })
    }

    // VolumeBlockPref

    @Test fun theBlockSizeDefaultsToTenAndIsSynced() {
        assertEquals(10, VolumeBlockPref.default)
        assertEquals("reader.volumeBlock", VolumeBlockPref.key)
        assertEquals(PrefScope.SYNCED, PrefScope.of(VolumeBlockPref.key))
    }

    @Test fun theBlockSizeDecodesOnlyFiveToOneHundred() {
        assertEquals(5, VolumeBlockPref.decode("5"))
        assertEquals(100, VolumeBlockPref.decode("100"))
        assertEquals(42, VolumeBlockPref.decode("42"))
        assertNull(VolumeBlockPref.decode("4"))
        assertNull(VolumeBlockPref.decode("101"))
        assertNull(VolumeBlockPref.decode("0"))
        assertNull(VolumeBlockPref.decode("-7"))
        assertNull(VolumeBlockPref.decode("abc"))
    }

    @Test fun aVideoSeriesBlocksByTwelveEpisodesAndAComicByItsChapterPref() {
        assertEquals(12, EpisodeBlockPref.default)
        assertEquals(PrefScope.SYNCED, PrefScope.of(EpisodeBlockPref.key))
        assertEquals(VolumeBlockPref, blockPrefOf(ContentType.COMIC))
        assertEquals(EpisodeBlockPref, blockPrefOf(ContentType.VIDEO))
    }

    @Test fun presetsOfEachKind() {
        assertEquals(listOf(10, 15, 20), blockPresetsOf(ContentType.COMIC))
        assertEquals(listOf(12, 13, 24, 26), blockPresetsOf(ContentType.VIDEO))
        assertTrue((blockPresetsOf(ContentType.COMIC) + blockPresetsOf(ContentType.VIDEO)).all { it in GroupSizeRange })
        assertTrue(VolumeBlockPref.default in blockPresetsOf(ContentType.COMIC))
        assertTrue(EpisodeBlockPref.default in blockPresetsOf(ContentType.VIDEO))
    }

    @Test fun aStoredBlockSizeRoundTripsAndAnOutOfRangeOneReadsAsTheDefault() = runTest {
        val lib = testGraph()
        lib.prefs.set(VolumeBlockPref, 25)
        assertEquals(25, lib.prefs.pref(VolumeBlockPref).first())
        lib.db.settings().put(Setting(VolumeBlockPref.key, "3"))
        assertEquals(10, lib.prefs.pref(VolumeBlockPref).first())
    }

    // Library storage

    @Test fun addedVolumesGoAtTheEndWithUniqueIds() = runTest {
        val l = testGraph()
        val a = l.seriesRepository.addCustomVolume(SRC, "sr", "One")
        val b = l.seriesRepository.addCustomVolume(SRC, "sr", "Two", fromNumber = 5.0, toNumber = 9.0)
        assertEquals(0, a.position)
        assertEquals(1, b.position)
        assertNotEquals(a.id, b.id)
        assertEquals(5.0, b.fromNumber)
        assertEquals(9.0, b.toNumber)
        assertEquals(listOf("One", "Two"), l.seriesRepository.customVolumes(SRC, "sr").first().map { it.title })
    }

    @Test fun concurrentAddsGetDistinctPositions() = runTest {
        val l = testGraph()
        repeat(5) { round ->
            val sid = "sr$round"
            withContext(threads.dispatcher) { List(40) { i -> async { l.seriesRepository.addCustomVolume(SRC, sid, "V$i") } }.awaitAll() }
            assertEquals((0..39).toList(), l.db.customVolumes().list(SRC, sid).map { it.position }.sorted())
        }
    }

    @Test fun concurrentMovesAllLand() = runTest {
        val l = testGraph()
        repeat(5) { round ->
            val sid = "sr$round"
            val ids = (1..40).map { "c$it" }
            val a = l.seriesRepository.addCustomVolume(SRC, sid, "A", itemIds = ids)
            val b = l.seriesRepository.addCustomVolume(SRC, sid, "B")
            withContext(threads.dispatcher) { ids.map { id -> async { l.seriesRepository.moveToCustomVolume(SRC, sid, b.id, listOf(id)) } }.awaitAll() }
            val stored = l.db.customVolumes().list(SRC, sid).associateBy { it.id }
            assertEquals(ids.toSet(), stored.getValue(b.id).itemIds.toSet())
            assertEquals(emptyList(), stored.getValue(a.id).itemIds)
        }
    }

    @Test fun anAddedVolumeAfterADeleteTakesPositionAfterTheLast() = runTest {
        val l = testGraph()
        l.seriesRepository.addCustomVolume(SRC, "sr", "One")
        val two = l.seriesRepository.addCustomVolume(SRC, "sr", "Two")
        l.seriesRepository.deleteCustomVolume(SRC, "sr", l.seriesRepository.customVolumes(SRC, "sr").first().first().id)
        assertEquals(two.position + 1, l.seriesRepository.addCustomVolume(SRC, "sr", "Three").position)
    }

    @Test fun addingWithItemIdsMovesThemOutOfTheOtherVolumes() = runTest {
        val l = testGraph()
        val a = l.seriesRepository.addCustomVolume(SRC, "sr", "One", itemIds = listOf("x", "y"))
        val b = l.seriesRepository.addCustomVolume(SRC, "sr", "Two", itemIds = listOf("y", "z"))
        assertEquals(listOf("y", "z"), b.itemIds)
        val stored = l.seriesRepository.customVolumes(SRC, "sr").first().associateBy { it.id }
        assertEquals(listOf("x"), stored.getValue(a.id).itemIds)
        assertEquals(listOf("y", "z"), stored.getValue(b.id).itemIds)
    }

    @Test fun updatingSavesATitleAndRangeAndKeepsPosition() = runTest {
        val l = testGraph()
        val a = l.seriesRepository.addCustomVolume(SRC, "sr", "One")
        l.seriesRepository.updateCustomVolume(a.copy(title = "Renamed", fromNumber = 2.0, toNumber = 4.0))
        val got = l.seriesRepository.customVolumes(SRC, "sr").first().single()
        assertEquals("Renamed", got.title)
        assertEquals(2.0, got.fromNumber)
        assertEquals(4.0, got.toNumber)
        assertEquals(a.id, got.id)
        assertEquals(0, got.position)
    }

    @Test fun movingAppendsWithoutRepeatsAndTakesTheIdsOutOfTheOtherVolumes() = runTest {
        val l = testGraph()
        val a = l.seriesRepository.addCustomVolume(SRC, "sr", "One", itemIds = listOf("x", "y"))
        val b = l.seriesRepository.addCustomVolume(SRC, "sr", "Two", itemIds = listOf("z"))
        l.seriesRepository.moveToCustomVolume(SRC, "sr", b.id, listOf("y", "z", "w"))
        val stored = l.seriesRepository.customVolumes(SRC, "sr").first().associateBy { it.id }
        assertEquals(listOf("x"), stored.getValue(a.id).itemIds)
        assertEquals(listOf("z", "y", "w"), stored.getValue(b.id).itemIds)
    }

    @Test fun deletingOneVolumeLeavesTheOthers() = runTest {
        val l = testGraph()
        val a = l.seriesRepository.addCustomVolume(SRC, "sr", "One")
        val b = l.seriesRepository.addCustomVolume(SRC, "sr", "Two")
        l.seriesRepository.deleteCustomVolume(SRC, "sr", a.id)
        assertEquals(listOf(b.id), l.seriesRepository.customVolumes(SRC, "sr").first().map { it.id })
    }

    @Test fun clearingRemovesEveryVolumeOfTheSeriesOnly() = runTest {
        val l = testGraph()
        l.seriesRepository.addCustomVolume(SRC, "sr", "One")
        l.seriesRepository.addCustomVolume(SRC, "sr", "Two")
        l.seriesRepository.addCustomVolume(SRC, "other", "Keep")
        l.seriesRepository.clearCustomVolumes(SRC, "sr")
        assertEquals(emptyList(), l.seriesRepository.customVolumes(SRC, "sr").first())
        assertEquals(listOf("Keep"), l.seriesRepository.customVolumes(SRC, "other").first().map { it.title })
    }

    @Test fun seriesAndSourcesDoNotShareVolumesOrMoves() = runTest {
        val l = testGraph()
        val a = l.seriesRepository.addCustomVolume(SRC, "sr", "One", itemIds = listOf("x"))
        val o = l.seriesRepository.addCustomVolume(SRC, "other", "Two", itemIds = listOf("x"))
        l.seriesRepository.addCustomVolume("another.ext", "sr", "Three")
        assertEquals(0, o.position)
        assertEquals(listOf("x"), l.seriesRepository.customVolumes(SRC, "sr").first().single { it.id == a.id }.itemIds)
        assertEquals(listOf(o.id), l.seriesRepository.customVolumes(SRC, "other").first().map { it.id })
        assertEquals(listOf("One"), l.seriesRepository.customVolumes(SRC, "sr").first().map { it.title })
    }

    @Test fun volumesComeOutOrderedByPosition() = runTest {
        val l = testGraph()
        l.seriesRepository.addCustomVolume(SRC, "sr", "A")
        l.seriesRepository.addCustomVolume(SRC, "sr", "B")
        l.seriesRepository.addCustomVolume(SRC, "sr", "C")
        assertEquals(listOf(0, 1, 2), l.seriesRepository.customVolumes(SRC, "sr").first().map { it.position })
    }

    // backup

    @Test fun ownVolumesTravelInTheTitlesSectionAndMergeByKeyOnRestore() = runTest {
        val src = testGraph()
        val a = src.seriesRepository.addCustomVolume(SRC, "sr", "From backup", fromNumber = 1.0, toNumber = 3.0, itemIds = listOf("x"))
        val bytes = src.backup.export(setOf(BackupSection.TITLES))
        val dst = testGraph()
        dst.backup.restore(dst.backup.previewRestore(bytes))
        val got = dst.seriesRepository.customVolumes(SRC, "sr").first().single()
        assertEquals(a.id, got.id)
        assertEquals("From backup", got.title)
        assertEquals(1.0, got.fromNumber)
        assertEquals(3.0, got.toNumber)
        assertEquals(listOf("x"), got.itemIds)
        // why: restoring the same file again merges by (source, seriesId, id), so it adds no copy
        dst.backup.restore(dst.backup.previewRestore(bytes))
        assertEquals(1, dst.seriesRepository.customVolumes(SRC, "sr").first().size)
    }

    @Test fun aRestoreKeepsTheLocalVolumesItHasNoMatchFor() = runTest {
        val src = testGraph()
        src.seriesRepository.addCustomVolume(SRC, "sr", "Remote")
        val dst = testGraph()
        dst.seriesRepository.addCustomVolume(SRC, "sr", "Local")
        dst.backup.restore(dst.backup.previewRestore(src.backup.export(setOf(BackupSection.TITLES))))
        assertEquals(setOf("Remote", "Local"), dst.seriesRepository.customVolumes(SRC, "sr").first().map { it.title }.toSet())
    }

    @Test fun aBackupWithoutTheTitlesSectionCarriesNoVolumes() = runTest {
        val src = testGraph()
        src.seriesRepository.addCustomVolume(SRC, "sr", "One")
        val dst = testGraph()
        dst.backup.restore(dst.backup.previewRestore(src.backup.export(setOf(BackupSection.HISTORY))))
        assertEquals(emptyList(), dst.seriesRepository.customVolumes(SRC, "sr").first())
    }

    // allChapters

    private val show = Series("sr", "Show", "https://example.org/sr", sections = listOf(section(1), section(2), section(3)))

    @Test fun allChaptersWalksEverySectionInOrderAndEveryPage() = runBlocking<Unit> {
        val l = graph()
        assertEquals(listOf("e11", "e12", "e21", "e22", "e23"), l.seriesRepository.allChapters(SRC, show).map { it.id })
        l.scope.cancel()
    }

    @Test fun allChaptersFillsTheEntryRefFromTheSectionWhenTheSourceLeftItOut() = runBlocking<Unit> {
        val l = graph()
        val e = l.seriesRepository.allChapters(SRC, show).first { it.id == "e23" }.entry!!
        assertEquals("s2", e.sectionId)
        assertEquals(2, e.section)
        assertEquals(3.0, e.number)
        l.scope.cancel()
    }

    @Test fun allChaptersOfASeriesWithoutSectionsIsEmpty() = runBlocking<Unit> {
        val l = graph()
        assertEquals(emptyList(), l.seriesRepository.allChapters(SRC, Series("sr", "Show", "https://example.org/sr", sections = emptyList())))
        l.scope.cancel()
    }

    @Test fun allChaptersLetsASourceErrorPropagate() = runBlocking<Unit> {
        val l = graph(BROKEN_BUNDLE)
        val one = Series("sr", "Show", "https://example.org/sr", sections = listOf(section(1)))
        assertFailsWith<Exception> { l.seriesRepository.allChapters(SRC, one) }
        l.scope.cancel()
    }
}
