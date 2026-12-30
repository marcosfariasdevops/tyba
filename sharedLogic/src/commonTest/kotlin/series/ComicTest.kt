package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.effectiveReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.missingChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.tapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SOURCE = "test.ext"

// why: pages() asks the fake http so a test can count the real calls; v1 has chapters 1 and 2, v2 has 10 and 10.5
private const val COMIC_BUNDLE = """
const ch = (s, n) => ({ id: "c" + n, type: "comic", title: "Chapter " + n, url: "https://example.org/c" + n,
  entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: "v" + s, section: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Comic", url: "https://example.org/cm", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 }, { id: "v2", title: "Volume 2", number: 2 } ] }; },
  async section(seriesId, sectionId) { return { items: sectionId === "v1" ? [ch(1, 1), ch(1, 2)] : [ch(2, 10), ch(2, 10.5)] }; },
  async pages(itemId) {
    await http.get("https://example.org/pages/" + itemId);
    return { images: [{ url: "https://example.org/" + itemId + "/1.png", width: 800, height: 1200 }, { url: "https://example.org/" + itemId + "/2.png" }], headers: { Referer: "https://example.org/" } };
  } };"""

private const val NO_PAGES_BUNDLE = """globalThis.extension = { async series(id) { return { id, title: "S", url: "u", sections: [] }; } };"""

class ComicTest {
    private val keys = Keys()
    private val calls = AtomicInt(0)
    private val now = AtomicLong(1_000_000L)

    private fun graph(bundle: String = COMIC_BUNDLE): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher {
                val _ = calls.incrementAndFetch()
                HttpResponse(it.url, 200, emptyMap(), "{}")
            },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            clock = { now.incrementAndFetch() },
        )
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        return l
    }

    private fun ref(section: Int, number: Double) = EntryRef("cm", "Comic", "v$section", section, number)
    private fun chapter(id: String, section: Int, number: Double) = PlayItem(SOURCE, id, ContentType.COMIC, "Chapter $number", "u", entry = ref(section, number))

    private val expected = Pages(listOf(PageImage("https://example.org/c1/1.png", 800, 1200), PageImage("https://example.org/c1/2.png")), mapOf("Referer" to "https://example.org/"))

    @Test fun chapterPagesAreCachedAndReusedWhileFresh() = runBlocking<Unit> {
        val l = graph()
        assertEquals(expected, l.seriesRepository.chapterPages(SOURCE, "c1"))
        assertEquals(1, calls.load())
        assertEquals(expected, l.seriesRepository.chapterPages(SOURCE, "c1"), "a hit")
        assertEquals(1, calls.load(), "no second call to the source")
        l.seriesRepository.chapterPages(SOURCE, "c2")
        assertEquals(2, calls.load(), "another chapter is a miss")
        l.scope.cancel()
    }

    @Test fun chapterPagesAreFetchedAgainOnceStale() = runBlocking<Unit> {
        val l = graph()
        l.seriesRepository.chapterPages(SOURCE, "c1")
        val _ = now.addAndFetch(ReusePages.MIN_30.minutes * 60_000 + 1)
        l.seriesRepository.chapterPages(SOURCE, "c1")
        assertEquals(2, calls.load())
        l.prefs.set(ReusePagesPref, ReusePages.OFF)
        l.seriesRepository.chapterPages(SOURCE, "c1")
        assertEquals(3, calls.load(), "reuse off always asks")
        l.scope.cancel()
    }

    @Test fun freshPagesAreAskedOfTheSourceAndKept() = runBlocking<Unit> {
        val l = graph()
        l.seriesRepository.chapterPages(SOURCE, "c1")
        l.seriesRepository.chapterPages(SOURCE, "c1", fresh = true)
        assertEquals(2, calls.load(), "a fresh ask goes past the kept pages")
        l.seriesRepository.chapterPages(SOURCE, "c1")
        assertEquals(2, calls.load(), "what it answered is kept")
    }

    @Test fun aDownloadAsksTheSourceForTheAddressesOfNow() = runBlocking<Unit> {
        val l = graph()
        l.seriesRepository.chapterPages(SOURCE, "c1")
        l.seriesRepository.chapterPages(SOURCE, "c1", forDownload = true)
        assertEquals(2, calls.load())
    }

    @Test fun aSourceWithoutPagesIsRefusedAndNothingIsCached() = runBlocking<Unit> {
        val l = graph(NO_PAGES_BUNDLE)
        assertFailsWith<PagesUnsupported> { l.seriesRepository.chapterPages(SOURCE, "c1") }
        assertNull(l.db.channelCache().get(SOURCE, "c1", "pages"))
        l.scope.cancel()
    }

    @Test fun pageProgressRoundTripsThroughHistory() = runBlocking<Unit> {
        val l = graph()
        val c1 = chapter("c1", 1, 1.0)
        assertEquals(0, l.history.resumePage(c1))
        l.history.recordPageProgress(c1, 3, 20)
        val row = l.db.history().get(SOURCE, "c1")!!
        assertEquals(3 to 20, row.pageIndex to row.pageCount)
        assertEquals(3L to 20L, row.positionMillis to row.durationMillis)
        assertFalse(row.finished)
        assertEquals(ref(1, 1.0), row.entry)
        assertEquals(ContentType.COMIC, row.type)
        assertEquals(3, l.history.resumePage(c1))
        l.history.recordPageProgress(c1, 7, 20)
        assertEquals(7, l.history.resumePage(c1), "the latest page wins")
        l.scope.cancel()
    }

    @Test fun theLastPageSeenFinishesTheChapter() = runBlocking<Unit> {
        val l = graph()
        val c1 = chapter("c1", 1, 1.0)
        l.history.recordPageProgress(c1, 18, 20)
        assertFalse(l.db.history().get(SOURCE, "c1")!!.finished, "a page near the end is not the end")
        l.history.recordPageProgress(c1, 19, 20)
        assertTrue(l.db.history().get(SOURCE, "c1")!!.finished)
        assertEquals(0, l.history.resumePage(c1), "a finished chapter reopens at the start")
        l.history.recordPageProgress(chapter("c2", 1, 2.0), 0, 1)
        assertTrue(l.db.history().get(SOURCE, "c2")!!.finished, "a one-page chapter is finished at once")
        l.scope.cancel()
    }

    @Test fun finishingAChapterFeedsTrackingLikeAnEpisode() = runBlocking<Unit> {
        val l = graph()
        val c1 = chapter("c1", 1, 1.0)
        l.history.recordPageProgress(c1, 5, 20)
        assertNull(l.db.tracked().get(SOURCE, "cm"), "a chapter left half read adds nothing")
        l.history.recordPageProgress(c1, 19, 20)
        val row = l.db.tracked().get(SOURCE, "cm")!!
        assertEquals(TrackStatus.CURRENT to 1, row.status to row.progress)
        assertEquals(ContentType.COMIC, row.type)
        l.history.recordPageProgress(c1, 19, 20)
        assertEquals(1, l.db.tracked().get(SOURCE, "cm")!!.progress, "seeing the last page again counts the chapter once")
        l.history.recordPageProgress(chapter("c2", 1, 2.0), 4, 5)
        assertEquals(2, l.db.tracked().get(SOURCE, "cm")!!.progress)
        l.scope.cancel()
    }

    @Test fun pageProgressIsNotRecordedWhileHistoryIsPaused() = runBlocking<Unit> {
        val l = graph()
        l.prefs.set(HistoryPausedPref, true)
        l.history.recordPageProgress(chapter("c1", 1, 1.0), 2, 10)
        assertNull(l.db.history().get(SOURCE, "c1"))
        l.scope.cancel()
    }

    @Test fun continueResumesAnUnfinishedChapterAtItsPage() = runBlocking<Unit> {
        val l = graph()
        l.history.recordPageProgress(chapter("c1", 1, 1.0), 4, 20)
        val next = l.seriesRepository.seriesContinue(SOURCE, "cm").first()!!
        assertEquals("c1" to true, next.item.itemId to next.resume)
        assertEquals(ContentType.COMIC, next.item.type)
        assertEquals(4, l.history.resumePage(next.item))
        l.scope.cancel()
    }

    @Test fun continueMovesToTheNextChapterOnceTheLastPageWasSeen() = runBlocking<Unit> {
        val l = graph()
        l.history.recordPageProgress(chapter("c1", 1, 1.0), 19, 20)
        assertEquals("c2", l.seriesRepository.seriesContinue(SOURCE, "cm").first()!!.item.itemId)
        l.history.recordPageProgress(chapter("c2", 1, 2.0), 5, 5)
        val across = l.seriesRepository.seriesContinue(SOURCE, "cm").first()!!
        assertEquals("c10", across.item.itemId, "into the next volume")
        assertEquals(2, across.item.entry?.section)
        l.history.recordPageProgress(chapter("c10", 2, 10.0), 8, 8)
        assertEquals("c10.5", l.seriesRepository.seriesContinue(SOURCE, "cm").first()!!.item.itemId, "chapter 10.5 follows 10")
        l.history.recordPageProgress(chapter("c10.5", 2, 10.5), 3, 3)
        assertNull(l.seriesRepository.seriesContinue(SOURCE, "cm").first(), "the last chapter was read to its end")
        l.scope.cancel()
    }

    @Test fun nextEntryWalksTheChaptersInOrder() = runBlocking<Unit> {
        val l = graph()
        assertEquals("c2", l.seriesRepository.nextEntry(SOURCE, ref(1, 1.0), "c1")!!.id)
        assertEquals("c10", l.seriesRepository.nextEntry(SOURCE, ref(1, 2.0), "c2")!!.id)
        assertEquals("c10.5", l.seriesRepository.nextEntry(SOURCE, ref(2, 10.0), "c10")!!.id)
        l.scope.cancel()
    }

    @Test fun readingModeFollowsPerWorkThenSourceThenGlobal() {
        val pick = ReadingMode.VERTICAL
        val hint = ReadingMode.PAGED_RTL
        val global = ReadingMode.PAGED_LTR
        assertEquals(pick, effectiveReadingMode(pick, hint, global))
        assertEquals(hint, effectiveReadingMode(null, hint, global))
        assertEquals(global, effectiveReadingMode(null, null, global))
        assertEquals(pick, effectiveReadingMode(pick, null, global))
    }

    @Test fun readingModeFlowReactsToThePrefs() = runBlocking<Unit> {
        val l = graph()
        assertEquals(ReadingModePref.default, l.workReader.readingMode(SOURCE, "cm", null).first())
        assertEquals(ReadingMode.PAGED_RTL, l.workReader.readingMode(SOURCE, "cm", ReadingMode.PAGED_RTL).first())
        l.prefs.set(ReadingModePref, ReadingMode.VERTICAL)
        assertEquals(ReadingMode.VERTICAL, l.workReader.readingMode(SOURCE, "cm", null).first())
        assertEquals(ReadingMode.PAGED_RTL, l.workReader.readingMode(SOURCE, "cm", ReadingMode.PAGED_RTL).first(), "the source's hint beats the global default")
        l.prefs.set(workReadingModePref(SOURCE, "cm"), ReadingMode.PAGED_LTR)
        assertEquals(ReadingMode.PAGED_LTR, l.workReader.readingMode(SOURCE, "cm", ReadingMode.PAGED_RTL).first(), "the work's own pick beats the hint")
        assertEquals(ReadingMode.VERTICAL, l.workReader.readingMode(SOURCE, "other", null).first(), "another work keeps the global default")
        l.scope.cancel()
    }

    @Test fun aWorkFollowsTheReaderDefaultsUntilItPicksItsOwn() = runBlocking<Unit> {
        val l = graph()
        assertEquals(PageFit.SCREEN, l.workReader.setting(PageFitPref, SOURCE, "cm").first())
        l.prefs.set(PageFitPref, PageFit.WIDTH)
        assertEquals(PageFit.WIDTH, l.workReader.setting(PageFitPref, SOURCE, "cm").first(), "a work with no pick follows the default")
        l.prefs.set(workReaderPref(PageFitPref, SOURCE, "cm"), PageFit.HEIGHT)
        assertEquals(PageFit.HEIGHT, l.workReader.setting(PageFitPref, SOURCE, "cm").first(), "the work's pick beats the default")
        assertEquals(PageFit.WIDTH, l.workReader.setting(PageFitPref, SOURCE, "other").first(), "another work keeps the default")
        l.prefs.set(PageFitPref, PageFit.ORIGINAL)
        assertEquals(PageFit.HEIGHT, l.workReader.setting(PageFitPref, SOURCE, "cm").first(), "a new default leaves the work's pick")
        l.scope.cancel()
    }

    @Test fun resettingAWorkDropsEveryPickItHolds() = runBlocking<Unit> {
        val l = graph()
        assertFalse(l.workReader.overridden(SOURCE, "cm").first())
        l.prefs.set(workReaderPref(SkipReadPref, SOURCE, "cm"), true)
        l.prefs.set(workReadingModePref(SOURCE, "cm"), ReadingMode.VERTICAL)
        l.prefs.set(workReaderPref(ReaderBackgroundPref, SOURCE, "other"), ReaderBackground.WHITE)
        assertTrue(l.workReader.overridden(SOURCE, "cm").first())
        l.workReader.reset(SOURCE, "cm")
        assertFalse(l.workReader.overridden(SOURCE, "cm").first())
        assertEquals(SkipReadPref.default, l.workReader.setting(SkipReadPref, SOURCE, "cm").first())
        assertEquals(ReadingModePref.default, l.workReader.readingMode(SOURCE, "cm", null).first())
        assertEquals(ReaderBackground.WHITE, l.workReader.setting(ReaderBackgroundPref, SOURCE, "other").first(), "another work keeps its pick")
        l.scope.cancel()
    }

    @Test fun aWorkPickIsStoredUnderTheWorkAndSynced() {
        val p = workReaderPref(PageGapPref, SOURCE, "cm")
        assertEquals("reader.work.$SOURCE.cm.gap", p.key)
        assertEquals(PrefScope.SYNCED, p.scope)
        assertNull(p.default)
        assertEquals(PageGap.LARGE, p.decode(p.encode(PageGap.LARGE)))
        assertFailsWith<IllegalArgumentException> { workReaderPref(ReadingModePref, SOURCE, "cm") }
    }

    @Test fun skippingReadChaptersGoesAcrossVolumes() = runBlocking<Unit> {
        val l = graph()
        l.history.recordPageProgress(chapter("c2", 1, 2.0), 4, 5)
        assertEquals("c10", l.seriesRepository.readerNext(SOURCE, ref(1, 1.0), "c1", skipRead = true)!!.id, "c2 was read to its last page")
        l.history.recordPageProgress(chapter("c10", 2, 10.0), 0, 8)
        assertEquals("c10", l.seriesRepository.readerNext(SOURCE, ref(1, 1.0), "c1", skipRead = true)!!.id, "a chapter only started is not skipped")
        l.history.recordPageProgress(chapter("c10", 2, 10.0), 7, 8)
        l.history.recordPageProgress(chapter("c10.5", 2, 10.5), 2, 3)
        assertNull(l.seriesRepository.readerNext(SOURCE, ref(1, 1.0), "c1", skipRead = true), "every later chapter is finished")
        l.scope.cancel()
    }

    @Test fun tapZonesFollowTheReadingDirection() {
        val xs = listOf(0.1f, 0.5f, 0.9f)
        assertEquals(listOf(TapAction.PREVIOUS, TapAction.MENU, TapAction.NEXT), xs.map { tapAction(TapZones.EDGES, ReadingMode.PAGED_LTR, it, 0.5f) })
        assertEquals(listOf(TapAction.NEXT, TapAction.MENU, TapAction.PREVIOUS), xs.map { tapAction(TapZones.EDGES, ReadingMode.PAGED_RTL, it, 0.5f) })
        assertEquals(listOf(TapAction.NEXT, TapAction.MENU, TapAction.PREVIOUS), xs.map { tapAction(TapZones.INVERTED, ReadingMode.PAGED_LTR, it, 0.5f) })
        assertEquals(listOf(TapAction.MENU, TapAction.MENU, TapAction.MENU), xs.map { tapAction(TapZones.OFF, ReadingMode.PAGED_LTR, it, 0.5f) })
    }

    @Test fun verticalTapZonesAreTheTopAndBottomThirds() {
        assertEquals(TapAction.PREVIOUS, tapAction(TapZones.EDGES, ReadingMode.VERTICAL, 0.9f, 0.1f))
        assertEquals(TapAction.MENU, tapAction(TapZones.EDGES, ReadingMode.VERTICAL, 0.1f, 0.5f), "the sides do nothing in a column")
        assertEquals(TapAction.NEXT, tapAction(TapZones.EDGES, ReadingMode.VERTICAL, 0.5f, 0.9f))
        assertEquals(TapAction.PREVIOUS, tapAction(TapZones.INVERTED, ReadingMode.VERTICAL, 0.5f, 0.9f))
    }

    @Test fun missingChaptersCountsTheWholeNumbersBetween() {
        assertEquals(0, missingChapters(1.0, 2.0))
        assertEquals(1, missingChapters(3.0, 5.0))
        assertEquals(1, missingChapters(12.5, 14.0))
        assertEquals(0, missingChapters(12.0, 12.5))
        assertEquals(0, missingChapters(10.0, 1.0), "the numbering restarts")
        assertEquals(0, missingChapters(null, 5.0))
    }
}
