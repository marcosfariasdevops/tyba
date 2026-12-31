package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import androidx.compose.ui.unit.DpRect
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.ReopenedPage
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
const item = (id, title, type = "video") => ({ id, type, title, url: "https://t.test/" + id });
const tabs = { shapes: ["videos", "shorts"], lists: ["playlists"], gossip: ["community"] };
const long = "the lamp is out\nbulb 7 reported no current";
const failOnce = (key, why) => { if (!store.get(key)) { store.set(key, "1"); throw new Error(why); } };
globalThis.extension = {
  async creator(id) { if (id === "gone") throw new Error("the lamp is out"); if (id === "header") throw new Error(long); return { id, name: "Lantern Films", url: "https://t.test/c", description: "Short pieces about lamps.", subscribers: 1200, tabs: tabs[id] ?? ["videos", "live"], tags: ["lamps"] }; },
  async playlists(id) { return { items: [{ id: "p1", title: "First list", url: "https://t.test/p1" }, { id: "p2", title: "Second list", url: "https://t.test/p2" }] }; },
  async posts(id) { return { items: [{ id: "c1", url: "https://t.test/c1", creator: { id, name: "Secret Author" }, text: "Secret words", poll: { choices: [{ text: "Secret choice", votePercent: 100 }] }, video: { id: "pv", type: "video", title: "Secret clip", url: "https://t.test/pv", contentRating: "erotica" } }] }; },
  async uploads(id, cursor) {
    if (id === "tab" || (id === "next" && cursor)) throw new Error(long);
    if (id === "next") return { items: [item("v1", "First film")], nextCursor: "2" };
    if (id === "paged" && cursor === "2") return { items: [{ id: "v3", type: "video", title: "Third film", url: "https://t.test/v3" }] };
    if (id === "broken" && cursor === "2") {
      failOnce("reel", "the second reel is lost");
      return { items: [item("v3", "Third film")] };
    }
    if (id === "long") return { items: Array.from({ length: 60 }, (_, i) => item("f" + i, "Film number " + (i + 10))) };
    if (id === "songs") return { items: [item("s1", "First film", "music"), item("s2", "Second reel", "music")] };
    return { items: [{ id: "v1", type: "video", title: "First film", url: "https://t.test/v1" }, { id: "v2", type: "video", title: "Second reel", url: "https://t.test/v2" }], nextCursor: id === "paged" || id === "broken" ? "2" : undefined };
  },
  async tabItems(id) {
    if (id === "offair") failOnce("stream", "the stream is down");
    return { items: id === "shapes" ? [item("s1", "First short"), item("s2", "Second short")] : [item("l1", "Past stream")] };
  } };"""

    private val remote = ChannelRoute("t.ext", "c", "Lantern Films")
    private val alpha = Subscription("rss", "https://h/a", "Alpha")
    private val local = ChannelRoute(alpha.source, alpha.creatorId, alpha.name)

    private var systemBack: () -> Unit = {}
    private var shownGate by mutableStateOf(ContentGate())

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

    private fun ComposeUiTest.open(graph: TestGraph, route: ChannelRoute, large: Boolean = false, gate: ContentGate = ContentGate(), stack: NavState = NavState(), compact: Boolean = false): ChannelViewModel {
        val viewModel = testChannelViewModel(graph, route)
        shownGate = gate
        setContent {
            TestHost(graph, shell = if (large) testShell(rail = true, large = true, stack = stack) else testShell(stack = stack)) {
                CompositionLocalProvider(LocalContentGate provides shownGate, LocalCompactWindow provides compact) {
                    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
                    val input = remember { DirectNavigationEventInput() }
                    DisposableEffect(dispatcher) {
                        dispatcher?.addInput(input)
                        onDispose { dispatcher?.removeInput(input) }
                    }
                    systemBack = { input.backCompleted() }
                    ChannelScreen(route, {}, onView = {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { viewModel })
                }
            }
        }
        return viewModel
    }

    // why: a card is read by one description, a row by its texts
    private fun item(title: String) = hasText(title, substring = true) or hasContentDescription(title, substring = true)

    // why: #1739 counts a stored row by its extension's most adult source; what a page fetches from a source is not one
    @Test fun aChannelPageOfAGeneralSourceBesideAnAdultOneShowsItsUploads() = runComposeUiTest(420, 1000) {
        val graph = testGraph()
        val manifest = """{"id":"t.ext","name":"Lamp Source","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["creator"],"sources":[{"id":"calm","name":"Calm"},{"id":"night","name":"Night","audience":"adult"}]}"""
        val gate = runBlocking {
            graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test"))
            graph.gatekeeper.contentGate().first()
        }
        open(graph, remote, gate = gate)
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        onAllNodesWithTag("gate-empty").assertCountEquals(0)
    }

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
        onNodeWithContentDescription("Open in browser").assertExists()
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

    @Test fun theSystemsBackEndsASearchToo() = runComposeUiTest(420, 1000) {
        val viewModel = open(remoteGraph(), remote)
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        search("second")
        runOnIdle { systemBack() }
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
        open(remoteGraph(), ChannelRoute("t.ext", "offair", "Lantern Films"))
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        onNodeWithText("Live").performClick()
        waitUntilAtLeastOneExists(hasText("the stream is down", substring = true), 10_000)
        onNodeWithText("Nothing here yet").assertDoesNotExist()
        // why: the other tab is not the one that failed
        onNodeWithText("Videos").performClick()
        waitUntilAtLeastOneExists(item("First film"), 10_000)
        onNodeWithText("the stream is down", substring = true).assertDoesNotExist()
        onNodeWithText("Live").performClick()
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(item("Past stream"), 10_000)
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
        onAllNodes(item("First film")).onFirst().assertExists()
        onAllNodes(item("Second reel")).onFirst().assertExists()
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(item("Third film"), 10_000)
        onAllNodes(item("First film")).onFirst().assertExists()
        onNodeWithTag("channel-error").assertDoesNotExist()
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

    @Test fun aTabIsBackAtItsRowAfterAShorterOne() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), ChannelRoute("t.ext", "long", "Lantern Films"))
        waitUntilAtLeastOneExists(item("Film number 10"), 10_000)
        onNode(hasScrollToIndexAction()).performScrollToNode(item("Film number 45"))
        waitForIdle()
        val top = onAllNodes(item("Film number 45")).onFirst().getUnclippedBoundsInRoot().top
        onNodeWithText("Live").performClick()
        waitUntilAtLeastOneExists(item("Past stream"), 10_000)
        onNodeWithText("Videos").performClick()
        waitForIdle()
        assertEquals(top.value, onAllNodes(item("Film number 45")).onFirst().getUnclippedBoundsInRoot().top.value, 1f)
    }

    @Test fun aTabPickedIsNeverDrawnWithWhatAnotherOneHolds() = runComposeUiTest(420, 1000) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val pages = mapOf(
            CreatorTab.VIDEOS to TabPage(items = listOf(Item("v1", ContentType.VIDEO, "First film", "https://t.test/v1"))),
            CreatorTab.PLAYLISTS to TabPage(playlists = listOf(PlaylistRef("p1", "Every lamp", "https://t.test/p1"))),
        )
        val holder = ChannelTabs(scope, { null }, { tab, _ -> pages.getValue(tab) })
        val info = ChannelInfo("t.ext", "c", "Channel", hasUploads = true, tabs = pages.keys.toList())
        val drawn = mutableListOf<Pair<CreatorTab?, TabPage?>>()
        setContent {
            TestHost(testGraph()) {
                val body = rememberChannelBody(holder, null, info.source, info.creatorId, info.name, info.avatar, info)
                SideEffect { drawn += body.tab to body.state?.page }
            }
        }
        for (tab in listOf(CreatorTab.VIDEOS, CreatorTab.PLAYLISTS, CreatorTab.VIDEOS, CreatorTab.PLAYLISTS)) {
            runOnIdle { holder.select(tab) }
            waitUntil(timeoutMillis = 5_000) { drawn.last() == tab to pages[tab] }
        }
        scope.cancel()
        drawn.forEach { (tab, page) -> if (page != null) assertEquals(pages[tab], page, "$tab") }
    }

    private fun ComposeUiTest.placeOf(title: String): DpRect {
        waitUntilAtLeastOneExists(item(title), 10_000)
        waitForIdle()
        return onAllNodes(item(title)).onFirst().getUnclippedBoundsInRoot()
    }

    private fun ComposeUiTest.assertOneARow(first: String, second: String) {
        val a = placeOf(first)
        val b = placeOf(second)
        assertEquals(a.left.value, b.left.value, 1f)
        assertTrue(b.top >= a.bottom, "$second at $b is not under $first at $a")
    }

    private fun ComposeUiTest.assertSideBySide(first: String, second: String) {
        val a = placeOf(first)
        val b = placeOf(second)
        assertEquals(a.top.value, b.top.value, 1f)
        assertTrue(b.left >= a.right, "$second at $b is not beside $first at $a")
    }

    @Test fun onAPhoneAutoGivesEachVideoARowAndViewSaysSo() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), remote, compact = true)
        assertOneARow("First film", "Second reel")
        menu("View")
        waitUntilAtLeastOneExists(hasText("1 column"), 5_000)
    }

    @Test fun onAPhoneAutoGivesEachPlaylistARow() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), ChannelRoute("t.ext", "lists", "Lantern Films"), compact = true)
        assertOneARow("First list", "Second list")
    }

    @Test fun onAPhoneAChoiceInViewWinsOverAuto() = runComposeUiTest(420, 1400) {
        val graph = remoteGraph()
        runBlocking { graph.prefs.set(LayoutScreen.CHANNEL.pref, FeedDensity(columns = 2)) }
        open(graph, remote, compact = true)
        assertSideBySide("First film", "Second reel")
    }

    @Test fun onAPhoneShortsKeepTheirColumns() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), ChannelRoute("t.ext", "shapes", "Lantern Films"), compact = true)
        assertOneARow("First film", "Second reel")
        onNodeWithText("Shorts").performClick()
        assertSideBySide("First short", "Second short")
    }

    @Test fun onAPhoneSquareCoversKeepTheirColumns() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), ChannelRoute("t.ext", "songs", "Lantern Songs"), compact = true)
        assertSideBySide("First film", "Second reel")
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

    @Test fun aPageThatComesToBeHiddenTakesItsDialogsWithIt() = runComposeUiTest(420, 1000) {
        val clear = ContentGate(adultSources = setOf(alpha.source))
        open(localGraph(alpha), local, gate = clear)
        waitUntilAtLeastOneExists(hasTestTag("detail-follow") and isOn(), 5_000)
        onNodeWithTag("detail-follow").performClick()
        waitUntilAtLeastOneExists(hasText("Unfollow"), 5_000)

        runOnIdle { shownGate = clear.copy(sfwMode = true, style = SfwStyle.HIDE) }
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 5_000)
        onNodeWithText("Unfollow").assertDoesNotExist()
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

    @Test fun anAdultChannelOfTheAppsOwnSourceIsMaskedAndTheOneBesideItIsNot() {
        val own = FakeBuiltInSources("@own").apply { sources.value = listOf(listed("calm"), listed("night", Audience.ADULT)) }
        val gate = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.BLUR, own.sources.value + own.sources.value.last().copy(sourceId = null))
        for ((channel, named) in listOf("night" to false, "calm" to true)) {
            runComposeUiTest(420, 1000) {
                open(testGraph(builtInSources = listOf(own)), ChannelRoute("@own", channel, "Channel $channel"), gate = gate)
                waitUntilAtLeastOneExists(hasTestTag("detail-follow"), 10_000)
                waitForIdle()
                assertEquals(named, onAllNodes(item("Channel $channel"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), channel)
            }
        }
    }

    private val gossip = ChannelRoute("t.ext", "gossip", "Lantern Films")
    private val lists = ChannelRoute("t.ext", "lists", "Lantern Films")
    private val blurStyle = ContentGate(sfwMode = true, style = SfwStyle.BLUR)
    private val hideStyle = ContentGate(sfwMode = true, style = SfwStyle.HIDE)

    private fun ComposeUiTest.assertNamed(text: String, named: Boolean) = assertEquals(named, onAllNodes(item(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), text)

    @Test fun aBlurredChannelsPlaylistsAreNotNamed() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), lists, gate = blurStyle.copy(adultSources = setOf(lists.source)))
        waitUntilAtLeastOneExists(hasContentDescription("Adult content, blurred", substring = true), 10_000)
        assertNamed("First list", false)
        assertNamed("Second list", false)
    }

    @Test fun aHiddenChannelHasNoPlaylistRows() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), lists, gate = hideStyle.copy(adultSources = setOf(lists.source)))
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 10_000)
        assertNamed("First list", false)
    }

    @Test fun withSfwModeOffThePlaylistsShow() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), lists, gate = ContentGate(adultSources = setOf(lists.source)))
        waitUntilAtLeastOneExists(item("First list"), 10_000)
    }

    @Test fun aBlurredChannelsPostNamesNeitherItsAuthorNorWhatItSays() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), gossip, gate = blurStyle.copy(adultSources = setOf(gossip.source)))
        waitUntilAtLeastOneExists(hasContentDescription("Adult content, blurred", substring = true), 10_000)
        for (text in listOf("Secret Author", "Secret words", "Secret choice", "Secret clip")) assertNamed(text, false)
    }

    @Test fun aHiddenPostHasNoRow() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), gossip, gate = hideStyle)
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 10_000)
        for (text in listOf("Secret Author", "Secret words", "Secret choice", "Secret clip")) assertNamed(text, false)
    }

    @Test fun withSfwModeOffThePostShows() = runComposeUiTest(420, 1400) {
        open(remoteGraph(), gossip)
        waitUntilAtLeastOneExists(item("Secret words"), 10_000)
        for (text in listOf("Secret Author", "Secret choice", "Secret clip")) assertNamed(text, true)
    }

    /** A graph in which [alpha]'s channel is in the media link "Alpha". */
    private fun linkedGraph(): TestGraph = localGraph(alpha).also {
        runBlocking { it.mediaLinkRepository.newMediaLink(alpha.asMember(), Subscription("rss", "https://h/b", "Beta").asMember()) }
    }

    @Test fun aBlurredPageLeavesOutTheMediaLinkItIsPartOf() = runComposeUiTest(420, 1000) {
        open(linkedGraph(), local, gate = blurStyle.copy(adultSources = setOf(alpha.source)))
        waitUntilAtLeastOneExists(hasText("Turn off SFW mode"), 5_000)
        waitForIdle()
        assertNamed("In media link", false)
    }

    @Test fun aHiddenPageLeavesOutTheMediaLinkItIsPartOf() = runComposeUiTest(420, 1000) {
        open(linkedGraph(), local, gate = hideStyle.copy(adultSources = setOf(alpha.source)))
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 5_000)
        assertNamed("In media link", false)
    }

    @Test fun withSfwModeOffThePageSaysWhichMediaLinkItIsPartOf() = runComposeUiTest(420, 1000) {
        open(linkedGraph(), local)
        waitUntilAtLeastOneExists(hasText("In media link Alpha"), 5_000)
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
                page.Content { ChannelScreen(local, {}, onView = {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { testChannelViewModel(graph, local) }) }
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
        onNodeWithContentDescription("Open in browser").assertDoesNotExist()
    }

    /** A header, a tab and a further page that failed say the first line of why, and the rest under Details. */
    @Test fun theRestOfAnErrorIsUnderDetails() = listOf("header" to "channel-notice", "tab" to "channel-tab", "next" to "channel-error").forEach { (id, tag) ->
        runComposeUiTest(420, 1000) {
            open(remoteGraph(), ChannelRoute("t.ext", id, "Lantern Films"))
            waitUntilAtLeastOneExists(hasText("the lamp is out", substring = true), 10_000)
            onNodeWithText("bulb 7", substring = true).assertDoesNotExist()
            onNodeWithTag("$tag-details").performClick()
            onNodeWithTag("$tag-dialog").assertExists()
            onNodeWithText("bulb 7 reported no current", substring = true).assertExists()
        }
    }

    @Test fun aHeaderThatFailedSaysWhyAndOffersToTryAgain() = runComposeUiTest(420, 1000) {
        open(remoteGraph(), ChannelRoute("t.ext", "gone", "Lost lamps"))
        waitUntilAtLeastOneExists(hasText("the lamp is out", substring = true), 10_000)
        onNodeWithText("Lost lamps").assertExists()
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(hasText("the lamp is out", substring = true), 10_000)
    }
}
