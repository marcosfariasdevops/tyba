package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.ReopenedPage
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** A channel's page (docs/ui.md, "Detail pages"): what it says once, its actions apart from each other, its source's tabs and what it shows without them. */
@OptIn(ExperimentalTestApi::class)
class ChannelPageTest : UiTest() {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val code = """
globalThis.extension = {
  async creator(id) { if (id === "gone") throw new Error("the lamp is out"); return { id, name: "Lantern Films", url: "https://t.test/c", description: "Short pieces about lamps.", subscribers: 1200, tabs: ["videos", "live"], tags: ["lamps"] }; },
  async uploads() { return { items: [{ id: "v1", type: "video", title: "First film", url: "https://t.test/v1" }] }; },
  async tabItems() { return { items: [{ id: "l1", type: "video", title: "Past stream", url: "https://t.test/l1" }] }; } };"""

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

    private fun ComposeUiTest.open(graph: TestGraph, route: ChannelRoute, large: Boolean = false, gate: ContentGate = ContentGate()): ChannelViewModel {
        val viewModel = testChannelViewModel(graph, route)
        setContent {
            TestHost(graph, shell = if (large) testShell(rail = true, large = true) else testShell()) {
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
        onNodeWithText("1.2K subscribers").assertExists()
        onNodeWithText("Lamp Source").assertExists()
        onNodeWithText("Short pieces about lamps.").assertDoesNotExist()
        onNodeWithTag("detail-tab-about").performClick()
        waitForIdle()
        onNodeWithText("Short pieces about lamps.").assertExists()
        onNodeWithText("lamps").assertExists()
        onNodeWithText("Open in browser").assertExists()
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
        waitUntilAtLeastOneExists(hasTestTag("detail-secondary"), 10_000)
        onNodeWithContentDescription("Notify about uploads").assertDoesNotExist()
        onNodeWithText("Hide this channel").performClick()
        waitUntilAtLeastOneExists(hasText("Show again"), 5_000)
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
        waitUntilAtLeastOneExists(hasTestTag("detail-secondary"), 10_000)
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-actions"))).assertDoesNotExist()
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
