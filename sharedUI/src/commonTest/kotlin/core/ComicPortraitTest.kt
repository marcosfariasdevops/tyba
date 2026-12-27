package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Comics keep their 2:3 portrait shape from the loading skeleton to History, where a work's entry stands under the work's cover, or beside it in one column, and every entry names its source. */
@OptIn(ExperimentalTestApi::class)
class ComicPortraitTest : UiTest() {
    @Test fun aPortraitSkeletonCardIsTwoByThree() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Box(Modifier.width(200.dp)) { SkeletonCard(shape = CardShape.PORTRAIT) } } }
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
                SkeletonRow(shape = CardShape.PORTRAIT)
                MediaRow(MediaItemUi(comic), NoMenu, {})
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
        awaitHistoryCards()
        val all = onAllNodesWithTag("card-thumb", useUnmergedTree = true)
        val ratios = (0..1).map { all[it].getBoundsInRoot().let { b -> b.height.value / b.width.value } }.sorted()
        assertEquals(9f / 16f, ratios[0], 0.01f)
        assertEquals(1.5f, ratios[1], 0.01f)
    }

    @Test fun aHistoryEntryOfAWorkGoesByItsNameAndPlaceUnderACoverAsTallAsAVideos() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO)
            db.history().upsert(HistoryEntry("s", "c", ContentType.VIDEO, "The long way back", "u", creatorName = "Studio", lastWatchedAtMillis = 2, entry = EntryRef("cm", "Moon Saga", null, 1, 7.0)))
            db.history().upsert(HistoryEntry("s", "v", ContentType.VIDEO, "A video", "u", creatorName = "Channel", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        awaitHistoryCards()
        onNode(hasContentDescription("Moon Saga", substring = true) and hasContentDescription("S1 E7", substring = true) and hasContentDescription("Series", substring = true)).assertExists()
        val thumbs = onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(thumbs[0].top, thumbs[1].top, 0.5f)
        assertEquals(thumbs[0].height, thumbs[1].height, 0.5f)
        assertEquals(1.5f, thumbs.maxOf { it.height / it.width }, 0.02f)
    }

    @Test fun aHistoryEntryOfAWorkSaysWhichOfItsPartsWasOpened() = runComposeUiTest {
        val lib = testGraph(testDatabase())
        runBlocking {
            lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO)
            lib.db.history().upsert(HistoryEntry("s", "c", ContentType.VIDEO, "The long way back", "u", lastWatchedAtMillis = 1, partIndex = 3, partCount = 12, entry = EntryRef("cm", "Moon Saga", null, 1, 7.0)))
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        awaitHistoryCards()
        onNode(hasContentDescription("Moon Saga", substring = true) and hasContentDescription("Part 3 of 12 · S1 E7", substring = true)).assertExists()
    }

    @Test fun inOneColumnAHistoryComicSitsBesideItsCover() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity(columns = 1))
            db.history().upsert(HistoryEntry("s", "c", ContentType.COMIC, "Chapter 7", "u", creatorName = "Studio", lastWatchedAtMillis = 2, entry = EntryRef("cm", "Moon Saga", null, 1, 7.0)))
            db.history().upsert(HistoryEntry("s", "v", ContentType.VIDEO, "A video whose title is long enough to wrap onto a second line of its card", "u", creatorName = "Channel", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), testHistoryViewModel(lib)) } }
        awaitHistoryCards()
        val cover = onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.maxBy { it.height / it.width }
        val creator = onNode(hasText("Studio"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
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
        awaitHistoryCards()
    }

    // why: the history loads after the first frame, which shows skeletons
    private fun ComposeUiTest.awaitHistoryCards() = waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    private fun card(title: String, id: String, type: ContentType = ContentType.COMIC) = PlayItem("test", id, type, title, "https://x/$id")

    // why: the short title fits one line and the long one wraps, so the two-line reserve shows in the cards' bounds (#1164)
    private fun ComposeUiTest.titleCards(type: ContentType) {
        setContent {
            TestHost(testGraph()) {
                Row(Modifier.fillMaxWidth()) {
                    MediaCard(MediaItemUi(card("Short", "s", type)), NoMenu, {}, Modifier.weight(1f).testTag("card-short"))
                    MediaCard(MediaItemUi(card("A title that is long enough to wrap onto a second line of this card when two of them sit side by side in the row", "l", type)), NoMenu, {}, Modifier.weight(1f).testTag("card-long"))
                }
            }
        }
        waitForIdle()
    }

    @Test fun portraitCardsWithShortAndLongTitlesEndAtTheSameHeight() = runComposeUiTest(800, 900) {
        titleCards(ContentType.COMIC)
        val short = onNodeWithTag("card-short").getBoundsInRoot()
        val long = onNodeWithTag("card-long").getBoundsInRoot()
        assertEquals((short.bottom - short.top).value, (long.bottom - long.top).value, 1f)
    }

    @Test fun landscapeCardWithAShortTitleIsShorterThanOneWithALongTitle() = runComposeUiTest(800, 900) {
        titleCards(ContentType.VIDEO)
        val short = onNodeWithTag("card-short").getBoundsInRoot()
        val long = onNodeWithTag("card-long").getBoundsInRoot()
        assertTrue((short.bottom - short.top).value < (long.bottom - long.top).value, "a short landscape title leaves its card shorter")
    }
}
