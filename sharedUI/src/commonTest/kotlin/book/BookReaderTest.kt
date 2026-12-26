package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.LinkAnnotation
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookStatusBarPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.EpubDrm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WalkUnfinishedException
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.assertBarLeavesThePage
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.setAndShow
import io.gitlab.marcosfariasdev.tyba.sharedui.signManifestBundle
import io.gitlab.marcosfariasdev.tyba.sharedui.testAppModule
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SOURCE = "test.ext"

private const val HTML_BOOK_BUNDLE = """globalThis.extension = { async book(id) { return { html: '<h1>Hello Book</h1><p>Body text of the entry</p>' }; } };"""

private const val LONG_BOOK_BUNDLE = """globalThis.extension = { async book(id) { return { html: '<p>Body text of the entry</p>' + '<p>lorem ipsum dolor sit amet</p>'.repeat(300) }; } };"""

private const val NO_BOOK_BUNDLE = """globalThis.extension = { async search() { return { items: [] }; } };"""

private val BOOK_MANIFEST = """{"id":"$SOURCE","name":"Test","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["search"]}"""

// why: the library checks a bundle against its repo's key; the test fixture signs the same Ed25519 the app verifies
private fun installSource(db: TybaDatabase, bundle: String) {
    val (publicKey, signature) = signManifestBundle(BOOK_MANIFEST.encodeToByteArray(), bundle.encodeToByteArray())
    val repo = "https://repo.test/index.json"
    runBlocking {
        db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(publicKey))))
        db.extensions().upsertInstalled(InstalledExtension(SOURCE, repo, "Test", "1.0.0", BOOK_MANIFEST, bundle, Base64.encode(signature)))
    }
}

private fun paragraphs(count: Int): String = (1..count).joinToString("") { n ->
    "<p>P${n.toString().padStart(3, '0')} " + "lorem ipsum dolor sit amet ".repeat(8) + "</p>"
}

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class BookReaderTest : UiTest() {
    private lateinit var ui: PlayerUi
    private var systemBack: () -> Unit = {}

    private fun item(hash: String, source: String = LOCAL_SOURCE) = PlayItem(source, hash, ContentType.BOOK, "Row title", "u")

    private fun writeBook(graph: TestGraph, hash: String, vararg chapters: Pair<String, String>, drm: EpubDrm = EpubDrm.NONE) {
        val bytes = testEpub(chapters = chapters.toList(), drm = drm)
        systemFileSystem().write(graph.localBooks.file(hash)) { write(bytes) }
    }

    /** The reader as the App hosts it, with the pages measured at once and a system back event wired to its Back handler. */
    private fun ComposeUiTest.mount(graph: TestGraph, zonesSeen: Boolean = true, series: SeriesRepository = graph.seriesRepository) {
        // why: the overlay of the tap zones covers the first book a device opens; the tests that are not about it have it seen
        runBlocking { graph.prefs.setAndShow(TapZonesSeenPref, zonesSeen) }
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
                val input = remember { DirectNavigationEventInput() }
                DisposableEffect(dispatcher) {
                    dispatcher?.addInput(input)
                    onDispose { dispatcher?.removeInput(input) }
                }
                systemBack = { input.backCompleted() }
                val koin = remember { koinApplication { modules(testAppModule(graph, player), module { single<SeriesRepository> { series } }) } }
                DisposableEffect(koin) { onDispose { koin.close() } }
                CompositionLocalProvider(LocalBookMeasureDispatcher provides UnconfinedTestDispatcher()) { KoinIsolatedContext(koin) { BookReaderScreen(ui, WatchControls.None) } }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.open(item: PlayItem) {
        runOnIdle { ui.readingBook = item }
        waitForIdle()
    }

    private fun ComposeUiTest.waitForText(text: String) {
        // why: the book opens on the IO dispatcher, so the text arrives on a real thread, not on the test clock
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.tapRightEdge() = onRoot().performTouchInput { click(Offset(width * 0.95f, height * 0.5f)) }

    /** Lets the debounce run out on the test clock; the write itself lands on the database's own thread, so the test waits for it with a `why:`. */
    private fun ComposeUiTest.pastTheDebounce() {
        mainClock.advanceTimeBy(1_500)
        waitForIdle()
    }

    private fun ComposeUiTest.saved(graph: TestGraph, item: PlayItem): Int {
        pastTheDebounce()
        // why: the history write is IO-driven, so the row appears after the clock has moved, not with it
        waitUntil(timeoutMillis = 10_000) { runBlocking { graph.history.resumeOffset(item) } > 0 }
        return runBlocking { graph.history.resumeOffset(item) }
    }

    @Test fun anHtmlChapterShowsItsHeadingAndText() = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        installSource(db, HTML_BOOK_BUNDLE)
        mount(graph)
        open(item("b1", SOURCE))
        waitForText("Body text of the entry")
        assertTrue(onAllNodesWithText("Hello Book").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aPagedBookKeepsTwiceTheSideMarginAboveTheText() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "page-space", "c1.xhtml" to paragraphs(60))
        mount(graph)
        open(item("page-space"))
        waitForText("P001")
        val viewport = onNodeWithTag("book-pager").fetchSemanticsNode().boundsInRoot
        val texts = onAllNodesWithText("P0", substring = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .filter { it.left >= viewport.left && it.right <= viewport.right }
        val first = texts.minBy { it.top }
        val side = first.left - viewport.left
        val top = first.top - viewport.top
        assertTrue(top >= 2 * side - 1f, "top gap $top is not twice the side margin $side")
    }

    @Test fun aScrolledBookKeepsTheSameVerticalMargin() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(BookFlowPref, BookFlow.SCROLL) }
        writeBook(graph, "scroll-space", "c1.xhtml" to paragraphs(60))
        mount(graph)
        open(item("scroll-space"))
        waitForText("P001")
        val viewport = onNodeWithTag("book-scroll").fetchSemanticsNode().boundsInRoot
        val first = onNodeWithText("P001", substring = true).fetchSemanticsNode().boundsInRoot
        val side = first.left - viewport.left
        val top = first.top - viewport.top
        assertTrue(top >= 2 * side - 1f, "top gap $top is not twice the side margin $side")
    }

    @Test fun aBookThatIsNotOnThisDeviceStillHasItsInfoAndClosingItKeepsTheReader() = runComposeUiTest(400, 800) {
        mount(testGraph())
        open(item("absent"))
        // why: the open runs on the IO dispatcher, so the message arrives on a real thread
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithTag("book-message").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("reader-info-open").performClick()
        waitForIdle()
        onNodeWithTag("detail-title").assertTextEquals("Row title")
        onNode(hasText("Close") and hasClickAction() and hasAnyAncestor(hasTestTag("reader-info"))).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("reader-info").fetchSemanticsNodes().isEmpty() }
        assertNotNull(ui.readingBook)
    }

    @Test fun anOpenBookStatesTheAuthorItsFileNames() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "info", "a.xhtml" to "<p>Starting passage</p>")
        mount(graph)
        open(item("info"))
        waitForText("Starting passage")
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithText("Information").performClick()
        waitForText("Ann Author")
    }

    @Test fun findJumpsToAnotherChapterAndJumpBackRestoresTheOriginalPage() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "find", "a.xhtml" to "<p>Starting passage</p>", "b.xhtml" to "<p>Destination needle</p>")
        mount(graph)
        open(item("find"))
        waitForText("Starting passage")

        onNodeWithTag("book-find").performClick()
        onNodeWithTag("book-search-input").performTextInput("needle")
        waitForText("Destination needle")
        onNodeWithText("Destination needle").performClick()

        waitForText("Destination needle")
        onNodeWithTag("book-jump-back").performClick()
        waitForText("Starting passage")
    }

    @Test fun findReportsEmptyAndLimitedResultsAndEnterOpensTheFirstMatch() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val destination = "<p>Destination " + "needle ".repeat(501) + "</p>"
        writeBook(graph, "find-many", "a.xhtml" to "<p>Starting passage</p>", "b.xhtml" to destination)
        mount(graph)
        open(item("find-many"))
        waitForText("Starting passage")

        onNodeWithTag("book-find").performClick()
        val input = onNodeWithTag("book-search-input")
        input.performTextInput("missing")
        waitForText("No matches")
        input.performTextClearance()
        input.performTextInput("needle")
        waitForText("Showing the first 500 matches")
        input.performKeyInput { pressKey(Key.Enter) }

        onAllNodesWithTag("book-search-input").assertCountEquals(0)
        waitForText("Destination")
        onNodeWithTag("book-jump-back").assertExists()
    }

    @Test fun aFirstBookShowsTheTapZonesAndATapClosesThemWithoutTurningThePage() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "hz", "c1.xhtml" to paragraphs(60))
        mount(graph, zonesSeen = false)
        open(item("hz"))
        waitForText("P001")
        onNodeWithText("Next page").assertExists()
        tapRightEdge()
        waitForIdle()
        onAllNodesWithText("Next page").assertCountEquals(0)
        onAllNodesWithText("P001", substring = true).assertCountEquals(1)
    }

    @Test fun aTapOnTheRightEdgeTurnsThePageAndTheOffsetIsSaved() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "h1", "c1.xhtml" to paragraphs(60))
        val book = item("h1")
        mount(graph)
        open(book)
        waitForText("P001")
        tapRightEdge()
        waitForIdle()
        onAllNodesWithText("P001", substring = true).assertCountEquals(0)
        assertTrue(saved(graph, book) > 0, "the page turn was written to history inside the debounce")
    }

    @Test fun reopeningResumesOnTheSavedPage() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "h2", "c1.xhtml" to paragraphs(60))
        val book = item("h2")
        runBlocking { graph.history.recordBookProgress(book, 3_000, 10_000, false) }
        mount(graph)
        open(book)
        waitForText("lorem")
        onAllNodesWithText("P001", substring = true).assertCountEquals(0)
    }

    @Test fun theScrollFlowShowsTheBlocksInAColumn() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(BookFlowPref, BookFlow.SCROLL) }
        writeBook(graph, "h3", "c1.xhtml" to paragraphs(60))
        mount(graph)
        open(item("h3"))
        waitForText("P001")
        onNodeWithTag("book-scroll").performScrollToIndex(39)
        waitForIdle()
        assertTrue(onAllNodesWithText("P040", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun theLastPageRecordsTheEntryAsFinished() = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        writeBook(graph, "h4", "c1.xhtml" to "<p>Short one</p><p>Short two</p>")
        val book = item("h4")
        mount(graph)
        open(book)
        waitForText("Short one")
        pastTheDebounce()
        // why: the history write is IO-driven, so the row appears after the clock has moved, not with it
        waitUntil(timeoutMillis = 10_000) { runBlocking { db.history().get(LOCAL_SOURCE, "h4") } != null }
        assertEquals(true, runBlocking { db.history().get(LOCAL_SOURCE, "h4") }?.finished)
    }

    @Test fun nextOpensAnEntryThatIsFoundAfterThePress() = runComposeUiTest(500, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        installSource(db, LONG_BOOK_BUNDLE)
        val found = CompletableDeferred<Unit>()
        val series = object : SeriesRepository by graph.seriesRepository {
            override suspend fun readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean, further: Boolean): Item? {
                if (!further) throw WalkUnfinishedException()
                found.await()
                return Item("b2", ContentType.BOOK, "Entry 2", "u")
            }
        }
        mount(graph, series = series)
        // why: the tests share the books kept on disk, so the entry has an id of its own
        open(item("long", SOURCE).copy(entry = EntryRef("w", "Work", "v1", 1, 1.0)))
        waitForText("Body text of the entry")
        waitUntil(timeoutMillis = 20_000) { onAllNodes(hasContentDescription("Next chapter") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Next chapter").performClick()
        waitForIdle()
        assertEquals("long", ui.readingBook?.itemId)
        found.complete(Unit)
        waitUntil(timeoutMillis = 20_000) { ui.readingBook?.itemId == "b2" }
    }

    @Test fun afterTheLastPageComesTheEndOfTheBook() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "h5", "c1.xhtml" to "<p>Short one</p>")
        mount(graph)
        open(item("h5"))
        waitForText("Short one")
        tapRightEdge()
        waitForIdle()
        onNodeWithText("End of the book").assertExists()
    }

    @Test fun theFinalPageShowsTimeUntilTheReaderReachesTheEndScreen() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "last-time", "c1.xhtml" to "<p>Still reading</p>")
        mount(graph)
        open(item("last-time"))
        waitForText("Still reading")
        onRoot().performKeyInput { pressKey(Key.M) }
        waitForText("Book · 1 min left")
        tapRightEdge()
        waitForText("End of the book")
        onNodeWithText("Book · 0 min left").assertExists()
    }

    @Test fun theReadingPaceFollowsTheTimeBetweenPageTurns() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val words = List(4000) { "word" }.chunked(40).joinToString("") { "<p>${it.joinToString(" ")}</p>" }
        writeBook(graph, "pace", "c1.xhtml" to words)
        // why: the default Serif is whatever the machine has, so the words on a page, and with them the pace, would differ per machine; Literata is bundled
        runBlocking { graph.prefs.set(BookFontPref, BookFont.LITERATA) }
        var now = 0L
        val saved = bookReadingClock
        bookReadingClock = { now }
        try {
            mount(graph)
            open(item("pace"))
            waitForText("word")
            onRoot().performKeyInput { pressKey(Key.M) }
            waitForText("Book · 20 min left")
            repeat(3) {
                now += 120_000
                tapRightEdge()
                waitForIdle()
            }
            // why: a page of about 160 words in two minutes is far slower than the default pace, so the estimate must grow; it does whether or not the first page was shown after the time index was built (the index comes from the IO dispatcher)
            val minutes = onNodeWithText("Book · ", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single().text
            assertTrue(minutes.substringAfter("Book · ").substringBefore(" min").toInt() > 20, minutes)
        } finally {
            bookReadingClock = saved
        }
    }

    @Test fun aBookWithDrmShowsWhyItWillNotOpen() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "h6", "c1.xhtml" to "<p>Locked</p>", drm = EpubDrm.RIGHTS)
        mount(graph)
        open(item("h6"))
        waitForText("protected by DRM")
        assertBarLeavesThePage("book-top-bar")
    }

    @Test fun aBookMissingFromThisDeviceSaysSo() = runComposeUiTest(400, 800) {
        mount(testGraph())
        open(item("nothing"))
        waitForText("not on this device")
    }

    @Test fun aSourceWithoutBookSaysItCannotOpenBooks() = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        installSource(db, NO_BOOK_BUNDLE)
        mount(graph)
        open(item("b1", SOURCE))
        waitForText("This source cannot open books")
        assertBarLeavesThePage("book-top-bar")
    }

    @Test fun anInternalLinkJumpsToItsChapter() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "h7", "c1.xhtml" to "<p><a href=\"c2.xhtml\">go on</a></p>", "c2.xhtml" to "<p>Second chapter text</p>")
        mount(graph)
        open(item("h7"))
        waitForText("go on")
        // why: a touch lands on a glyph only at a pixel the layout decides; the click handler is the annotation's listener, so the test calls that listener
        val text = onNodeWithText("go on", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val link = text.getLinkAnnotations(0, text.length).single().item as LinkAnnotation.Clickable
        runOnIdle { link.linkInteractionListener?.onClick(link) }
        waitForIdle()
        onNodeWithText("Second chapter text", substring = true).assertExists()
    }

    @Test fun aScrolledNoteReferenceUsesTheChapterOfTheClickedText() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(BookFlowPref, BookFlow.SCROLL) }
        writeBook(
            graph,
            "scroll-note",
            "c1.xhtml" to "<p>Earlier chapter</p>",
            "c2.xhtml" to """<p><a href="#n" role="doc-noteref">Open the note</a></p><aside id="n"><p>First part</p><p>Second part</p></aside>""",
        )
        mount(graph)
        open(item("scroll-note"))
        waitForText("Open the note")
        onNodeWithText("Earlier chapter", substring = true).assertExists()
        val text = onNodeWithText("Open the note", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val link = text.getLinkAnnotations(0, text.length).single().item as LinkAnnotation.Clickable
        runOnIdle { link.linkInteractionListener?.onClick(link) }
        waitForIdle()
        onNodeWithText("First part\n\nSecond part").assertExists()
    }

    @Test fun backClosesTheReader() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        writeBook(graph, "h8", "c1.xhtml" to "<p>Some text</p>")
        mount(graph)
        open(item("h8"))
        waitForText("Some text")
        runOnIdle { systemBack() }
        waitForIdle()
        assertNull(ui.readingBook)
    }

    @Test fun aLinkLeadsToTheChapterOfItsHrefAndTheBlockOfItsAnchor() {
        val doc = BookDocument("T", chapters = listOf(BookChapter("a.xhtml", null, emptyList()), BookChapter("b.xhtml", null, emptyList(), mapOf("n1" to 3))))
        assertEquals(BookPosition(1, 3), bookLinkTarget(doc, 0, "b.xhtml#n1"))
        assertEquals(BookPosition(1, 0), bookLinkTarget(doc, 0, "b.xhtml"))
        assertEquals(BookPosition(0, 0), bookLinkTarget(doc, 0, "#top"))
        assertNull(bookLinkTarget(doc, 0, "missing.xhtml#x"))
        assertEquals(0, bookPercent(0, 0))
        assertEquals(50, bookPercent(50, 100))
    }

    @Test fun wideWindowShowsDualPageSpreadAndTogglingKeepsPlace() = runComposeUiTest(1200, 800) {
        val graph = testGraph()
        writeBook(graph, "spread1", "c1.xhtml" to paragraphs(80))
        mount(graph)
        open(item("spread1"))
        waitForText("P001")
        // why: on a 1200x800 window Auto enables two columns, so two distinct page slices are visible side by side
        val nodes = onAllNodesWithText("P0", substring = true).fetchSemanticsNodes()
        assertTrue(nodes.any { it.positionInRoot.x > 550f }, "second column renders on the right half")

        // Toggle Auto -> Two -> One via D key; P001 stays visible at offset 0
        onRoot().performKeyInput { pressKey(Key.D) }
        waitForIdle()
        onRoot().performKeyInput { pressKey(Key.D) }
        waitForIdle()
        waitForText("P001")
        val singleNodes = onAllNodesWithText("P0", substring = true).fetchSemanticsNodes()
        assertTrue(singleNodes.all { it.positionInRoot.x < 500f }, "single column stays centered")
    }

    @Test fun keyboardNavigationResizesFontJumpsChaptersAndBack() = runComposeUiTest(500, 800) {
        val graph = testGraph()
        writeBook(
            graph,
            "keys1",
            "c1.xhtml" to "<h1>First</h1>" + paragraphs(30),
            "c2.xhtml" to "<h1>Second</h1><p>Chapter two start</p>",
        )
        mount(graph)
        open(item("keys1"))
        waitForText("P001")

        // Page forward with Space and back with Shift+Space
        onRoot().performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        onAllNodesWithText("P001", substring = true).assertCountEquals(0)
        onRoot().performKeyInput {
            keyDown(Key.ShiftLeft)
            pressKey(Key.Spacebar)
            keyUp(Key.ShiftLeft)
        }
        waitForIdle()
        waitForText("P001")

        // Jump to next chapter with ] and jump back with Backspace
        onRoot().performKeyInput { pressKey(Key.RightBracket) }
        waitForIdle()
        waitForText("Chapter two start")
        onRoot().performKeyInput { pressKey(Key.Backspace) }
        waitForIdle()
        waitForText("P001")

        // Font resize via Ctrl+=, Ctrl+-, Ctrl+0
        onRoot().performKeyInput {
            keyDown(Key.CtrlLeft)
            pressKey(Key.Equals)
            keyUp(Key.CtrlLeft)
        }
        waitUntil { runBlocking { graph.prefs.pref(BookTextSizePref).first() } == 19 }
        onRoot().performKeyInput {
            keyDown(Key.CtrlLeft)
            pressKey(Key.Zero)
            keyUp(Key.CtrlLeft)
        }
        waitUntil { runBlocking { graph.prefs.pref(BookTextSizePref).first() } == 18 }
    }

    @Test fun statusBarShowsOnlyWhenChromeIsHiddenAndEscLayersDismiss() = runComposeUiTest(500, 800) {
        val graph = testGraph()
        writeBook(graph, "status1", "c1.xhtml" to "<h1>Opening</h1><p>Body text</p>")
        mount(graph)
        open(item("status1"))
        waitForText("Body text")
        onAllNodesWithTag("book-status-bar").assertCountEquals(0)

        // M hides chrome -> status bar appears
        onRoot().performKeyInput { pressKey(Key.M) }
        waitForIdle()
        onNodeWithTag("book-status-bar").assertExists()

        // Disabling BookStatusBarPref hides status bar
        runBlocking { graph.prefs.set(BookStatusBarPref, false) }
        // why: the setting reaches the reader through its ViewModel's scope, on the real Main dispatcher and not the test clock, so the test waits for it
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("book-status-bar").fetchSemanticsNodes().isEmpty() }
        onAllNodesWithTag("book-status-bar").assertCountEquals(0)

        // F toggles fullscreen, Esc exits fullscreen first, then closes reader
        onRoot().performKeyInput { pressKey(Key.F) }
        waitUntil { runBlocking { graph.prefs.pref(ReaderFullscreenPref).first() } }
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitUntil { !runBlocking { graph.prefs.pref(ReaderFullscreenPref).first() } }
        assertTrue(ui.readingBook != null, "first Escape exits fullscreen without closing the book")
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertNull(ui.readingBook)
    }
}
