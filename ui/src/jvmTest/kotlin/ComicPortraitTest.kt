package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Comics keep their 2:3 portrait shape from the loading skeleton to History. */
@OptIn(ExperimentalTestApi::class)
class ComicPortraitTest {
    @Test fun aPortraitSkeletonCardIsTwoByThree() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Box(Modifier.width(200.dp)) { SkeletonCard(portrait = true) } } }
        val b = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(1.5f, b.height.value / b.width.value, 0.01f)
    }

    @Test fun aLandscapeSkeletonCardIsSixteenByNine() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Box(Modifier.width(200.dp)) { SkeletonCard() } } }
        val b = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(9f / 16f, b.height.value / b.width.value, 0.01f)
    }

    @Test fun aPortraitSkeletonRowMatchesAPortraitRow() = runComposeUiTest {
        val comic = PlayItem("test", "c", ContentType.COMIC, "Ch 1", "https://x/c", creatorName = "Manga")
        setContent { TestHost(testLibrary()) { SkeletonRow(portrait = true); MediaRow(comic, {}, portrait = true) } }
        val s = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        val r = onNodeWithTag("row-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(r.width.value, s.width.value, 0.5f)
        assertEquals(r.height.value, s.height.value, 0.5f)
        assertTrue(r.height > r.width)
    }

    @Test fun historyShowsAComicAsAPortraitCard() = runComposeUiTest {
        val db = testDatabase()
        val lib = testLibrary(db)
        runBlocking {
            lib.setDensity(LayoutScreen.HISTORY, FeedDensity.AUTO)
            db.history().upsert(HistoryEntry("s", "c", ContentType.COMIC, "Comic", "u", lastWatchedAtMillis = 2))
            db.history().upsert(HistoryEntry("s", "v", ContentType.VIDEO, "Video", "u", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistorySection(lib, {}, 800.dp, SectionBar("History", null)) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        val all = onAllNodesWithTag("card-thumb", useUnmergedTree = true)
        val ratios = (0..1).map { all[it].getBoundsInRoot().let { b -> b.height.value / b.width.value } }.sorted()
        assertEquals(9f / 16f, ratios[0], 0.01f)
        assertEquals(1.5f, ratios[1], 0.01f)
    }
}
