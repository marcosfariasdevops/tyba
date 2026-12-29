package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SRC = "c.ext"

/** docs/ui.md: what a work's page does with the entries of the volume it lists: find, filter, order and pick them, and say how far the user is. */
@OptIn(ExperimentalTestApi::class)
class SeriesEntriesTest : UiTest() {
    private val db = testDatabase()

    // why: volumes of two chapters, numbered on over the volumes; no artwork URLs (see ComicVolumesTest)
    private fun seededGraph(volumes: Int = 2): TestGraph {
        val code = """
const ch = (v, n) => ({ id: "c" + n, type: "comic", title: "Tale " + n, url: "https://c.test/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v" + v, section: v, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume",
    sections: Array.from({ length: $volumes }, (_, i) => ({ id: "v" + (i + 1), title: "Volume " + (i + 1), number: i + 1, entryCount: 2 })) }; },
  async section(seriesId, sectionId) { const v = Number(sectionId.slice(1)); return { items: [ch(v, v * 2 - 1), ch(v, v * 2)] }; } };"""
        return graphOf(code)
    }

    private fun graphOf(code: String): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"$SRC","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        return lib
    }

    // why: a page of more rows than the window shows, so the end of the list does not load the next one by itself
    private val longVolume = """
const ch = (n) => ({ id: "c" + n, type: "comic", title: "Tale " + n, url: "https://c.test/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume",
    sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 60 }, { id: "v2", title: "Volume 2", number: 2, entryCount: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    const from = cursor ? 41 : 1;
    const items = Array.from({ length: cursor ? 20 : 40 }, (_, i) => ch(from + i));
    return cursor ? { items } : { items, nextCursor: "2" };
  } };"""

    private var systemBack: () -> Unit = {}
    private var left = 0

    /** Sends system Back events to [content] through [systemBack], and counts in [left] those the page does not take. */
    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) {
            dispatcher?.addInput(input)
            onDispose { dispatcher?.removeInput(input) }
        }
        systemBack = { input.backCompleted() }
        BackHandler { left++ }
        content()
    }

    private fun ComposeUiTest.open(lib: TestGraph, listed: Int = 2) {
        setContent {
            TestHost(lib, shell = testShell()) {
                SystemBack { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) }
            }
        }
        waitFor(chapter(listed))
        waitForIdle()
    }

    private fun chapter(n: Int) = hasContentDescription("Tale $n", substring = true)
    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.waitGone(m: SemanticsMatcher) = waitUntilDoesNotExist(m, 10_000)
    private fun ComposeUiTest.top(n: Int) = onNode(chapter(n)).getBoundsInRoot().top

    private fun history(n: Int, finished: Boolean, page: Long = 0, pages: Long? = null) = runBlocking {
        val v = (n + 1) / 2
        db.history().upsert(HistoryEntry(SRC, "c$n", ContentType.COMIC, "Tale $n", "https://c.test/$n", positionMillis = page, durationMillis = pages, lastWatchedAtMillis = n.toLong(), finished = finished, entry = EntryRef("m", "Manga", "v$v", v, n.toDouble())))
    }

    private fun ComposeUiTest.sortNewestFirst() {
        onNodeWithTag("volume-sort").performClick()
        waitFor(hasTestTag("entry-newest"))
        onNodeWithTag("entry-newest").performClick()
        waitGone(hasTestTag("entry-newest"))
    }

    private suspend fun read(): Set<String> = db.history().observeOfSeries(SRC, "m").first().filter { it.finished }.map { it.itemId }.toSet()

    @Test fun aSearchNarrowsTheListAndCanBeCleared() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-search"))
        onNodeWithTag("entry-search").performTextInput("tale 2")
        waitGone(chapter(1))
        onNode(chapter(2)).assertExists()
        onNodeWithTag("entry-search").performTextInput("nothing like it")
        waitFor(hasText("Nothing matches these filters"))
        onNode(hasText("Clear filters") and hasClickAction()).performClick()
        waitFor(chapter(1))
        onNode(chapter(2)).assertExists()
    }

    @Test fun openingTheSearchStartsTyping() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-search") and isFocused())
    }

    @Test fun theChapterBeingReadIsLitAndSaysItsPage() = runComposeUiTest(420, 2000) {
        history(1, finished = false, page = 6, pages = 24)
        open(seededGraph())
        waitFor(hasTestTag("chapter-current") and hasContentDescription("Page 7 of 24", substring = true))
        onAllNodesWithTag("chapter-current").assertCountEquals(1)
    }

    @Test fun theNextChapterToReadIsNotLit() = runComposeUiTest(420, 2000) {
        history(1, finished = true, page = 23, pages = 24)
        open(seededGraph())
        waitFor(hasText("Continue", substring = true))
        waitForIdle()
        onNodeWithTag("chapter-current").assertDoesNotExist()
    }

    @Test fun aVolumeSaysHowMuchOfItIsRead() = runComposeUiTest(420, 2000) {
        history(1, finished = true)
        open(seededGraph())
        waitFor(hasText("Ch. 1–2 · 1 of 2 read"))
        waitFor(hasText("2 chapters"))
    }

    @Test fun aRowsButtonDownloadsItsChapter() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        val button = hasContentDescription("Download") and hasClickAction() and hasAnyAncestor(chapter(1))
        onNode(button).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { db.downloads().list() }.map { it.itemId } == listOf("c1") }
    }

    @Test fun aChapterInTheDownloadQueueSaysSoInPlaceOfItsButton() = runComposeUiTest(420, 2000) {
        val chapters = (1..2).map { PlayItem(SRC, "c$it", ContentType.COMIC, "Tale $it", "https://c.test/$it") }
        runBlocking {
            db.downloads().upsert(chapters[0].toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.PAUSED))
            db.downloads().upsert(chapters[1].toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.DONE, path = "/c2.cbz"))
        }
        open(seededGraph())
        waitFor(chapter(1) and hasContentDescription("In the download queue", substring = true))
        waitFor(chapter(2) and hasContentDescription("Downloaded", substring = true))
        onAllNodes(hasContentDescription("Download") and hasClickAction()).assertCountEquals(0)
    }

    private fun failed(n: Int, error: String) = runBlocking {
        val chapter = PlayItem(SRC, "c$n", ContentType.COMIC, "Tale $n", "https://c.test/$n")
        db.downloads().upsert(chapter.toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.FAILED, error = error))
    }

    @Test fun aFailedDownloadIsTriedAgainWithTheRowsButton() = runComposeUiTest(420, 2000) {
        failed(1, "HTTP 503")
        open(seededGraph())
        onNode(hasContentDescription("Download") and hasClickAction() and hasAnyAncestor(chapter(1))).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { db.downloads().get(SRC, "c1") }?.status == DownloadStatus.QUEUED }
    }

    @Test fun aChapterThatCannotBeDownloadedHasNoButtonForIt() = runComposeUiTest(420, 2000) {
        failed(1, UNAVAILABLE_ERROR)
        open(seededGraph())
        val button = hasContentDescription("Download") and hasClickAction()
        waitGone(button and hasAnyAncestor(chapter(1)))
        onNode(button and hasAnyAncestor(chapter(2))).assertExists()
    }

    @Test fun aChapterIsReadOutWithTheNumberItsTitleLeavesOut() = runComposeUiTest(420, 2000) {
        val code = """
const ch = (n, title) => ({ id: "c" + n, type: "comic", title, url: "https://c.test/" + n, entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume", sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 2 } ] }; },
  async section() { return { items: [ch(1, "The Harbor"), ch(2, "Tale 2")] }; } };"""
        open(graphOf(code))
        onNode(hasContentDescription("1. The Harbor", substring = true)).assertExists()
        onNode(hasContentDescription("2. Tale 2", substring = true)).assertDoesNotExist()
    }

    @Test fun aSelectionOnAWidePageCanStillBeNarrowed() = runComposeUiTest(1300, 1000) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) } }
        waitFor(chapter(1))
        onNode(chapter(2)).performTouchInput { longClick() }
        waitFor(hasText("1 selected"))
        onNode(hasContentDescription("Volume options")).assertExists()
        onNodeWithTag("volume-sort").assertExists()
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-search"))
        onNodeWithTag("entry-search").performTextInput("tale 2")
        waitGone(chapter(1))
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("chapter-selection"))).performClick()
        waitFor(hasText("Select all") and hasClickAction())
        onNode(hasText("Select all") and hasClickAction()).performClick()
        waitGone(hasText("Select all"))
        onNode(hasText("1 selected")).assertExists()
    }

    @Test fun aWidePageHasItsToolsInTheHeadingAndItsFiltersInView() = runComposeUiTest(1300, 1000) {
        history(1, finished = true)
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) } }
        waitFor(chapter(1))
        waitFor(hasTestTag("entry-unfinished"))
        val shelf = onNodeWithTag("volume-shelf").getBoundsInRoot()
        for (tag in listOf("volume-tools", "volume-sort")) assertTrue(onNodeWithTag(tag).getBoundsInRoot().top >= shelf.bottom, tag)
        assertTrue(onNode(hasContentDescription("Volume options")).getBoundsInRoot().top >= shelf.bottom)
        waitFor(hasText("Download volume") and hasClickAction())
        onNodeWithTag("entry-unfinished").performClick()
        waitGone(chapter(1))
        // why: one filter state, so the search opens over the same chips and not a second set
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-search"))
        onAllNodesWithTag("entry-unfinished").assertCountEquals(1)
        onNodeWithTag("entry-unfinished").assertIsSelected()
    }

    @Test fun theShelfTheHeadingAndTheChaptersStartOnOneLineAndAWidePaneHasTwoColumns() = runComposeUiTest(1700, 1400) {
        val lib = seededGraph()
        var width by mutableIntStateOf(390)
        setContent {
            TestHost(lib, shell = testShell()) {
                Box(Modifier.width(width.dp).fillMaxHeight()) { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) }
            }
        }
        waitFor(chapter(2))
        for ((w, columns) in listOf(390 to 1, 700 to 1, 1150 to 1, 1700 to 2)) {
            width = w
            val (first, second) = (chapter(1) and hasTestTag("chapter-row")) to (chapter(2) and hasTestTag("chapter-row"))
            waitUntil(timeoutMillis = 10_000) { (onNode(first).getBoundsInRoot().top == onNode(second).getBoundsInRoot().top) == (columns == 2) }
            waitForIdle()
            val cover = onNodeWithTag("volume-cover-v1", useUnmergedTree = true).getBoundsInRoot().left
            val heading = onNodeWithTag("group-heading").getBoundsInRoot().left
            val row = onNode(first).getBoundsInRoot()
            assertTrue(abs((cover - heading).value) <= 1f && abs((cover - row.left).value) <= 1f, "$w: $cover $heading $row")
            if (columns == 2) assertTrue(row.right < onNode(second).getBoundsInRoot().left)
        }
    }

    @Test fun aRowsButtonsDoNotOverlap() = runComposeUiTest(390, 2000) {
        open(seededGraph())
        val inRow = hasClickAction() and hasAnyAncestor(chapter(1))
        val download = onNode(hasContentDescription("Download") and inRow).fetchSemanticsNode().touchBoundsInRoot
        val more = onNode(hasContentDescription("More") and inRow).fetchSemanticsNode().touchBoundsInRoot
        val target = with(density) { 48.dp.toPx() }
        assertTrue(download.right <= more.left, "$download $more")
        for (b in listOf(download, more)) assertTrue(b.width >= target && b.height >= target, "$b")
    }

    @Test fun aListThatStopsAtWhatIsLoadedSaysSoWithTheToolsClosed() = runComposeUiTest(420, 2000) {
        open(graphOf(longVolume))
        onNodeWithTag("entry-load-all").assertDoesNotExist()
        sortNewestFirst()
        waitFor(hasTestTag("entry-load-all"))
        onNodeWithTag("entry-search").assertDoesNotExist()
        onNode(chapter(40)).assertExists()
        onNodeWithTag("entry-load-all").performClick()
        waitFor(chapter(60))
        waitGone(hasTestTag("entry-load-all"))
    }

    @Test fun aSearchThatFindsNothingYetOffersTheRest() = runComposeUiTest(420, 2000) {
        open(graphOf(longVolume))
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-search"))
        onNodeWithTag("entry-search").performTextInput("tale 55")
        waitFor(hasText("Nothing matches these filters"))
        onNodeWithTag("volume-tools").performClick()
        waitGone(hasTestTag("entry-search"))
        onNodeWithTag("entry-load-all").performClick()
        waitFor(chapter(55))
        onNode(hasText("Nothing matches these filters")).assertDoesNotExist()
    }

    @Test fun backEndsASelectionBeforeItLeavesThePage() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        onNode(chapter(1)).performTouchInput { longClick() }
        waitFor(hasText("1 selected"))
        runOnIdle { systemBack() }
        waitGone(hasTestTag("chapter-selection"))
        assertEquals(0, left)
        runOnIdle { systemBack() }
        waitForIdle()
        assertEquals(1, left)
    }

    @Test fun newestFirstTurnsTheListAround() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        assertTrue(top(1) < top(2))
        sortNewestFirst()
        assertTrue(top(2) < top(1))
        onNodeWithTag("volume-sort").performClick()
        onNodeWithTag("entry-newest").assertIsSelected()
        // why: an own volume keeps the order the user put, so the other order is not one of age
        onNode(hasTestTag("entry-default") and hasText("Default order")).performClick()
        waitGone(hasTestTag("entry-default"))
        assertTrue(top(1) < top(2))
    }

    @Test fun theUnreadFilterStaysOnOverTheVolumes() = runComposeUiTest(420, 2000) {
        history(1, finished = true)
        history(3, finished = true)
        // why: chapter 3 was read last, so the page opens on its volume
        open(seededGraph(), listed = 4)
        onNodeWithTag("volume-v1").performClick()
        waitFor(chapter(1))
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-unfinished"))
        onNodeWithTag("entry-unfinished").performClick()
        waitGone(chapter(1))
        onNodeWithTag("volume-v2").performClick()
        waitFor(chapter(4))
        waitGone(chapter(3))
    }

    @Test fun aChapterWaitingInTheInboxSaysNew() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking {
            db.subscriptions().insertIgnore(listOf(Subscription(SRC, "m", "Manga", kind = SubscriptionKind.SERIES)))
            lib.publish(listOf(FeedItem(SRC, "c2", "m", "Manga", ContentType.COMIC, "Tale 2", "https://c.test/2", publishedAtMillis = 5, fetchedAtMillis = 5, entry = EntryRef("m", "Manga", "v1", 1, 2.0))))
        }
        open(lib)
        // why: the row says it itself, so a screen reader reads it with the chapter
        val new = hasContentDescription("New", substring = true)
        waitFor(chapter(2) and new)
        onNode(chapter(1) and new).assertDoesNotExist()
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-pending"))
        onNodeWithTag("entry-pending").performClick()
        waitGone(chapter(1))
        onNode(chapter(2)).assertExists()
    }

    @Test fun pickedChaptersAreMarkedReadAndUnreadTogether() = runComposeUiTest(420, 2000) {
        val inBar = hasAnyAncestor(hasTestTag("chapter-selection"))
        open(seededGraph())
        onNode(chapter(1)).performTouchInput { longClick() }
        waitFor(hasText("1 selected"))
        onNode(hasContentDescription("More options") and inBar).performClick()
        waitFor(hasText("Select all") and hasClickAction())
        onNode(hasText("Select all") and hasClickAction()).performClick()
        waitFor(hasText("2 selected"))
        onNode(hasContentDescription("Mark as read") and hasClickAction() and inBar).performClick()
        waitGone(hasTestTag("chapter-selection"))
        waitUntil(timeoutMillis = 10_000) { runBlocking { read() } == setOf("c1", "c2") }
        waitFor(hasText("2 of 4 chapters"))

        onNode(chapter(1)).performTouchInput { longClick() }
        waitFor(hasText("1 selected"))
        onNode(hasContentDescription("More options") and inBar).performClick()
        waitFor(hasText("Mark as unread") and hasClickAction())
        onNode(hasText("Mark as unread") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { read() } == setOf("c2") }
    }

    @Test fun aLongShelfOpensAsAList() = runComposeUiTest(420, 2000) {
        open(seededGraph(volumes = 8))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasTestTag("volume-see-all"))
        onNodeWithTag("volume-see-all").performClick()
        waitFor(hasTestTag("volume-picker-list"))
        onNodeWithTag("volume-pick-v1").assertIsSelected()
        onNodeWithTag("volume-picker-list").performScrollToNode(hasTestTag("volume-pick-v8"))
        onNodeWithTag("volume-pick-v8").performClick()
        waitGone(hasTestTag("volume-picker-list"))
        waitFor(chapter(16))
        // why: the shelf brings the chosen volume into view
        waitFor(hasTestTag("volume-v8"))
        onNodeWithTag("volume-v8").assertIsSelected()
    }

    @Test fun aShortShelfIsOnlyARow() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        onNodeWithTag("volume-shelf").assertExists()
        onNodeWithTag("group-organize").assertExists()
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasTestTag("volume-menu-new"))
        // why: the heading's buttons have the download and Organize, so the menu repeats neither
        onNodeWithTag("volume-organize").assertDoesNotExist()
        onNodeWithTag("volume-download").assertDoesNotExist()
        onNodeWithTag("volume-see-all").assertDoesNotExist()
    }

    @Test fun nothingReadStartsAtTheFirstChapter() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(hasText("Start reading · Vol. 1 Ch. 1", substring = true) and hasClickAction())
        waitFor(hasText("0 of 4 chapters"))
    }

    @Test fun aChapterPartReadIsWhatContinues() = runComposeUiTest(420, 2000) {
        history(3, finished = true)
        history(4, finished = false)
        open(seededGraph(), listed = 4)
        waitFor(hasText("Continue · Vol. 2 Ch. 4", substring = true) and hasClickAction())
        waitFor(hasText("1 of 4 chapters"))
        assertEquals(setOf("c3"), runBlocking { read() })
    }
}
