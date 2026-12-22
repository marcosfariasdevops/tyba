package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
        val lib = testGraph(db)
        val mb = """{"id":"$SRC","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        return lib
    }

    private fun ComposeUiTest.open(lib: TestGraph, listed: Int = 2) {
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) } }
        waitFor(chapter(listed))
        waitForIdle()
    }

    private fun chapter(n: Int) = hasContentDescription("Tale $n", substring = true)
    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.waitGone(m: SemanticsMatcher) = waitUntilDoesNotExist(m, 10_000)
    private fun ComposeUiTest.top(n: Int) = onNode(chapter(n)).getBoundsInRoot().top

    private fun history(n: Int, finished: Boolean) = runBlocking {
        val v = (n + 1) / 2
        db.history().upsert(HistoryEntry(SRC, "c$n", ContentType.COMIC, "Tale $n", "https://c.test/$n", lastWatchedAtMillis = n.toLong(), finished = finished, entry = EntryRef("m", "Manga", "v$v", v, n.toDouble())))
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

    @Test fun newestFirstTurnsTheListAround() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        assertTrue(top(1) < top(2))
        onNodeWithTag("volume-tools").performClick()
        waitFor(hasTestTag("entry-newest"))
        onNodeWithTag("entry-newest").performClick()
        waitForIdle()
        onNodeWithTag("entry-newest").assertIsSelected()
        assertTrue(top(2) < top(1))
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
        val new = hasContentDescription("New")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(new, useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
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
        waitFor(hasText("Finished: 2 of 4 chapters"))

        onNode(chapter(1)).performTouchInput { longClick() }
        waitFor(hasText("1 selected"))
        onNode(hasContentDescription("More options") and inBar).performClick()
        waitFor(hasText("Mark as unread") and hasClickAction())
        onNode(hasText("Mark as unread") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { read() } == setOf("c2") }
    }

    @Test fun aLongShelfOpensAsAList() = runComposeUiTest(420, 2000) {
        open(seededGraph(volumes = 8))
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
        onNodeWithTag("volume-see-all").assertDoesNotExist()
    }

    @Test fun nothingReadStartsAtTheFirstChapter() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(hasText("Start reading · Vol. 1 Ch. 1", substring = true) and hasClickAction())
        waitFor(hasText("Finished: 0 of 4 chapters"))
    }

    @Test fun aChapterPartReadIsWhatContinues() = runComposeUiTest(420, 2000) {
        history(3, finished = true)
        history(4, finished = false)
        open(seededGraph(), listed = 4)
        waitFor(hasText("Continue reading · Vol. 2 Ch. 4", substring = true) and hasClickAction())
        waitFor(hasText("Finished: 1 of 4 chapters"))
        assertEquals(setOf("c3"), runBlocking { read() })
    }
}
