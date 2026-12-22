package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReaderScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val SRC = "bar.ext"

private const val MANIFEST = """{"id":"$SRC","name":"Bar","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["bar.test"],"capabilities":["detail"]}"""

private const val BUNDLE = """
globalThis.extension = {
  async series(id) { await http.get("https://bar.test/" + id); return { id, title: "Work", url: "https://bar.test/w", type: "comic", sections: [] }; },
  async pages(itemId) { return { images: [{ url: "https://bar.test/" + itemId + "/1.png" }] }; },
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

/** docs/reader.md: both readers keep Back and Info in a bar of its own height while there is no page to draw. */
@OptIn(ExperimentalTestApi::class)
class ReaderTopBarTest : UiTest() {
    private lateinit var ui: PlayerUi

    // why: the source's answer waits here, so what is on its way stays so for the whole test
    private val answer = CompletableDeferred<Unit>()
    private val asked = MutableStateFlow(false)
    private val pagesRead = MutableStateFlow(false)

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

    private fun ComposeUiTest.waitForMessage() {
        // why: the open runs on the IO dispatcher, so the message arrives on a real thread
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithTag("book-message").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aBookNotOnThisDeviceKeepsItsMessageInSight() = runComposeUiTest(400, 800) {
        openBook(LOCAL_SOURCE, "absent")
        waitForMessage()
        assertBarLeavesThePage("book-top-bar")
        onNodeWithText("Close the reader").assertIsDisplayed()
    }

    @Test fun aBookThatFailedKeepsItsMessageInSight() = runComposeUiTest(400, 800) {
        openBook(SRC, "broken")
        waitForMessage()
        assertBarLeavesThePage("book-top-bar")
        onNodeWithText("Retry").assertIsDisplayed()
        onNodeWithText("Close the reader").assertIsDisplayed()
    }

    @Test fun aLoadingBookKeepsItsSpinnerInSight() = runComposeUiTest(400, 800) {
        openBook(SRC, "slow")
        waitUntil(timeoutMillis = 20_000) { asked.value }
        assertBarLeavesThePage("book-top-bar")
        runOnIdle { ui.readingBook = null }
        answer.complete(Unit)
    }

    @Test fun aMessageInAShortWindowIsUnderTheBar() = runComposeUiTest(800, 320) {
        openBook(LOCAL_SOURCE, "absent")
        waitForMessage()
        assertTrue(onNodeWithTag("book-message").getBoundsInRoot().top >= onNodeWithTag("book-top-bar").getBoundsInRoot().bottom)
    }

    /** The graph's own repository, which says in [pagesRead] once a chapter's pages are handed to whoever asked. */
    private inner class Watched(private val real: SeriesRepository) : SeriesRepository by real {
        override suspend fun chapterPages(source: String, itemId: String, forDownload: Boolean): Pages = real.chapterPages(source, itemId, forDownload).also { pagesRead.value = true }
    }

    @Test fun aChapterWhoseWorkIsStillUnknownHasItsBar() = runComposeUiTest(400, 800) {
        val graph = graph()
        val watched = Watched(graph.koin.get())
        graph.koin.loadModules(listOf(module { single<SeriesRepository> { watched } }))
        // why: read once before the reader opens, the pages come from the cache and are there while the work's header is still on its way
        runBlocking { watched.chapterPages(SRC, "c1") }
        pagesRead.value = false
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                ReaderScreen(player, WatchControls.None)
            }
        }
        runOnIdle {
            ui.readingStartPage = 0
            ui.reading = PlayItem(SRC, "c1", ContentType.COMIC, "Chapter 1", "https://bar.test/c1", entry = EntryRef("w", "Work", "v1", 1, 1.0))
        }
        // why: without the pages the reader draws its loading bar, which is not the one under test
        waitUntil(timeoutMillis = 20_000) { asked.value && pagesRead.value }
        waitForIdle()
        onNodeWithTag("reader-info-open").assertExists()
        assertBarLeavesThePage("reader-top-bar")
        runOnIdle { ui.reading = null }
        answer.complete(Unit)
    }
}
