package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.OpenedChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WalkUnfinishedException
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testReaderViewModel
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "r.ext"

/** ReaderViewModel over a library with a comic extension (docs/reader.md): the chapter's pages and start, its neighbours, its bookmarks and the page written to history. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    // why: one volume of three chapters with five pages each, so no page a test writes is the last one, which would finish the chapter; noPages has no pages() at all
    private val comic = """
const ch = (n) => ({ id: "c" + n, type: "comic", title: "Chapter " + n, url: "https://r.test/c" + n,
  entry: { seriesId: "w", seriesTitle: "Work", sectionId: "v1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Work", url: "https://r.test/w", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 } ] }; },
  async section(seriesId, sectionId) { return { items: [ch(1), ch(2), ch(3)] }; },
  async pages(itemId) { return { images: [1, 2, 3, 4, 5].map((p) => ({ url: "https://r.test/" + itemId + "/" + p + ".png" })) }; } };"""

    private val noPages = """globalThis.extension = { async series(id) { return { id, title: "Work", url: "https://r.test/w", type: "comic", sections: [] }; } };"""

    // why: chapter 2 has two groups in English and a Portuguese release; chapter 3 has none in English, and chapter 4 none the source can open; the page after "broken" fails
    private val releases = """
const ch = (n, id, language, group, extra = {}) => ({ id, type: "comic", title: "Chapter " + n, url: "https://r.test/" + id, language, group,
  entry: { seriesId: "w", seriesTitle: "Work", sectionId: "v1", section: 1, number: n }, ...extra });
globalThis.extension = {
  async series(id) { return { id, title: "Work", url: "https://r.test/w", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (cursor === "broken") throw new Error("offline");
    return { items: [ch(1, "c1a", "en", "A"), ch(1, "c1b", "en", "B"), ch(1, "c1pt", "pt-BR", "B"), ch(2, "c2a", "en", "A"), ch(2, "c2pt", "pt-BR", "B"), ch(2, "c2b", "en", "B"),
      ch(3, "c3fr", "fr", "C"), ch(3, "c3pt", "pt-BR", "A"), ch(4, "c4", "en", "A", { unavailable: "Licensed" })], nextCursor: "broken" };
  } };"""

    // why: a volume whose pages never end, one chapter a page
    private val endless = """
globalThis.extension = {
  async series(id) { return { id, title: "Work", url: "https://r.test/w", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    const n = cursor ? Number(cursor) : 1;
    return { items: [{ id: "c" + n, type: "comic", title: "Chapter " + n, url: "https://r.test/c" + n, entry: { seriesId: "w", seriesTitle: "Work", sectionId: "v1", section: 1, number: n } }], nextCursor: String(n + 1) };
  } };"""

    private suspend fun TestScope.listed(code: String, id: String): List<String> {
        val lib = seededGraph(code)
        lib.prefs.set(ReadingLanguagesPref, "en,pt")
        return viewModel(lib, chapter(1).copy(itemId = id)).chapters().items.map { it.itemId }
    }

    private fun seededGraph(code: String = comic): TestGraph {
        val lib = testGraph()
        val mb = """{"id":"$SRC","name":"R","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["r.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("r.test")) }
        return lib
    }

    private fun chapter(n: Int) = PlayItem(SRC, "c$n", ContentType.COMIC, "Chapter $n", "https://r.test/c$n", entry = EntryRef("w", "Work", "v1", 1, n.toDouble()))

    private val loose = PlayItem(SRC, "c1", ContentType.COMIC, "Chapter 1", "https://r.test/c1")

    private fun TestScope.viewModel(lib: TestGraph, item: PlayItem, startPage: Int? = null, series: SeriesRepository = lib.seriesRepository): ReaderViewModel = testReaderViewModel(lib, item, startPage, series).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    // why: history is written on the database's own threads, so the test waits for it in real time
    private suspend fun TestGraph.waitForResumePage(item: PlayItem, page: Int, dispatcher: CoroutineDispatcher = Dispatchers.Default) = withContext(dispatcher) {
        withTimeout(WAIT_MILLIS) { while (history.resumePage(item) != page) delay(POLL_MILLIS) }
    }

    @Test fun theChapterOpensWhereHistoryLeftIt() = runTest {
        val lib = seededGraph()
        lib.history.recordPageProgress(chapter(1), 1, 5)
        val ready = assertIs<ChapterLoad.Ready>(viewModel(lib, chapter(1)).uiState.first { it.load !is ChapterLoad.Loading }.load)
        assertEquals(5, ready.pages.images.size)
        assertEquals(1, ready.start)
    }

    @Test fun thePagesOfAnExtensionMayBeKept() = runTest {
        val lib = seededGraph()
        assertTrue(assertIs<ChapterLoad.Ready>(viewModel(lib, chapter(1)).uiState.first { (it.load as? ChapterLoad.Ready)?.mayKeep == true }.load).mayKeep)
    }

    @Test fun aStartPageWinsOverHistory() = runTest {
        val lib = seededGraph()
        lib.history.recordPageProgress(chapter(1), 1, 5)
        val ready = assertIs<ChapterLoad.Ready>(viewModel(lib, chapter(1), startPage = 2).uiState.first { it.load !is ChapterLoad.Loading }.load)
        assertEquals(2, ready.start)
    }

    @Test fun aChapterThatComesWholeTellsHowMuchIsHereAndClosesWithTheReader() = runTest {
        val lib = seededGraph()
        val rest = CompletableDeferred<Unit>()
        val closed = MutableStateFlow(false)
        val whole = object : SeriesRepository by lib.seriesRepository {
            override suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit): OpenedChapter {
                onProgress(42, 100)
                rest.await()
                return OpenedChapter(Pages(listOf(PageImage("file:///1.jpg")))) { closed.value = true }
            }
        }
        val vm = viewModel(lib, loose, series = whole)
        vm.uiState.first { it.load == ChapterLoad.Loading(42) }
        rest.complete(Unit)
        vm.uiState.first { it.load is ChapterLoad.Ready }
        assertFalse(closed.value)
        ViewModelStore().apply { put("reader", vm) }.clear()
        closed.first { it }
    }

    @Test fun aSourceWithoutPagesCannotOpenTheChapter() = runTest {
        val vm = viewModel(seededGraph(noPages), chapter(1))
        assertEquals(ChapterLoad.Unsupported, vm.uiState.first { it.load !is ChapterLoad.Loading }.load)
    }

    @Test fun aFailedLoadIsShownAndRetried() = runTest {
        // why: no extension is installed for this source, so the call is rejected
        val vm = viewModel(testGraph(), chapter(1))
        assertIs<ChapterLoad.Failed>(vm.uiState.first { it.load !is ChapterLoad.Loading }.load)
        vm.retry()
        assertIs<ChapterLoad.Failed>(vm.uiState.first { it.load !is ChapterLoad.Loading }.load)
    }

    // why: a signed address, a new one each time the source is asked
    private val signed = comic.replace("async pages(itemId) { return", "async pages(itemId) { const n = Number(store.get(\"asked\") || 0) + 1; store.set(\"asked\", String(n)); return")
        .replace("\"https://r.test/\" + itemId + \"/\"", "\"https://r.test/\" + itemId + \"/\" + n + \"-\"")

    private fun ReaderViewModel.firstUrl(): String? = (uiState.value.load as? ChapterLoad.Ready)?.pages?.images?.first()?.url

    @Test fun aFailedPageAsksTheSourceForTheAddressesAgain() = runTest {
        val vm = viewModel(seededGraph(signed), chapter(1))
        vm.uiState.first { it.load is ChapterLoad.Ready }
        assertEquals("https://r.test/c1/1-1.png", vm.firstUrl())
        vm.renewPages()
        vm.uiState.first { vm.firstUrl() == "https://r.test/c1/2-1.png" }
    }

    @Test fun aSourceThatFailsToAnswerAgainKeepsThePagesItGave() = runTest {
        // why: it answers once and then is offline
        val once = signed.replace("store.set(\"asked\", String(n));", "store.set(\"asked\", String(n)); if (n > 1) throw new Error(\"offline\");")
        val vm = viewModel(seededGraph(once), chapter(1))
        vm.uiState.first { it.load is ChapterLoad.Ready }
        vm.renewPages()
        assertEquals("https://r.test/c1/1-1.png", vm.firstUrl())
    }

    @Test fun theWorkAndTheChaptersAroundItAreLookedUp() = runTest {
        val state = viewModel(seededGraph(), chapter(2)).uiState.first { it.around.looked && it.series != null && it.mode != null }
        assertEquals("Work", state.series?.title)
        assertEquals("c1", state.around.previous?.itemId)
        assertEquals("c3", state.around.next?.itemId)
    }

    private val Around.looked: Boolean get() = before.lookup != Lookup.LOOKING && after.lookup != Lookup.LOOKING

    /** [real], where the chapters beside the open one are what [previous] and [next] say; each gets whether it may go on past the pages near it. */
    private class Beside(real: SeriesRepository, val previous: suspend (further: Boolean) -> Item?, val next: suspend (further: Boolean) -> Item?) : SeriesRepository by real {
        override suspend fun readerPrevious(source: String, ref: EntryRef, currentId: String, further: Boolean): Item? = previous(further)
        override suspend fun readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean, further: Boolean): Item? = next(further)
    }

    private fun item(n: Int) = Item("c$n", ContentType.COMIC, "Chapter $n", "https://r.test/c$n")

    @Test fun aChapterFarIntoItsVolumeHasBothNeighbours() = runTest {
        val around = viewModel(seededGraph(endless), chapter(30)).uiState.first { it.around.looked }.around
        assertEquals("c29" to "c31", around.previous?.itemId to around.next?.itemId)
    }

    @Test fun aLookupThatStoppedIsNotTheFirstChapterAndGoesOnWhenAsked() = runTest {
        val lib = seededGraph()
        val vm = viewModel(lib, chapter(2), series = Beside(lib.seriesRepository, { further -> if (further) item(1) else throw WalkUnfinishedException() }) { item(3) })
        assertEquals(Lookup.PAUSED, vm.uiState.first { it.around.looked }.around.before.lookup)
        vm.lookPrevious()
        val around = vm.uiState.first { it.around.looked && it.around.previous != null }.around
        assertEquals("c1" to "c3", around.previous?.itemId to around.next?.itemId)
    }

    @Test fun aLookupThatFailedIsNotTheEndAndIsTriedAgain() = runTest {
        val lib = seededGraph()
        var offline = true
        val vm = viewModel(lib, chapter(2), series = Beside(lib.seriesRepository, { item(1) }) { if (offline) error("offline") else item(3) })
        val failed = vm.uiState.first { it.around.looked }.around
        assertEquals(Neighbour(lookup = Lookup.FAILED), failed.after)
        assertEquals("c1", failed.previous?.itemId)
        vm.lookNext()
        assertEquals(Neighbour(lookup = Lookup.FAILED, tries = 1), vm.uiState.first { it.around.looked && it.around.after.tries == 1 }.around.after, "told apart from the first failure")
        offline = false
        vm.lookNext()
        assertEquals("c3", vm.uiState.first { it.around.next != null }.around.next?.itemId)
    }

    @Test fun theListOpensWithThePageTheLookupsRead() = runTest {
        // why: each title says which request of the source gave it
        val counted = endless.replace("globalThis", "let asked = 0;\nglobalThis").replace("\"Chapter \" + n", "\"Request \" + ++asked")
        val vm = viewModel(seededGraph(counted), chapter(30))
        vm.uiState.first { it.around.looked }
        val first = vm.chapters().items.first()
        assertEquals("c1" to "Request 1", first.itemId to first.title)
    }

    @Test fun leavingTheChapterStopsItsLookups() = runTest {
        val lib = seededGraph()
        val started = List(2) { CompletableDeferred<Unit>() }
        val stopped = List(2) { CompletableDeferred<Unit>() }
        suspend fun endlessly(side: Int): Nothing = try {
            started[side].complete(Unit)
            awaitCancellation()
        } finally {
            stopped[side].complete(Unit)
        }
        val vm = testReaderViewModel(lib, chapter(2), series = Beside(lib.seriesRepository, { endlessly(0) }) { endlessly(1) }).also { made += it }
        val screen = backgroundScope.launch { vm.uiState.collect {} }
        started.awaitAll()
        assertTrue(stopped.none { it.isCompleted })
        screen.cancel()
        advanceTimeBy(LEFT_MILLIS)
        runCurrent()
        // why: a lookup runs on the thread that answered the database and says it started before it suspends, so its cancellation can still be on its way
        // there. The thread is blocked for it, since a suspension would let the virtual clock run on to a stop that comes later than the one asserted
        runBlocking { withTimeout(WAIT_MILLIS) { stopped.awaitAll() } }
    }

    @Test fun aChapterOutsideAWorkNeedsNoLookups() = runTest {
        val state = viewModel(seededGraph(), loose).uiState.first { it.mode != null && it.around.looked }
        assertEquals(Around(Neighbour(lookup = Lookup.KNOWN), Neighbour(lookup = Lookup.KNOWN)), state.around)
        assertNull(state.series)
    }

    @Test fun thePageIsWrittenOnceItHasStayed() = runTest {
        val lib = seededGraph()
        val vm = viewModel(lib, chapter(1))
        vm.uiState.first { it.load is ChapterLoad.Ready }
        vm.seen(1)
        vm.seen(2)
        advanceTimeBy(SETTLE_MILLIS)
        lib.waitForResumePage(chapter(1), 2)
    }

    @Test fun leavingWritesThePageAtOnce() = runTest {
        val lib = seededGraph()
        val vm = viewModel(lib, chapter(1))
        vm.uiState.first { it.load is ChapterLoad.Ready }
        vm.leave(1)
        lib.waitForResumePage(chapter(1), 1)
    }

    @Test fun theChaptersStayWithTheLanguageThenTheGroupBeingRead() = runTest {
        assertEquals(listOf("c1b", "c2b", "c3pt"), listed(releases, "c1b"), "group B, then the reading order where nothing is in English")
        assertEquals(listOf("c1a", "c2a", "c3pt"), listed(releases, "c1a"))
        assertEquals(listOf("c1pt", "c2pt", "c3pt"), listed(releases, "c1pt"))
    }

    private fun ReaderChapterList.ids() = items.map { it.itemId }

    @Test fun theChaptersThatArrivedAreListedWhenALaterPageFails() = runTest {
        val lib = seededGraph(releases)
        lib.prefs.set(ReadingLanguagesPref, "en,pt")
        val vm = viewModel(lib, chapter(1).copy(itemId = "c1a"))
        assertEquals(ChapterListEnd.MORE, vm.chapters().end)
        val more = vm.chapters(further = true)
        assertEquals(3, more.items.size)
        assertEquals(ChapterListEnd.FAILED, more.end)
    }

    @Test fun theChaptersAroundKeepTheNamedSourceBeingRead() = runTest {
        val vm = viewModel(seededGraph(), chapter(2).copy(sourceId = "calm"))
        assertEquals(listOf("calm", "calm", "calm"), vm.chapters().items.map { it.sourceId })
        assertEquals("calm", vm.uiState.first { it.around.looked }.around.after.item?.sourceId)
    }

    @Test fun theListLoadsOnlyAsFarAsTheOpenChapterAndThenAPageMore() = runTest {
        val vm = viewModel(seededGraph(endless), chapter(12))
        val list = vm.chapters()
        assertEquals((1..12).map { "c$it" }, list.ids())
        assertEquals(true to ChapterListEnd.MORE, list.reached to list.end)
        assertEquals(12, vm.chapters().items.size, "opened again, it asks for nothing")
        assertEquals((1..13).map { "c$it" }, vm.chapters(further = true).ids())
    }

    @Test fun aChapterFarIntoItsVolumeIsReachedAFewPagesAtATime() = runTest {
        val vm = viewModel(seededGraph(endless), chapter(30))
        val list = vm.chapters()
        assertEquals(CHAPTER_PAGES, list.items.size)
        assertEquals(false to ChapterListEnd.PAUSED, list.reached to list.end)
        assertEquals(list, vm.chapters(), "opened again, it waits for a press")
        val further = vm.chapters(further = true)
        assertEquals((1..30).map { "c$it" }, further.ids())
        assertEquals(true to ChapterListEnd.MORE, further.reached to further.end)
    }

    @Test fun aVolumeOfOnePageIsAllThere() = runTest {
        assertEquals(ReaderChapterList(viewModel(seededGraph(), chapter(2)).chapters().items, reached = true, ChapterListEnd.ALL), viewModel(seededGraph(), chapter(2)).chapters())
        assertEquals(ReaderChapterList(emptyList(), reached = false, ChapterListEnd.ALL), viewModel(seededGraph(), loose).chapters())
    }

    @Test fun aBookmarkIsToggledOnThePage() = runTest {
        val vm = viewModel(seededGraph(), chapter(1))
        vm.toggleBookmark(2)
        assertEquals(listOf(2L), vm.uiState.first { it.marks.isNotEmpty() }.marks.map { it.positionMillis })
        vm.toggleBookmark(2)
        vm.uiState.first { it.marks.isEmpty() }
    }

    @Test fun useDefaultsDropsTheWorksOwnSettings() = runTest {
        val lib = seededGraph()
        val vm = viewModel(lib, chapter(1))
        lib.prefs.set(workReaderPref(SkipReadPref, SRC, "w"), true)
        vm.uiState.first { it.overridden }
        vm.resetToDefaults()
        vm.uiState.first { !it.overridden }
        assertNull(lib.prefs.pref(workReaderPref(SkipReadPref, SRC, "w")).first())
    }

    @Test fun theReadingFlagFollowsTheReader() = runTest {
        val lib = seededGraph()
        val vm = viewModel(lib, chapter(1))
        vm.setReading(true)
        assertTrue(lib.device.reading.value)
        vm.setReading(false)
        assertFalse(lib.device.reading.value)
    }

    @Test fun theNextChaptersPagesCanBeFetchedAhead() = runTest {
        assertNotNull(viewModel(seededGraph(), chapter(1)).pagesOf(chapter(2)))
        assertNull(viewModel(seededGraph(noPages), chapter(1)).pagesOf(chapter(2)))
    }

    private companion object {
        // why: past the reader's wait before it writes a page
        const val SETTLE_MILLIS = 700L
        const val WAIT_MILLIS = 10_000L

        // why: past the time the state goes on after its screen is gone
        const val LEFT_MILLIS = 6_000L

        /** The pages one ask reads at most. */
        const val CHAPTER_PAGES = 20
        const val POLL_MILLIS = 20L
    }
}
