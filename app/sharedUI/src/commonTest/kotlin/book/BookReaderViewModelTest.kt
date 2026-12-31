package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WalkUnfinishedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.Lookup
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.Neighbour
import io.gitlab.marcosfariasdev.tyba.sharedui.testBookReaderViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** BookReaderViewModel over a test library (docs/reader.md): opening the book, its bookmarks and highlights, the place it keeps and the work's settings. */
@OptIn(ExperimentalCoroutinesApi::class)
class BookReaderViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val book = PlayItem(LOCAL_SOURCE, "h1", ContentType.BOOK, "Book", "u")

    private fun TestGraph.withBook(): TestGraph = also {
        localBooks.file(book.itemId).toFile().writeBytes(testEpub(chapters = listOf("c1.xhtml" to "<p>First chapter</p>", "c2.xhtml" to "<p>Second chapter</p>")))
    }

    private fun TestScope.viewModel(graph: TestGraph, item: PlayItem = book, series: SeriesRepository = graph.seriesRepository): BookReaderViewModel = testBookReaderViewModel(graph, item, series).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    // why: the background scope and the database write on threads of their own, so the test waits in real time for what they leave
    private suspend fun eventually(dispatcher: CoroutineDispatcher = Dispatchers.Default, check: suspend () -> Boolean) = withContext(dispatcher) {
        withTimeout(WAIT_MILLIS) { while (!check()) delay(POLL_MILLIS) }
    }

    @Test fun opensWhereHistoryLeftTheBook() = runTest {
        val graph = testGraph().withBook()
        graph.history.recordBookProgress(book, 12, 40, atEnd = false)
        val load = assertIs<BookReaderLoad.Ready>(viewModel(graph).open(start = null, watchStart = null))
        assertEquals(12, load.startOffset)
        load.book.close()
    }

    @Test fun aSessionPlaceWinsOverTheStartAndHistory() = runTest {
        val graph = testGraph().withBook()
        val load = assertIs<BookReaderLoad.Ready>(viewModel(graph).open(start = 3, watchStart = ReaderPosition(1, 2)))
        assertTrue(load.startOffset > 3, "the second chapter's place, not the start")
        load.book.close()
    }

    @Test fun aBookNotOnThisDeviceSaysSo() = runTest {
        assertIs<BookReaderLoad.NotOnDevice>(viewModel(testGraph()).open(start = null, watchStart = null))
    }

    @Test fun aBookmarkTogglesOnAndOff() = runTest {
        val vm = viewModel(testGraph())
        vm.toggleBookmark(10, 100)
        assertEquals(1, vm.uiState.first { it.bookmarks.isNotEmpty() }.bookmarks.size)
        vm.toggleBookmark(10, 100)
        vm.uiState.first { it.bookmarks.isEmpty() }
    }

    @Test fun aHighlightIsAddedNotedRecolouredAndDeleted() = runTest {
        val vm = viewModel(testGraph())
        vm.addHighlight(0, 5, "First", BookHighlightColor.YELLOW)
        val id = vm.uiState.first { it.highlights.isNotEmpty() }.highlights.single().id
        vm.setHighlightNote(id, "A note")
        vm.uiState.first { it.highlights.singleOrNull()?.note == "A note" }
        vm.setHighlightColor(id, BookHighlightColor.BLUE)
        vm.uiState.first { it.highlights.singleOrNull()?.color == BookHighlightColor.BLUE }
        vm.deleteHighlight(id)
        vm.uiState.first { it.highlights.isEmpty() }
    }

    @Test fun thePlaceKeptOnLeavingLandsInHistory() = runTest {
        val graph = testGraph()
        viewModel(graph).keepProgress(20, 40, atEnd = false)
        eventually { graph.history.resumeOffset(book) == 20 }
    }

    @Test fun readingKeepsTheScreenOn() = runTest {
        val graph = testGraph()
        val vm = viewModel(graph)
        vm.setReading(true)
        assertTrue(graph.device.reading.value)
        vm.setReading(false)
        assertFalse(graph.device.reading.value)
    }

    @Test fun aBookOnThisDeviceHasNoNextEntry() = runTest {
        assertEquals(Neighbour(lookup = Lookup.KNOWN), viewModel(testGraph()).uiState.first { it.next.lookup != Lookup.LOOKING }.next)
    }

    @Test fun aNextEntryNotFoundYetIsNotTheEndOfTheBook() = runTest {
        val graph = testGraph()
        var answer: (further: Boolean) -> Item = { if (it) error("offline") else throw WalkUnfinishedException() }
        val series = object : SeriesRepository by graph.seriesRepository {
            override suspend fun readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean, further: Boolean): Item = answer(further)
        }
        val vm = viewModel(graph, PlayItem("s", "e1", ContentType.BOOK, "Entry 1", "u", entry = EntryRef("w", "Work", "v1")), series)
        assertEquals(Lookup.PAUSED, vm.uiState.first { it.next.lookup != Lookup.LOOKING }.next.lookup)
        vm.lookNext()
        vm.uiState.first { it.next.lookup == Lookup.FAILED }
        answer = { Item("e2", ContentType.BOOK, "Entry 2", "u") }
        vm.lookNext()
        assertEquals("e2", vm.uiState.first { it.next.item != null }.next.item?.itemId)
    }

    @Test fun useDefaultsDropsTheWorksOwnSettings() = runTest {
        val graph = testGraph()
        val inWork = PlayItem("s", "e1", ContentType.BOOK, "Entry 1", "u", entry = EntryRef("w", "Work"))
        val vm = viewModel(graph, inWork)
        graph.prefs.set(workReaderPref(BookTextSizePref, "s", "w"), 20)
        vm.uiState.first { it.overridden }
        vm.useDefaults()
        vm.uiState.first { !it.overridden }
        assertNull(graph.prefs.pref(workReaderPref(BookTextSizePref, "s", "w")).first())
    }

    private companion object {
        const val WAIT_MILLIS = 10_000L
        const val POLL_MILLIS = 20L
    }
}
