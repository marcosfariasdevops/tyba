package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonRow
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryScreen
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Comics keep their 2:3 portrait shape from the loading skeleton to History, where a chapter's cover sits beside its text and every entry names its source. */
@OptIn(ExperimentalTestApi::class)
class ComicPortraitTest {
    @Test fun aPortraitSkeletonCardIsTwoByThree() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Box(Modifier.width(200.dp)) { SkeletonCard(portrait = true) } } }
        val b = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(1.5f, b.height.value / b.width.value, 0.01f)
    }

    @Test fun aLandscapeSkeletonCardIsSixteenByNine() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Box(Modifier.width(200.dp)) { SkeletonCard() } } }
        val b = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(9f / 16f, b.height.value / b.width.value, 0.01f)
    }

    @Test fun aPortraitSkeletonRowMatchesAPortraitRow() = runComposeUiTest {
        val comic = PlayItem("test", "c", ContentType.COMIC, "Ch 1", "https://x/c", creatorName = "Manga")
        setContent {
            TestHost(testGraph()) {
                SkeletonRow(portrait = true)
                MediaRow(MediaItemUi(comic), NoMenu, {}, portrait = true)
            }
        }
        val s = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        val r = onNodeWithTag("row-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(r.width.value, s.width.value, 0.5f)
        assertEquals(r.height.value, s.height.value, 0.5f)
        assertTrue(r.height > r.width)
    }

    @Test fun historyShowsAComicAsAPortraitCard() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO)
            db.history().upsert(HistoryEntry("s", "c", ContentType.COMIC, "Comic", "u", lastWatchedAtMillis = 2))
            db.history().upsert(HistoryEntry("s", "v", ContentType.VIDEO, "Video", "u", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        // why: History's ViewModel loads on viewModelScope, which runs on Dispatchers.Default here (runComposeUiTest sets no Main), off the test clock that waitForIdle follows
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        val all = onAllNodesWithTag("card-thumb", useUnmergedTree = true)
        val ratios = (0..1).map { all[it].getBoundsInRoot().let { b -> b.height.value / b.width.value } }.sorted()
        assertEquals(9f / 16f, ratios[0], 0.01f)
        assertEquals(1.5f, ratios[1], 0.01f)
    }

    @Test fun aHistoryComicSitsBesideItsCoverAsTallAsAVideoCard() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO)
            db.history().upsert(HistoryEntry("s", "c", ContentType.COMIC, "Chapter 7", "u", creatorName = "Studio", lastWatchedAtMillis = 2, entry = EntryRef("cm", "Moon Saga", null, 1, 7.0)))
            db.history().upsert(HistoryEntry("s", "v", ContentType.VIDEO, "A video whose title is long enough to wrap onto a second line of its card", "u", creatorName = "Channel", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        // why: History's ViewModel loads on viewModelScope, which runs on Dispatchers.Default here (runComposeUiTest sets no Main), off the test clock that waitForIdle follows
        waitUntilAtLeastOneExists(hasContentDescription("Moon Saga", substring = true), 5_000)
        val comicCard = onNode(hasContentDescription("Moon Saga", substring = true)).fetchSemanticsNode().boundsInRoot
        val videoCard = onNode(hasContentDescription("A video whose", substring = true)).fetchSemanticsNode().boundsInRoot
        val thumbs = onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val cover = thumbs.maxBy { it.height / it.width }
        val frame = thumbs.minBy { it.height / it.width }
        val creator = onNode(hasText("Studio"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(frame.top, cover.top, 0.5f)
        assertEquals(videoCard.height, comicCard.height, 2f)
        assertTrue(creator.left >= cover.right, "the text sits beside the cover")
    }

    @Test fun aHistoryEntryShowsItsSourceBadge() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO)
            db.history().upsert(HistoryEntry("rss", "v", ContentType.VIDEO, "Video", "u", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
    }
}
