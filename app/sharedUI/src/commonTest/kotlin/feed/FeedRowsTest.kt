package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FEED_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

private const val DAY = 24 * 3_600_000L

/** Recent's mixed grid (docs/ui.md): cards of every shape in rows of one height, the day over its first card, on the real screen. */
@OptIn(ExperimentalTestApi::class)
class FeedRowsTest : UiTest() {
    private val now = System.currentTimeMillis()

    private fun item(id: String, type: ContentType, ageMillis: Long) = FeedItem("rss", id, "c", "Alpha", type, "Card $id", "u-$id", publishedAtMillis = now - ageMillis, fetchedAtMillis = now)

    private fun library(items: List<FeedItem>, density: FeedDensity? = null) = testGraph(testDatabase()).also { lib ->
        runBlocking {
            if (density != null) lib.prefs.set(LayoutScreen.FEED.pref, density)
            lib.db.subscriptions().upsert(Subscription("rss", "c", "Alpha"))
            lib.db.feed().upsertAll(items)
        }
    }

    private val mixed = listOf(
        item("video", ContentType.VIDEO, 1_000),
        item("comic", ContentType.COMIC, 2_000),
        item("song", ContentType.MUSIC, 3_000),
        // why: two days back is another day whatever the hour the test runs at
        item("old", ContentType.VIDEO, 2 * DAY),
    )

    private fun ComposeUiTest.art(id: String): SemanticsNodeInteraction = onNode(hasTestTag("card-thumb") and hasAnyAncestor(hasContentDescription("Card $id", substring = true)), useUnmergedTree = true)

    // why: its name is a date, and Today is the only other heading
    private fun ComposeUiTest.olderDay() = onNode(isHeading() and !hasText("Today"))

    private fun assertNear(expected: Dp, actual: Dp, what: String) = assertTrue(abs((expected - actual).value) <= 1.5f, "$what: expected $expected, was $actual")

    @Test fun aRowFillsTheWidthAtOneHeightWhateverItMixes() = runComposeUiTest(824, 900) {
        val lib = library(mixed)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Card old", substring = true))
        val art = mixed.map { art(it.itemId).getBoundsInRoot() }
        art.forEach {
            assertNear(art[0].top, it.top, "top")
            assertNear(art[0].bottom, it.bottom, "bottom")
        }
        val _ = art.zipWithNext { left, right -> assertNear(16.dp, right.left - left.right, "gap") }
        assertNear(art[0].left, 824.dp - art.last().right, "the two margins")
    }

    @Test fun aDayThatStartsMidRowIsNamedOverItsFirstCard() = runComposeUiTest(824, 900) {
        val lib = library(mixed)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Card old", substring = true))
        val today = onNodeWithText("Today").getBoundsInRoot()
        assertNear(art("video").getBoundsInRoot().left, today.left, "Today")
        val old = art("old").getBoundsInRoot()
        val label = olderDay().getBoundsInRoot()
        assertNear(old.left, label.left, "the older day")
        assertNear(today.top, label.top, "the labels' line")
        assertTrue(label.bottom <= old.top)
    }

    @Test fun aNarrowCardKeepsAMenuButtonOfFullSize() = runComposeUiTest(390, 900) {
        val lib = library(mixed)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Card comic", substring = true))
        val more = onNode(hasClickAction() and hasAnyDescendant(hasContentDescription("More")) and hasAnyAncestor(hasContentDescription("Card comic", substring = true)), useUnmergedTree = true)
        // why: these bounds are cut by the card's shape, as its taps are
        val target = more.fetchSemanticsNode().boundsInRoot
        with(density) {
            assertTrue(target.width.toDp() >= 48.dp, "$target")
            assertTrue(target.height.toDp() >= 48.dp, "$target")
        }
        more.performClick()
        waitUntilAtLeastOneExists(isPopup() or isDialog())
    }

    @Test fun theCountLineOfAGroupShowsAndHidesItsEntries() = runComposeUiTest(824, 900) {
        val episodes = (1..3).map { item("e$it", ContentType.VIDEO, it * 1_000L).copy(entry = EntryRef("saga", "The Saga", number = it.toDouble())) }
        val lib = library(episodes + mixed.first().copy(publishedAtMillis = now - 9_000))
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("3 episodes", substring = true))
        onNode(hasContentDescription("Card e2", substring = true)).assertDoesNotExist()

        onNode(hasText("3 episodes", substring = true)).assertHeightIsAtLeast(48.dp).performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Card e2", substring = true))

        onNode(hasText("3 episodes", substring = true)).performClick()
        waitUntil { onAllNodes(hasContentDescription("Card e2", substring = true)).fetchSemanticsNodes().isEmpty() }
    }

    /** A cover beside a video on a phone is so narrow that its count line runs under the menu button. */
    @Test fun aNarrowGroupsCountLineLeavesItsTitleAndMenuAlone() = runComposeUiTest(360, 900) {
        val episodes = (1..3).map { item("e$it", ContentType.VIDEO, it * 1_000L).copy(entry = EntryRef("saga", "Saga", number = it.toDouble())) }
        val lib = library(episodes + mixed.first().copy(publishedAtMillis = now - 9_000))
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("3 episodes", substring = true))
        val count = onNode(hasText("3 episodes", substring = true)).fetchSemanticsNode().boundsInRoot
        val more = onNode(hasClickAction() and hasAnyDescendant(hasContentDescription("More")) and !hasAnyDescendant(hasTestTag("card-thumb")) and !hasAnyAncestor(hasContentDescription("Card video", substring = true)), useUnmergedTree = true)
        val title = onNode(hasText("Saga"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val menu = more.fetchSemanticsNode().boundsInRoot
        with(density) { assertTrue(count.height.toDp() >= 48.dp && menu.width.toDp() >= 48.dp, "$count $menu") }
        assertTrue(count.right > menu.left, "the count line runs under the menu here")
        assertTrue(count.top >= title.bottom, "$count is clear of the title $title")
        assertTrue(count.top >= menu.bottom, "$count is clear of the menu $menu")

        more.performClick()
        waitUntilAtLeastOneExists(isPopup() or isDialog())
        onNode(hasContentDescription("Card e2", substring = true)).assertDoesNotExist()
    }

    @Test fun scrollingToTheEndOfTheRowsLoadsTheNextPage() = runComposeUiTest(824, 900) {
        val count = FEED_PAGE + 20
        val lib = library(List(count) { item("p$it", if (it % 2 == 0) ContentType.VIDEO else ContentType.BOOK, it * 1_000L) })
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Card p0", substring = true))
        for (last in listOf(FEED_PAGE - 1, count - 1)) {
            // why: the next page loads off the main thread, so the card only exists once it has landed
            waitUntil(timeoutMillis = 10_000) {
                val _ = runCatching { onNode(hasScrollToIndexAction() and !hasAnyAncestor(hasTestTag("feed-highlights"))).performScrollToIndex(last) }
                onAllNodes(hasContentDescription("Card p$last", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test fun theListDensityKeepsAHeaderPerDay() = runComposeUiTest(824, 900) {
        val lib = library(mixed, FeedDensity.LIST)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Card old", substring = true))
        val song = onNode(hasContentDescription("Card song", substring = true)).getBoundsInRoot()
        val label = olderDay().getBoundsInRoot()
        assertTrue(label.top >= song.bottom)
    }

    @Test fun aResizeKeepsTheCardBeingRead() = runComposeUiTest(1100, 900) {
        val lib = library(List(60) { item("n$it", if (it % 3 == 0) ContentType.COMIC else ContentType.VIDEO, it * 1_000L) })
        var wide by mutableStateOf(true)
        setContent {
            TestHost(lib, shell = testShell(rail = true)) {
                Box(Modifier.width(if (wide) 1100.dp else 640.dp)) { FeedScreen({}, onOpenSubscriptions = {}) }
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("Card n0", substring = true))
        onNode(hasScrollToIndexAction() and !hasAnyAncestor(hasTestTag("feed-highlights"))).performScrollToIndex(30)
        waitForIdle()
        art("n30").assertIsDisplayed()

        wide = false
        waitForIdle()

        art("n30").assertIsDisplayed()
    }

    @Test fun aPaneDraggedNearlyShutKeepsTheGridItsPlace() = runComposeUiTest(1100, 900) {
        val lib = library(List(60) { item("n$it", if (it % 3 == 0) ContentType.COMIC else ContentType.VIDEO, it * 1_000L) })
        var width by mutableStateOf(1100.dp)
        setContent {
            TestHost(lib, shell = testShell(rail = true)) {
                Box(Modifier.width(width)) { FeedScreen({}, onOpenSubscriptions = {}) }
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("Card n0", substring = true))
        onNode(hasScrollToIndexAction() and !hasAnyAncestor(hasTestTag("feed-highlights"))).performScrollToIndex(30)
        waitForIdle()

        for (narrow in listOf(40.dp, 8.dp)) {
            width = narrow
            waitForIdle()
        }
        width = 1100.dp
        waitForIdle()

        art("n30").assertIsDisplayed()
    }
}
