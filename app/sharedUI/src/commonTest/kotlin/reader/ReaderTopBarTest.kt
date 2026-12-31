package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.waitUntilExactlyOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.OpenedChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReaderScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testAppModule
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val SRC = "bar.ext"

private const val MANIFEST = """{"id":"$SRC","name":"Bar","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["bar.test"],"capabilities":["detail"]}"""

private const val BUNDLE = """
globalThis.extension = {
  async book(id) {
    if (id === "broken") throw new Error("the book is broken");
    await http.get("https://bar.test/" + id);
    return { html: "<p>Text</p>" };
  }
};"""

/** The bar tagged [tag] is as tall as a bar and does not cover the window, so the message or the spinner under it stays in sight. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.assertBarLeavesThePage(tag: String) {
    val bar = onNodeWithTag(tag).fetchSemanticsNode().size.height
    val window = onRoot().fetchSemanticsNode().size.height
    assertTrue(bar in 1..window / 4, "$tag is $bar px of the window's $window px")
}

/** [real], where a chapter has its one page at once and its work's header never comes. */
private class NoHeader(real: SeriesRepository) : SeriesRepository by real {
    var pagesGiven = false
        private set

    override suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit): OpenedChapter {
        pagesGiven = true
        return OpenedChapter(Pages(listOf(PageImage("file:///absent.png"))))
    }

    override suspend fun info(source: String, seriesId: String): SeriesInfo = awaitCancellation()
}

/** docs/reader.md: both readers keep Back and Info in a bar of its own height while there is no page to draw. */
@OptIn(ExperimentalTestApi::class)
class ReaderTopBarTest : UiTest() {
    private lateinit var ui: PlayerUi

    // why: the source's answer waits here, so what is on its way stays so for the whole test
    private val answer = CompletableDeferred<Unit>()
    private val asked = MutableStateFlow(false)

    private fun graph(): TestGraph {
        val http = HttpFetcher { request ->
            asked.value = true
            answer.await()
            HttpResponse(request.url, 200, emptyMap(), "")
        }
        val graph = testFixture { d, clock -> coreTestGraph(db = d, clock = clock, extensionHttp = http) }.graph
        runBlocking { graph.extensions.installUnsigned(parseUnsignedExtension(MANIFEST.encodeToByteArray(), BUNDLE.encodeToByteArray()), approved = setOf("bar.test")) }
        return graph
    }

    private fun ComposeUiTest.openBook(source: String, id: String) {
        val graph = graph()
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                BookReaderScreen(player, WatchControls.None)
            }
        }
        runOnIdle { ui.readingBook = PlayItem(source, id, ContentType.BOOK, "Tides", "https://bar.test/$id") }
        waitForIdle()
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test fun aBookNotOnThisDeviceKeepsItsMessageInSight() = runComposeUiTest(400, 800) {
        openBook(LOCAL_SOURCE, "absent")
        waitFor { shows("book-message") }
        assertBarLeavesThePage("book-top-bar")
        onNodeWithText("Close the reader").assertIsDisplayed()
    }

    @Test fun aMessageInAShortWindowIsUnderTheBar() = runComposeUiTest(800, 320) {
        openBook(LOCAL_SOURCE, "absent")
        waitFor { shows("book-message") }
        assertTrue(onNodeWithTag("book-message").getBoundsInRoot().top >= onNodeWithTag("book-top-bar").getBoundsInRoot().bottom)
    }

    @Test fun aBookThatFailedKeepsItsMessageInSight() = runComposeUiTest(400, 800) {
        openBook(SRC, "broken")
        waitFor { shows("book-message") }
        assertBarLeavesThePage("book-top-bar")
        onNodeWithText("Retry").assertIsDisplayed()
        onNodeWithText("Close the reader").assertIsDisplayed()
    }

    @Test fun aLoadingBookKeepsItsSpinnerInSight() = runComposeUiTest(400, 800) {
        openBook(SRC, "slow")
        waitFor { asked.value }
        assertBarLeavesThePage("book-top-bar")
        runOnIdle { ui.readingBook = null }
        answer.complete(Unit)
    }

    private fun ComposeUiTest.openChapter(graph: TestGraph, series: SeriesRepository, chapter: PlayItem) {
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                val koin = remember { koinApplication { modules(testAppModule(graph, player), module { single<SeriesRepository> { series } }) } }
                DisposableEffect(koin) { onDispose { koin.close() } }
                KoinIsolatedContext(koin) { ReaderScreen(player, WatchControls.None) }
            }
        }
        runOnIdle {
            ui.readingStartPage = 0
            ui.reading = chapter
        }
    }

    private val chapter = PlayItem(SRC, "c1", ContentType.COMIC, "Chapter 1", "https://bar.test/c1", entry = EntryRef("w", "Work", "v1", 1, 1.0))

    @Test fun aChapterThatComesWholeSaysHowMuchIsHereAndWhyItIsRefused() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val file = object : SeriesRepository by graph.seriesRepository {
            override suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit): OpenedChapter {
                onProgress(42, 100)
                answer.await()
                throw ComicRejected(ComicRejection.EMPTY, "no pages")
            }
        }
        openChapter(graph, file, chapter.copy(entry = null))
        waitUntilExactlyOneExists(hasText("Getting the chapter, 42%"), 10_000)
        answer.complete(Unit)
        waitUntilExactlyOneExists(hasText("This file has no pages"), 10_000)
        onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test fun leavingStopsAChapterOnItsWayAndClosesAnOpenOne() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val fetching = MutableStateFlow(0)
        val stopped = MutableStateFlow(0)
        val closed = MutableStateFlow(0)
        val file = object : SeriesRepository by graph.seriesRepository {
            override suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit): OpenedChapter {
                if (itemId == "c1") return OpenedChapter(Pages(listOf(PageImage("file:///absent.png")))) { closed.value++ }
                fetching.value++
                try {
                    awaitCancellation()
                } finally {
                    stopped.value++
                }
            }
        }
        val slow = chapter.copy(itemId = "c2", entry = null)
        openChapter(graph, file, slow)
        waitFor { fetching.value == 1 }
        runOnIdle { ui.reading = null }
        waitFor { stopped.value == 1 }
        runOnIdle { ui.reading = chapter.copy(entry = null) }
        waitFor { shows("reader-bottom-bar") }
        assertEquals(0, closed.value)
        runOnIdle { ui.reading = slow }
        waitFor { closed.value == 1 && fetching.value == 2 }
        runOnIdle { ui.reading = null }
        waitFor { stopped.value == 2 }
        assertEquals(1, closed.value)
    }

    @Test fun aChapterWhoseWorkIsStillUnknownHasItsBar() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val series = NoHeader(graph.seriesRepository)
        openChapter(graph, series, chapter)
        waitFor { series.pagesGiven }
        waitForIdle()
        assertFalse(shows("reader-bottom-bar"), "no page is drawn before the work is known")
        onNodeWithTag("reader-info-open").assertExists()
        assertBarLeavesThePage("reader-top-bar")
    }
}
