package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryRanges
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** History folds a run of chapters of one comic into one row (#252). */
@OptIn(ExperimentalTestApi::class)
class HistoryRunsUiTest : UiTest() {
    @Test fun rangesJoinContiguousNumbers() {
        assertEquals("1–3", entryRanges(listOf(1.0, 2.0, 3.0)))
        assertEquals("1–5, 8", entryRanges(listOf(8.0, 5.0, 4.0, 3.0, 2.0, 1.0)))
        assertEquals("10.5–11", entryRanges(listOf(10.5, 11.0)))
        assertEquals("2", entryRanges(listOf(2.0)))
        assertEquals("", entryRanges(listOf(null)))
    }

    private fun seed(db: io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase) = runBlocking {
        (1..3).forEach { n ->
            db.history().upsert(HistoryEntry("s", "c$n", ContentType.COMIC, "Chapter $n", "u", lastWatchedAtMillis = n + 1L, entry = EntryRef("cm", "Moon Saga", null, 1, n.toDouble())))
        }
        db.history().upsert(HistoryEntry("s", "v", ContentType.VIDEO, "A video", "u", lastWatchedAtMillis = 1))
    }

    @Test fun aRunIsOneCardThatExpandsAndRemovesAsAWhole() = aRunExpandsAndRemoves(FeedDensity.AUTO, ranges = 0)

    @Test fun aRunIsOneRowThatNamesItsChaptersExpandsAndRemovesAsAWhole() = aRunExpandsAndRemoves(FeedDensity.LIST, ranges = 1)

    // why: a cover of a justified row has no room for the numbers line, so a run there shows [ranges] = 0 of them
    private fun aRunExpandsAndRemoves(density: FeedDensity, ranges: Int) = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        seed(db)
        runBlocking { lib.prefs.set(LayoutScreen.HISTORY.pref, density) }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText("3 chapters", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(ranges, onAllNodes(hasText("Ch. 1–3", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodes(hasText("Comic"), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodes(hasText("Moon Saga", substring = true)).fetchSemanticsNodes().size)
        onAllNodes(hasContentDescription("Show Chapters"))[0].performClick()
        // why: under their run the chapters go by their own names, not by the work's again
        waitUntil(timeoutMillis = 15_000) { (1..3).all { n -> onAllNodes(hasContentDescription("Chapter $n, ", substring = true) and hasContentDescription("Ch. $n", substring = true)).fetchSemanticsNodes().size == 1 } }
        onAllNodes(hasContentDescription("More"))[0].performClick()
        onNode(hasText("Remove from history")).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.history().observe().first().size } == 1 }
        assertEquals("v", runBlocking { db.history().observe().first().single().itemId })
    }
}
