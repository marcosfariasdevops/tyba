package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoticesHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** What the Feed's Inbox does with its groups (docs/ui.md): marking entries, groups and the whole list seen, each with an undo, and its empty states. */
@OptIn(ExperimentalTestApi::class)
class FeedInboxTest : UiTest() {
    private val now = System.currentTimeMillis()

    private fun item(id: String, creator: String, type: ContentType = ContentType.VIDEO, at: Long = now) = FeedItem("rss", id, creator, creator.replaceFirstChar { it.uppercase() }, type, "Title $id", "u$id", publishedAtMillis = at, fetchedAtMillis = at)

    private fun chapter(id: String, number: Double, at: Long) = item(id, "scans", ContentType.COMIC, at).copy(entry = EntryRef("work", "The Work", sectionId = "s", section = 1, number = number))

    private fun library(vararg items: FeedItem): TestGraph = testGraph(testDatabase()).also { lib ->
        runBlocking {
            items.distinctBy { it.creatorId }.forEach { lib.db.subscriptions().upsert(Subscription(it.source, it.creatorId, it.creatorName, uploadGapMillis = HOUR, family = it.type.name)) }
            lib.publish(items.toList())
        }
    }

    private fun pendingIds(lib: TestGraph): Set<String> = runBlocking { lib.db.inbox().list() }.filter { it.ackAtMillis == null }.mapTo(HashSet()) { it.itemId }

    private fun group(creator: String, source: String = "rss") = "feed-inbox-group-publisher/$source/$creator"

    private fun menu(id: String) = "feed-inbox-menu-$id"

    private fun more(id: String) = "feed-inbox-more-$id"

    /** Opens the Inbox of [lib] with the app's snackbar over it, and waits for [first]. */
    private fun ComposeUiTest.openInbox(lib: TestGraph, first: String, shell: () -> Shell = { testShell() }, keyboard: KeyboardMode? = null, onPlay: (PlayItem) -> Unit = {}) {
        setContent {
            TestHost(lib, shell = shell()) {
                keyboard?.Capture()
                Box {
                    FeedScreen(onPlay, onOpenSubscriptions = {})
                    NoticesHost(LocalNotices.current.host, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasTestTag(first))
    }

    private fun ComposeUiTest.gone(tag: String) = waitUntil { onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() }

    private fun ComposeUiTest.undo() {
        waitUntilAtLeastOneExists(hasText("Undo"))
        onNodeWithText("Undo").performClick()
    }

    private fun ComposeUiTest.pick(menu: String, label: String) {
        onNodeWithTag(menu, useUnmergedTree = true).performClick()
        // why: the list's own button says the same as the menu's "older than" row
        val row = hasText(label) and hasAnyAncestor(isPopup())
        waitUntilAtLeastOneExists(row)
        onNode(row).performClick()
    }

    @Test fun openingAnEntryAcknowledgesOnlyIt() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - HOUR), item("b1", "beta"))
        val played = mutableListOf<String>()
        openInbox(lib, group("alpha")) { played += it.itemId }
        waitUntilAtLeastOneExists(hasText("Title a2"))

        onNodeWithText("Title a2").performClick()

        waitUntil { pendingIds(lib) == setOf("a1", "b1") }
        assertEquals(listOf("a2"), played)
        waitUntilAtLeastOneExists(hasText("Title a1"))
    }

    @Test fun anEntryMarkedSeenLeavesTheListAndUndoBringsItBack() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - HOUR))
        openInbox(lib, group("alpha"))
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1"))
        onNodeWithTag("feed-inbox-seen-rss/a1").assertTouchHeightIsEqualTo(48.dp).assertContentDescriptionEquals("Mark seen").performClick()

        gone("feed-inbox-seen-rss/a1")
        assertEquals(setOf("a2"), pendingIds(lib))
        assertTrue(runBlocking { lib.db.history().list() }.isEmpty(), "marking seen is not finishing")
        waitUntilAtLeastOneExists(hasText("1 marked seen"))
        undo()

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1"))
        assertEquals(setOf("a1", "a2"), pendingIds(lib))
    }

    @Test fun aGroupMarkedSeenFromItsMenuComesBackWithUndo() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha"), item("b1", "beta"))
        openInbox(lib, group("alpha"))

        pick(menu("publisher/rss/alpha"), "Mark all 2 seen")

        gone(group("alpha"))
        onNodeWithTag(group("beta")).assertExists()
        waitUntilAtLeastOneExists(hasText("2 marked seen"))
        undo()
        waitUntilAtLeastOneExists(hasTestTag(group("alpha")))
        assertEquals(setOf("a1", "a2", "b1"), pendingIds(lib))
    }

    @Test fun theUndoOnScreenIsTheLatestActs() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha"), item("b1", "beta"))
        openInbox(lib, group("alpha"))
        pick(menu("publisher/rss/alpha"), "Mark all 2 seen")
        waitUntilAtLeastOneExists(hasText("2 marked seen"))

        pick(menu("publisher/rss/beta"), "Mark seen")

        waitUntilAtLeastOneExists(hasText("1 marked seen"))
        onNodeWithText("2 marked seen").assertDoesNotExist()
        undo()
        waitUntil { pendingIds(lib) == setOf("b1") }
    }

    @Test fun anOpenGroupStaysOpenThroughRecentAndAResize() = runComposeUiTest(500, 900) {
        val lib = library(*listOf("alpha", "beta").flatMap { c -> (1..3).map { item("${c.first()}$it", c, at = now - it * HOUR) } }.toTypedArray())
        var shell by mutableStateOf(testShell())
        openInbox(lib, group("alpha"), shell = { shell })
        onNodeWithTag(more("publisher/rss/alpha")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a3"))

        onNodeWithTag("feed-mode-recent").performClick()
        gone("feed-inbox-seen-rss/a3")
        onNodeWithTag("feed-mode-inbox").performClick()

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a3"))
        onNodeWithTag("feed-inbox-seen-rss/b3").assertDoesNotExist()

        shell = testShell(rail = true)
        waitForIdle()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a3"))
    }

    @Test fun anOpenGroupKeepsItsPlaceThroughRecent() = runComposeUiTest(500, 900) {
        val lib = library(*(10..49).map { item("a$it", "alpha", at = now - it * 1_000L) }.toTypedArray())
        openInbox(lib, group("alpha"))
        onNodeWithTag(more("publisher/rss/alpha")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a49"))
        onNodeWithTag("feed-inbox-list").performScrollToNode(hasTestTag("feed-inbox-seen-rss/a43"))
        waitForIdle()
        // why: the bar left with the scroll, and a little of it back brings its buttons
        onNodeWithTag("feed-inbox-list").performTouchInput { swipeDown(centerY, centerY + 150f) }
        waitForIdle()
        onNodeWithTag("feed-inbox-seen-rss/a40").assertExists()

        onNodeWithTag("feed-mode-recent").performClick()
        gone("feed-inbox-seen-rss/a40")
        onNodeWithTag("feed-mode-inbox").performClick()

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a40"))
    }

    @Test fun aGroupLeadsToItsWorkOrChannelAndMarksNothing() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), chapter("ch1", 1.0, now))
        val stack = NavState()
        val shell = testShell(stack = stack)
        openInbox(lib, group("alpha"), shell = { shell })

        pick(menu("publisher/rss/alpha"), "Go to channel")
        waitForIdle()
        assertEquals("alpha", (stack.shown.last() as ChannelRoute).creatorId)

        pick(menu("series/rss/work"), "Go to series")
        waitForIdle()
        assertEquals("work", (stack.shown.last() as SeriesRoute).seriesId)
        assertEquals(setOf("a1", "ch1"), pendingIds(lib))
    }

    @Test fun theOlderThanQuestionStaysThroughAResize() = runComposeUiTest(500, 900) {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - 40 * DAY), item("b1", "beta", at = now - 40 * DAY))
        var shell by mutableStateOf(testShell())
        openInbox(lib, group("alpha"), shell = { shell })
        pick(menu("publisher/rss/alpha"), "Mark seen older than…")
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-older-30"))

        shell = testShell(rail = true)
        waitForIdle()

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-older-30"))
        onNodeWithTag("feed-inbox-older-30").performClick()
        waitUntil { pendingIds(lib) == setOf("a1", "b1") }
        gone("feed-inbox-older-dialog")
    }

    @Test fun markAllNamesTheFilterItReachesAndLeavesTheRestPending() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("c1", "comics", ContentType.COMIC))
        openInbox(lib, group("alpha"))
        onNodeWithTag("feed-inbox-mark-all").assertTextEquals("Mark all seen")
        onNodeWithTag("feed-media-COMICS").performClick()
        gone(group("alpha"))
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-mark-all") and hasText("Mark seen: Comics"))

        onNodeWithTag("feed-inbox-mark-all").performClick()

        waitUntil { pendingIds(lib) == setOf("a1") }
        waitUntilAtLeastOneExists(hasText("Nothing matches these filters."))
        onNodeWithTag("feed-media-all").performClick()
        waitUntilAtLeastOneExists(hasTestTag(group("alpha")))
        onNodeWithTag("feed-inbox-mark-all").assertTextEquals("Mark all seen").performClick()
        waitUntilAtLeastOneExists(hasText("All caught up"))
        assertTrue(pendingIds(lib).isEmpty())
    }

    @Test fun aSearchFindsEntriesAndItsActsReachOnlyThem() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - HOUR), item("b1", "beta"))
        openInbox(lib, group("alpha"))

        onNodeWithTag("bar-search").performClick()
        onAllNodes(hasSetTextAction()).onLast().performTextInput("title A2")

        gone(group("beta"))
        waitUntilAtLeastOneExists(hasText("1 new", substring = true))
        pick(menu("publisher/rss/alpha"), "Mark seen")

        waitUntil { pendingIds(lib) == setOf("a1", "b1") }
    }

    @Test fun aMixedGroupShowsCountsAndMarksOnlyThePickedMedium() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", ContentType.COMIC), item("a3", "alpha", ContentType.COMIC))
        openInbox(lib, group("alpha"))
        onNodeWithText("3 new", substring = true).assertExists()
        onNodeWithTag("feed-media-COMICS").performClick()
        waitUntilAtLeastOneExists(hasText("2 new", substring = true))

        pick(menu("publisher/rss/alpha"), "Mark all 2 seen")

        waitUntil { pendingIds(lib) == setOf("a1") }
    }

    @Test fun aGroupNamesEachFamilyOfItsEntries() = runComposeUiTest {
        val lib = library(
            item("a1", "alpha"),
            item("a2", "alpha", ContentType.PODCAST),
            item("e1", "show").copy(entry = EntryRef("saga", "The Saga", number = 1.0)),
        )
        openInbox(lib, group("alpha"))
        onNodeWithText("Video, Podcast · 2 new").assertExists()
        onNodeWithText("Series · 1 new").assertExists()

        onNodeWithTag("feed-media-SERIES").performClick()

        gone(group("alpha"))
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-series/rss/saga"))
        onNodeWithTag("feed-inbox-mark-all").assertTextEquals("Mark seen: Series")
    }

    @Test fun olderThanOffersTheAgesThatReachTheOldestEntryAndLeavesNewerOnes() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - 40 * DAY), item("b1", "beta"))
        openInbox(lib, group("alpha"))
        pick(menu("publisher/rss/alpha"), "Mark seen older than…")
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-older-30"))
        onNodeWithTag("feed-inbox-older-1").assertExists()
        onNodeWithTag("feed-inbox-older-90").assertDoesNotExist()

        onNodeWithTag("feed-inbox-older-30").performClick()

        waitUntil { pendingIds(lib) == setOf("a1", "b1") }
        gone("feed-inbox-older-dialog")
        waitUntilAtLeastOneExists(hasText("1 marked seen"))
        undo()
        waitUntil { pendingIds(lib) == setOf("a1", "a2", "b1") }
    }

    @Test fun olderThanOverTheWholeListReachesEveryGroup() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - 9 * DAY), item("b1", "beta", at = now - 10 * DAY))
        openInbox(lib, group("alpha"))
        onNodeWithTag("feed-inbox-older-than").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-older-7"))
        onNodeWithTag("feed-inbox-older-30").assertDoesNotExist()
        onNodeWithTag("feed-inbox-older-7").performClick()
        waitUntil { pendingIds(lib) == setOf("a1") }
    }

    @Test fun olderThanIsOffWhileEveryEntryIsFromToday() = runComposeUiTest {
        openInbox(library(item("a1", "alpha")), group("alpha"))
        onNodeWithTag("feed-inbox-older-than").assertIsNotEnabled()
    }

    @Test fun theButtonOfAWorkOpensTheNextOneInReadingOrder() = runComposeUiTest {
        // why: the later chapter came out first, so the order of arrival is not the reading order
        val lib = library(chapter("ch3", 3.0, now - 3 * HOUR), chapter("ch2", 2.0, now - HOUR), chapter("ch4", 4.0, now))
        val played = mutableListOf<String>()
        openInbox(lib, "feed-inbox-group-series/rss/work") { played += it.itemId }

        onNodeWithTag("feed-inbox-open-series/rss/work").assertTouchHeightIsEqualTo(48.dp).assertContentDescriptionEquals("Read chapter 2 · Title ch2").performClick()

        waitUntil { played.isNotEmpty() }
        assertEquals(listOf("ch2"), played)
        waitUntil { pendingIds(lib) == setOf("ch3", "ch4") }
    }

    @Test fun theButtonOfAChannelOpensItsNewestAndTheMenuItsOldest() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - HOUR), item("a3", "alpha", at = now - 2 * HOUR), item("b1", "beta"))
        val played = mutableListOf<String>()
        openInbox(lib, group("alpha")) { played += it.itemId }
        onNodeWithTag("feed-inbox-open-publisher/rss/beta").assertContentDescriptionEquals("Watch · Title b1")
        onNodeWithTag("feed-inbox-open-publisher/rss/alpha").assertContentDescriptionEquals("Watch newest · Title a1").performClick()
        waitUntil { pendingIds(lib) == setOf("a2", "a3", "b1") }

        pick(menu("publisher/rss/alpha"), "Open the oldest one")

        waitUntil { pendingIds(lib) == setOf("a2", "b1") }
        assertEquals(listOf("a1", "a3"), played)
    }

    @Test fun aCardOpensInStepsAndClosesAgain() = runComposeUiTest(500, 900) {
        val lib = library(*(10..69).map { item("a$it", "alpha", at = now - it * 1_000L) }.toTypedArray())
        val card = "publisher/rss/alpha"
        openInbox(lib, group("alpha"))
        onNodeWithTag("feed-inbox-seen-rss/a12").assertDoesNotExist()
        onNodeWithTag(more(card)).assertTextEquals("+58 more").performClick()

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a59"))
        onNodeWithTag("feed-inbox-seen-rss/a60").assertDoesNotExist()
        assertEquals(60, pendingIds(lib).size, "listing entries marks none of them")
        onNodeWithTag("feed-inbox-list").performScrollToNode(hasTestTag(more(card)))
        onNodeWithTag(more(card)).performScrollTo().assertTextEquals("+10 more").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a69"))

        onNodeWithTag(more(card)).performScrollTo().assertTextEquals("Show less").performClick()

        gone("feed-inbox-seen-rss/a12")
        onNodeWithTag("feed-inbox-open-$card").assertIsDisplayed()
        onNodeWithTag(more(card)).assertTextEquals("+58 more")
    }

    @Test fun aCardKeepsItsPlaceWhenItsNewestEntryIsMarkedSeen() = runComposeUiTest(500, 900) {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - 2 * HOUR), item("b1", "beta", at = now - HOUR))
        openInbox(lib, group("beta"))
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1"))

        onNodeWithTag("feed-inbox-seen-rss/a1").performClick()

        gone("feed-inbox-seen-rss/a1")
        assertTrue(isAbove(group("alpha"), group("beta")), "alpha moved below beta")
    }

    @Test fun aCardThatHoldsACopyOfTheOpenedEntryKeepsItsPlaceToo() = runComposeUiTest(500, 1400) {
        val shared = item("a1", "alpha").copy(title = "The same video", durationSeconds = 600)
        val lib = library(
            shared,
            item("a2", "alpha", at = now - 5 * HOUR),
            shared.copy(source = "web", itemId = "b1", creatorId = "beta", creatorName = "Beta", publishedAtMillis = now - HOUR),
            item("b2", "beta", at = now - 6 * HOUR).copy(source = "web"),
            item("c1", "gamma", at = now - 2 * HOUR),
        )
        // why: linked after both were recorded, so the two copies keep a key each and are listed under both works
        runBlocking {
            val subs = lib.db.subscriptions().list().associateBy { it.creatorId }
            lib.mediaLinkRepository.newMediaLink(subs.getValue("alpha").asMember(), subs.getValue("beta").asMember())
        }
        openInbox(lib, group("gamma"))
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-web/b1"))
        assertTrue(isAbove(group("beta", "web"), group("gamma")))

        onNodeWithTag("feed-inbox-open-publisher/rss/alpha").performClick()
        waitUntil { "a1" !in pendingIds(lib) }
        runBlocking { lib.history.recordProgress(shared.toPlayItem(), positionMillis = 60_000, durationMillis = 600_000, live = false) }

        gone("feed-inbox-seen-web/b1")
        assertTrue(isAbove(group("alpha"), group("beta", "web")), "alpha moved below beta")
        assertTrue(isAbove(group("beta", "web"), group("gamma")), "beta moved below gamma")
    }

    private fun ComposeUiTest.isAbove(first: String, second: String): Boolean {
        val (top, below) = listOf(first, second).map { onAllNodesWithTag(it).fetchSemanticsNodes().singleOrNull()?.positionInRoot?.y ?: return false }
        return top < below
    }

    @Test fun aSearchOrdersTheCardsByWhatItFinds() = runComposeUiTest(500, 900) {
        val lib = library(
            item("a1", "alpha"),
            item("a2", "alpha", at = now - 2 * HOUR).copy(title = "match a"),
            item("b1", "beta", at = now - HOUR).copy(title = "match b"),
        )
        openInbox(lib, group("beta"))
        waitUntil { isAbove(group("alpha"), group("beta")) }

        onNodeWithTag("bar-search").performClick()
        onAllNodes(hasSetTextAction()).onLast().performTextInput("match")

        gone("feed-inbox-seen-rss/a1")
        waitUntil { isAbove(group("beta"), group("alpha")) }
    }

    @Test fun aChipOrdersTheCardsByWhatItLeavesAfterAMarkToo() = runComposeUiTest(500, 900) {
        val lib = library(
            item("a1", "alpha"),
            item("a2", "alpha", ContentType.COMIC, at = now - 2 * HOUR),
            item("b1", "beta", ContentType.COMIC, at = now - HOUR),
        )
        openInbox(lib, group("beta"))
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1"))
        onNodeWithTag("feed-media-COMICS").performClick()
        gone("feed-inbox-seen-rss/a1")
        waitUntil { isAbove(group("beta"), group("alpha")) }
        onNodeWithTag("feed-media-all").performClick()
        waitUntil { isAbove(group("alpha"), group("beta")) }

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1"))
        onNodeWithTag("feed-inbox-seen-rss/a1").performClick()
        gone("feed-inbox-seen-rss/a1")
        assertTrue(isAbove(group("alpha"), group("beta")), "a marked card keeps its place")
        onNodeWithTag("feed-media-COMICS").performClick()

        waitUntil { isAbove(group("beta"), group("alpha")) }
    }

    @Test fun aClearedWorkComesBackToItsPlaceWithUndo() = runComposeUiTest(500, 900) {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - 2 * HOUR), item("b1", "beta", at = now - HOUR))
        openInbox(lib, group("beta"))
        for (id in listOf("a1", "a2")) {
            waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/$id"))
            onNodeWithTag("feed-inbox-seen-rss/$id").performClick()
            gone("feed-inbox-seen-rss/$id")
        }
        gone(group("alpha"))
        waitUntil { pendingIds(lib) == setOf("b1") }

        undo()

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a2"))
        onNodeWithTag("feed-inbox-seen-rss/a1").assertDoesNotExist()
        assertTrue(isAbove(group("alpha"), group("beta")), "the undo brought alpha back below beta")
    }

    @Test fun aNumberTheTitleLeavesOutIsNamedBeforeIt() = runComposeUiTest {
        openInbox(library(chapter("ch2", 7.0, now), item("a1", "alpha")), "feed-inbox-group-series/rss/work")
        onNodeWithText("Title a1").assertExists()
        onNodeWithText("Ch. 7 · Title ch2").assertExists()
    }

    @Test fun keyboardFocusMovesToTheNextCardWhenOneLeaves() = runComposeUiTest(500, 900) {
        val keyboard = KeyboardMode()
        openInbox(library(item("a1", "alpha"), item("b1", "beta", at = now - HOUR)), group("beta"), keyboard = keyboard)
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1"))
        runOnIdle { keyboard.use() }
        onNodeWithTag("feed-inbox-seen-rss/a1").requestFocus()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1") and isFocused())

        onNodeWithTag("feed-inbox-seen-rss/a1").performKeyInput { pressKey(Key.Enter) }

        gone(group("alpha"))
        waitUntilAtLeastOneExists(isFocused() and hasAnyAncestor(hasTestTag(menu("publisher/rss/beta"))))
    }

    @Test fun keyboardFocusMovesToTheNextCardWhenAMenuClearsOne() = runComposeUiTest(500, 900) {
        val keyboard = KeyboardMode()
        openInbox(library(item("a1", "alpha"), item("a2", "alpha"), item("b1", "beta", at = now - HOUR)), group("beta"), keyboard = keyboard)
        runOnIdle { keyboard.use() }
        val button = hasClickAction() and hasAnyAncestor(hasTestTag(menu("publisher/rss/alpha")))
        onNode(button).requestFocus()
        waitUntilAtLeastOneExists(button and isFocused())
        onNode(button).performKeyInput { pressKey(Key.Enter) }
        val row = hasText("Mark all 2 seen") and hasAnyAncestor(isPopup())
        waitUntilAtLeastOneExists(row)

        // why: a click would switch to touch mode, where the menu's button gives up its focus
        onNode(row).performSemanticsAction(SemanticsActions.OnClick)

        gone(group("alpha"))
        waitUntilAtLeastOneExists(isFocused() and hasAnyAncestor(hasTestTag(menu("publisher/rss/beta"))))
    }

    @Test fun keyboardFocusStaysOnTheCardThatCloses() = runComposeUiTest(500, 900) {
        val keyboard = KeyboardMode()
        val lib = library(*(10..69).map { item("a$it", "alpha", at = now - it * 1_000L) }.toTypedArray())
        openInbox(lib, group("alpha"), keyboard = keyboard)
        val less = "feed-inbox-less-publisher/rss/alpha"
        onNodeWithTag(more("publisher/rss/alpha")).performClick()
        waitUntilAtLeastOneExists(hasTestTag(less))
        runOnIdle { keyboard.use() }
        onNodeWithTag(less).requestFocus()
        waitUntilAtLeastOneExists(hasTestTag(less) and isFocused())

        onNodeWithTag(less).performKeyInput { pressKey(Key.Enter) }

        gone(less)
        waitUntilAtLeastOneExists(hasTestTag(more("publisher/rss/alpha")) and isFocused())
    }

    @Test fun keyboardFocusStaysInTheListWhenARowLeaves() = runComposeUiTest {
        val lib = library(item("a1", "alpha"), item("a2", "alpha", at = now - HOUR))
        val keyboard = KeyboardMode()
        openInbox(lib, group("alpha"), keyboard = keyboard)
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1"))
        // why: the click left touch mode on, where Android gives a button no focus, so only a keyboard user can be in this place
        runOnIdle { keyboard.use() }
        onNodeWithTag("feed-inbox-seen-rss/a1").requestFocus()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-seen-rss/a1") and isFocused())

        onNodeWithTag("feed-inbox-seen-rss/a1").performKeyInput { pressKey(Key.Enter) }

        gone("feed-inbox-seen-rss/a1")
        waitUntilAtLeastOneExists(isFocused() and hasAnyAncestor(hasTestTag("feed-inbox-list")))
    }

    @Test fun anInboxWithNothingFollowedLeadsToSubscriptions() = runComposeUiTest {
        openInbox(library(), "feed-mode-inbox")
        waitUntilAtLeastOneExists(hasText("Go to Subscriptions"))
        onNodeWithText("All caught up").assertDoesNotExist()
    }

    @Test fun recentWithNothingNewNamesItsWindow() = runComposeUiTest {
        val lib = library(item("a1", "alpha", at = now - 60 * DAY))
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Nothing new in the last 14 days."))
        waitUntilAtLeastOneExists(hasText("1 group with older items in the Inbox"))
    }

    @Test fun theFeedDestinationCountsThePendingGroups() = runComposeUiTest(1300, 900) {
        val lib = library(item("a1", "alpha"), item("a2", "alpha"), item("b1", "beta"))
        setContent { TestApp(lib, testPlayerUi(lib)) }
        waitUntilAtLeastOneExists(hasContentDescription("2 groups pending in the Inbox"), timeoutMillis = 15_000)

        runBlocking { lib.inbox.acknowledgeGroup(InboxGroupKey.Publisher("rss", "alpha")) }
        waitUntilAtLeastOneExists(hasContentDescription("1 group pending in the Inbox"))

        runBlocking { lib.inbox.acknowledgeGroup(InboxGroupKey.Publisher("rss", "beta")) }
        waitUntil { onAllNodes(hasContentDescription("pending in the Inbox", substring = true)).fetchSemanticsNodes().isEmpty() }
    }
}
