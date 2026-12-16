package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testReaderViewModel
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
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
        made.forEach { it.viewModelScope.cancel() }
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

    private fun seededGraph(code: String = comic): TestGraph {
        val lib = testGraph()
        val mb = """{"id":"$SRC","name":"R","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["r.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("r.test")) }
        return lib
    }

    private fun chapter(n: Int) = PlayItem(SRC, "c$n", ContentType.COMIC, "Chapter $n", "https://r.test/c$n", entry = EntryRef("w", "Work", "v1", 1, n.toDouble()))

    private val loose = PlayItem(SRC, "c1", ContentType.COMIC, "Chapter 1", "https://r.test/c1")

    private fun TestScope.viewModel(lib: TestGraph, item: PlayItem, startPage: Int? = null): ReaderViewModel = testReaderViewModel(lib, item, startPage).also { vm ->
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

    @Test fun aStartPageWinsOverHistory() = runTest {
        val lib = seededGraph()
        lib.history.recordPageProgress(chapter(1), 1, 5)
        val ready = assertIs<ChapterLoad.Ready>(viewModel(lib, chapter(1), startPage = 2).uiState.first { it.load !is ChapterLoad.Loading }.load)
        assertEquals(2, ready.start)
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

    @Test fun theWorkAndTheChaptersAroundItAreLookedUp() = runTest {
        val state = viewModel(seededGraph(), chapter(2)).uiState.first { it.around.known && it.series != null && it.mode != null }
        assertEquals("Work", state.series?.title)
        assertEquals("c1", state.around.previous?.itemId)
        assertEquals("c3", state.around.next?.itemId)
    }

    @Test fun aChapterOutsideAWorkNeedsNoLookups() = runTest {
        val state = viewModel(seededGraph(), loose).uiState.first { it.mode != null }
        assertTrue(state.around.known)
        assertNull(state.around.previous)
        assertNull(state.around.next)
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
        const val POLL_MILLIS = 20L
    }
}
