package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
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
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** History rows of books read their place as a percent, comics as a page (docs/reader.md). */
@OptIn(ExperimentalTestApi::class)
class BookRowsTest : UiTest() {
    private fun rowShows(entry: HistoryEntry, text: String) = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            db.history().upsert(entry)
            lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO)
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aBookRowWithAnEntryShowsChapterAndPercent() = rowShows(
        HistoryEntry("s", "b1", ContentType.BOOK, "Dune", "u", positionMillis = 420, durationMillis = 1000, lastWatchedAtMillis = 1, entry = EntryRef("bk", "Dune", null, 1, 3.0)),
        "Ch. 3 · 42%",
    )

    @Test fun aBookRowWithoutAnEntryShowsThePercent() = rowShows(
        HistoryEntry("s", "b2", ContentType.BOOK, "Dune", "u", positionMillis = 420, durationMillis = 1000, lastWatchedAtMillis = 1),
        "42%",
    )

    @Test fun aComicRowStillShowsThePage() = rowShows(
        HistoryEntry("s", "c1", ContentType.COMIC, "Moon", "u", positionMillis = 7, durationMillis = 20, lastWatchedAtMillis = 1, entry = EntryRef("cm", "Moon", null, 1, 3.0)),
        "Ch. 3 · p. 8/20",
    )
}
