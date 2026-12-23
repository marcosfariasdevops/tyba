package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.ReopenedPage
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A channel's page (docs/ui.md, "Detail pages"): what it says once, its actions apart from each other, its source's tabs and what it shows without them. */
@OptIn(ExperimentalTestApi::class)
class ChannelPageTest : UiTest() {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val code = """
globalThis.extension = {
  async creator(id) { if (id === "gone") throw new Error("the lamp is out"); return { id, name: "Lantern Films", url: "https://t.test/c", description: "Short pieces about lamps.", subscribers: 1200, tabs: ["videos", "live"], tags: ["lamps"] }; },
  async uploads(id, cursor) {
    if (id === "paged" && cursor === "2") return { items: [{ id: "v3", type: "video", title: "Third film", url: "https://t.test/v3" }] };
    if (id === "broken" && cursor === "2") throw new Error("the second reel is lost");
    return { items: [{ id: "v1", type: "video", title: "First film", url: "https://t.test/v1" }, { id: "v2", type: "video", title: "Second reel", url: "https://t.test/v2" }], nextCursor: id === "c" ? undefined : "2" };
  },
  async tabItems(id) { if (id === "broken") throw new Error("the stream is down"); return { items: [{ id: "l1", type: "video", title: "Past stream", url: "https://t.test/l1" }] }; } };"""

    private val remote = ChannelRoute("t.ext", "c", "Lantern Films")
    private val alpha = Subscription("rss", "https://h/a", "Alpha")
    private val local = ChannelRoute(alpha.source, alpha.creatorId, alpha.name)

    private fun remoteGraph(): TestGraph = testGraph().also {
        val manifest = """{"id":"t.ext","name":"Lamp Source","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["creator"]}"""
        runBlocking { it.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
    }

    private fun localGraph(sub: Subscription): TestGraph = testGraph().also {
        runBlocking {
            it.db.subscriptions().upsert(sub)
            it.db.feed().upsertAll(listOf(FeedItem(sub.source, "a1", sub.creatorId, sub.name, ContentType.VIDEO, "Stored upload", "https://h/a1", publishedAtMillis = 1, fetchedAtMillis = 1)))
        }
    }

    private fun ComposeUiTest.open(graph: TestGraph, route: ChannelRoute, large: Boolean = false, gate: ContentGate = ContentGate(), stack: NavState = NavState()): ChannelViewModel {
        val viewModel = testChannelViewModel(graph, route)
        setContent {
            TestHost(graph, shell = if (large) testShell(rail = true, large = true, stack = stack) else testShell(stack = stack)) {
                CompositionLocalProvider(LocalContentGate provides gate) { ChannelScreen(route, {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { viewModel }) }
            }
        }
        return viewModel
    }

    // why: a card is read by one description, a row by its texts
    private fun item(title: String) = hasText(title, substring = true) or hasContentDescription(title, substring = true)

    @Test fun theSourcesTabsAndAboutAreOneRowAndTheNameShowsOnce() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), remote)
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        onAllNodesWithTag("detail-section").assertCountEquals(2)
        onAllNodesWithText("Lantern Films").assertCountEquals(1)
        onNodeWithText("1.2K subscribers · Lamp Source").assertExists()
        onNodeWithText("Short pieces about lamps.").assertDoesNotExist()
        onNodeWithTag("detail-tab-about").performClick()
        waitForIdle()
        onNodeWithText("Short pieces about lamps.").assertExists()
        onNodeWithText("lamps").assertExists()
        onNodeWithText("Source").assertExists()
        onNodeWithText("Open in browser").assertExists()
    }

    private val more = hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))

    private fun ComposeUiTest.menu(item: String) {
        onNode(more).performClick()
        waitUntilAtLeastOneExists(hasText(item), 5_000)
        onNodeWithText(item).performClick()
        waitForIdle()
    }

    private val field = hasSetTextAction()

    private fun ComposeUiTest.search(text: String) {
        onNodeWithContentDescription("Search this channel").performClick()
        waitUntilAtLeastOneExists(field, 5_000)
        onNode(field).performTextInput(text)
        waitForIdle()
    }

    @Test fun aSearchLeavesTheLoadedUploadsItFindsAndBackEndsIt() = runComposeUiTest(420, 1000) {
        val viewModel = open(remoteGraph(), remote)
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        search("SECOND")
        onNode(field).assertIsFocused()
        onAllNodes(item("Second reel")).onFirst().assertExists()
        onAllNodes(item("First film")).assertCountEquals(0)
        onNodeWithTag("detail-header").assertDoesNotExist()
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()
        assertEquals(null, viewModel.query)
        onNodeWithTag("detail-header").assertExists()
        onAllNodes(item("First film")).onFirst().assertExists()
    }

    @Test fun aSearchThatFindsNothingSaysSoAndClears() = runComposeUiTest(420, 1000) {
        val viewModel = open(remoteGraph(), remote)
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        search("zeppelin")
        onNodeWithText("Nothing matches").assertExists()
        onNodeWithText("Clear search").performClick()
        waitForIdle()
        assertEquals("", viewModel.query)
        onAllNodes(item("First film")).onFirst().assertExists()
    }

    @Test fun aSearchAsksTheSourceForMoreOnlyWhenTheUserDoes() = runComposeUiTest(420, 1000) {
        val graph = remoteGraph()
        runBlocking { graph.prefs.set(autoloadPref(AutoloadList.CHANNEL), false) }
        val viewModel = open(graph, ChannelRoute("t.ext", "paged", "Lantern Films"))
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        search("third")
        runBlocking { graph.prefs.set(autoloadPref(AutoloadList.CHANNEL), true) }
        repeat(5) { waitForIdle() }
        assertEquals(2, viewModel.holder.loaded.value)
        onNodeWithText("Only what has loaded is searched").assertExists()
        onNodeWithText("Load more").performClick()
        waitUntilAtLeastOneExists(item("Third film"), 10_000)
        onNodeWithText("Only what has loaded is searched").assertDoesNotExist()
    }

    @Test fun aSearchOfTheStoredFeedNarrowsIt() = runComposeUiTest(420, 1000) {
        open(localGraph(alpha), local)
        waitUntilAtLeastOneExists(item("Stored upload"), 5_000)
        search("lamp")
        onAllNodes(item("Stored upload")).assertCountEquals(0)
        onNodeWithText("Nothing matches").assertExists()
    }

    @Test fun aTabThatCannotLoadSaysWhyAloneAndTriesAgain() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), ChannelRoute("t.ext", "broken", "Lantern Films"))
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        onNodeWithText("Live").performClick()
        waitUntilAtLeastOneExists(hasText("the stream is down", substring = true), 10_000)
        onNodeWithText("Nothing here yet").assertDoesNotExist()
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(hasText("the stream is down", substring = true), 10_000)
        // why: the other tab is not the one that failed
        onNodeWithText("Videos").performClick()
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        onNodeWithText("the stream is down", substring = true).assertDoesNotExist()
    }

    @Test fun aFurtherPageThatFailsKeepsTheRowsAndWaitsToBeAskedAgain() = runComposeUiTest(420, 1000) {
        val viewModel = open(remoteGraph(), ChannelRoute("t.ext", "broken", "Lantern Films"))
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        // why: the end of so short a list is in view, so its next page is asked for at once
        waitUntil(timeoutMillis = 10_000) { viewModel.holder.state(CreatorTab.VIDEOS).value.moreFailed }
        waitForIdle()
        onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("channel-error"))
        onNodeWithText("the second reel is lost", substring = true).assertExists()
        assertFalse(viewModel.holder.state(CreatorTab.VIDEOS).value.loading)
        onNodeWithText("Try again").assertExists()
    }

    @Test fun aFollowedChannelNamesItsGroupsAndOpensOne() = runComposeUiTest(1300, 900) {
        val graph = localGraph(alpha.copy(description = "Letters from the pier."))
        val id = runBlocking { graph.groups.create("Retro", members = listOf(alpha.key)) }
        val stack = NavState()
        open(graph, local, large = true, stack = stack)
        waitUntilAtLeastOneExists(hasText("Your groups"), 5_000)
        onNodeWithText("Retro").performClick()
        waitForIdle()
        assertTrue(stack.shown.last() is GroupsRoute, "group $id opened ${stack.shown.last()}")
    }

    @Test fun theBellOfAChannelSaysWhenNewUploadsAreOff() = runComposeUiTest(420, 1000) {
        val graph = localGraph(alpha)
        runBlocking { graph.prefs.set(NewUploadsPref, false) }
        open(graph, local)
        waitUntilAtLeastOneExists(hasContentDescription("Notify about uploads"), 5_000)
        onNodeWithContentDescription("Notify about uploads").performClick()
        waitUntilAtLeastOneExists(hasText("Turn on New uploads in Settings"), 5_000)
        onNodeWithText("Show in Inbox").assertExists()
        onNodeWithText("Notify: Always").assertDoesNotExist()
    }

    @Test fun inOneColumnTheViewIsInTheOverflow() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), remote)
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        menu("View")
        waitUntilAtLeastOneExists(hasTestTag("view-options"), 5_000)
    }

    @Test fun anotherTabOfTheSourceShowsItsOwnItems() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), remote)
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        onNodeWithText("Live").performClick()
        waitUntilAtLeastOneExists(item("Past stream"), 10_000)
        onAllNodes(item("First film")).assertCountEquals(0)
    }

    @Test fun onAnExpandedPageAboutIsInThePaneAndTheSourcesTabsStay() = runComposeUiTest(1300, 900) {
        open(remoteGraph(), remote, large = true)
        waitUntilAtLeastOneExists(hasTestTag("detail-section"), 10_000)
        onAllNodesWithTag("detail-section").assertCountEquals(2)
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onNodeWithText("Short pieces about lamps.").assertExists()
    }

    @Test fun aChannelNotFollowedOffersFollowAndHideAndNoBell() = runComposeUiTest(420, 1000) {
        val viewModel = open(remoteGraph(), remote)
        waitUntilAtLeastOneExists(hasTestTag("detail-follow"), 10_000)
        onNodeWithContentDescription("Notify about uploads").assertDoesNotExist()
        onNodeWithTag("detail-secondary").assertDoesNotExist()
        menu("Hide this channel")
        // why: a hidden channel says so, with its way back on the page and not in a menu
        waitUntilAtLeastOneExists(hasTestTag("detail-secondary") and hasText("Show again"), 5_000)
        onNodeWithTag("detail-follow").assertIsOff().performClick()
        waitUntil(timeoutMillis = 5_000) { viewModel.uiState.value.subscribing }
    }

    @Test fun unfollowingAsksFirstAndTakesTheBellWithIt() = runComposeUiTest(420, 1000) {
        val viewModel = open(localGraph(alpha), local)
        waitUntilAtLeastOneExists(hasTestTag("detail-follow"), 5_000)
        waitUntil(timeoutMillis = 5_000) { viewModel.uiState.value.subscription != null }
        waitForIdle()
        onNodeWithContentDescription("Notify about uploads").assertExists()
        onNodeWithTag("detail-follow").assertIsOn().performClick()
        waitUntilAtLeastOneExists(hasText("Unfollow"), 5_000)
        assertTrue(viewModel.uiState.value.subscription != null)
        onNodeWithText("Unfollow").performClick()
        waitUntil(timeoutMillis = 5_000) { viewModel.uiState.value.subscription == null }
        waitForIdle()
        onNodeWithTag("detail-follow").assertIsOff()
        onNodeWithContentDescription("Notify about uploads").assertDoesNotExist()
    }

    @Test fun unfollowingOnAMaskedPageNamesNoOne() = runComposeUiTest(420, 1000) {
        open(localGraph(alpha), local, gate = ContentGate(sfwMode = true, adultSources = setOf(alpha.source)))
        waitUntilAtLeastOneExists(hasTestTag("detail-follow") and isOn(), 5_000)
        onNodeWithTag("detail-follow").performClick()
        waitUntilAtLeastOneExists(hasText("Unfollow"), 5_000)
        onAllNodes(item("Alpha"), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun followingOnAMaskedPageNamesNoOneAndOffersNoMediaLink() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), remote, gate = ContentGate(sfwMode = true, adultSources = setOf(remote.source)))
        waitUntilAtLeastOneExists(hasTestTag("detail-follow"), 10_000)
        onNode(more).performClick()
        waitUntilAtLeastOneExists(hasText("Hide this channel"), 5_000)
        onNodeWithText("Add to media link").assertDoesNotExist()
        onNodeWithText("Hide this channel").performClick()
        onNodeWithTag("detail-follow").performClick()
        waitUntilAtLeastOneExists(hasTestTag("subscribe-dialog"), 5_000)
        onAllNodes(item("Lantern Films"), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun aChannelLeftFarDownOpensAgainOnTheSameUpload() = runComposeUiTest(420, 1000) {
        val graph = localGraph(alpha)
        runBlocking {
            graph.db.feed().upsertAll(
                (10..69).map { FeedItem(alpha.source, "u$it", alpha.creatorId, alpha.name, ContentType.VIDEO, "Upload $it", "https://h/u$it", publishedAtMillis = 1_000L - it, fetchedAtMillis = 1) },
            )
        }
        val page = ReopenedPage()
        setContent {
            TestHost(graph) {
                page.Content { ChannelScreen(local, {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { testChannelViewModel(graph, local) }) }
            }
        }
        waitUntilAtLeastOneExists(item("Upload 10"), 5_000)
        onNode(hasScrollToIndexAction()).performScrollToNode(item("Upload 45"))
        waitForIdle()
        runOnIdle { page.leave() }
        waitForIdle()
        runOnIdle { page.reopen() }
        waitUntilAtLeastOneExists(item("Upload 45"), 5_000)
    }

    @Test fun aSourceWithNoChannelPageShowsTheStoredFeedAndSaysSo() = runComposeUiTest(420, 1000) {
        open(localGraph(alpha), local)
        waitUntilAtLeastOneExists(item("Stored upload"), 5_000)
        onNodeWithText("This source has no channel page. Showing videos from your feed.").assertExists()
        // why: a feed that says nothing of itself has no About, and one list alone needs no tab
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onNodeWithTag("detail-tab-contents").assertDoesNotExist()
    }

    @Test fun aStoredDescriptionIsTheFallbacksAbout() = runComposeUiTest(420, 1000) {
        open(localGraph(alpha.copy(description = "Letters from the pier.")), local)
        waitUntilAtLeastOneExists(hasTestTag("detail-tab-about"), 5_000)
        onNodeWithTag("detail-tab-about").performClick()
        waitForIdle()
        onNodeWithText("Letters from the pier.").assertExists()
        // why: a feed's address is its file, not a page of the channel
        onNodeWithText("Open in browser").assertDoesNotExist()
    }

    @Test fun aHeaderThatFailedSaysWhyAndOffersToTryAgain() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), ChannelRoute("t.ext", "gone", "Lost lamps"))
        waitUntilAtLeastOneExists(hasText("the lamp is out", substring = true), 10_000)
        onNodeWithText("Lost lamps").assertExists()
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(hasText("the lamp is out", substring = true), 10_000)
    }
}
