package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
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

    @Test fun aRunIsOneRowThatExpandsAndRemovesAsAWhole() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        seed(db)
        runBlocking { lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO) }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText("3 chapters", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, onAllNodes(hasText("Ch. 1–3", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodes(hasText("Comic", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(2, onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().size)
        onAllNodes(hasContentDescription("Show Chapters"))[0].performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText("Ch. 2", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // why: the run's own label "Ch. 1–3" also contains "Ch. 1" and "Ch. 3", so those match twice once the chapters show
        assertEquals(1, onAllNodes(hasText("Ch. 2", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText("Ch. 1", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        onAllNodes(hasContentDescription("More"))[0].performClick()
        onNode(hasText("Remove from history")).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.history().observe().first().size } == 1 }
        assertEquals("v", runBlocking { db.history().observe().first().single().itemId })
    }
}
