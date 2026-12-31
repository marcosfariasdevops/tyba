package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.ReopenedPage
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** A media link's page (docs/ui.md, ADR 0006): several objects on one page, each told apart by its source, with its own Follow and page, and never merged. */
@OptIn(ExperimentalTestApi::class)
class MediaLinkScreenTest : UiTest() {
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha", description = "Films about lamps.")
    private val clips = Subscription("other", "clips", "Alpha clips", description = "Lamps, but shorter.")
    private val stack = NavState()
    private val played = mutableListOf<PlayItem>()

    private var shownGate by mutableStateOf(ContentGate())

    private lateinit var viewModel: MediaLinkViewModel

    private fun ComposeUiTest.open(gate: ContentGate = ContentGate(), more: suspend TestGraph.(link: Long) -> Unit = {}): Pair<TestGraph, Long> {
        val graph = testGraph()
        shownGate = gate
        val id = runBlocking {
            graph.db.subscriptions().insertIgnore(listOf(alpha, clips))
            graph.db.feed().upsertAll(listOf(FeedItem(alpha.source, "a1", alpha.creatorId, alpha.name, ContentType.VIDEO, "Harbour film", "https://h/a1", publishedAtMillis = 1, fetchedAtMillis = 1)))
            val made = graph.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
            graph.mediaLinkRepository.renameMediaLink(made, "Lamps")
            graph.more(made)
            made
        }
        viewModel = testMediaLinkViewModel(graph, MediaLinkRoute(id))
        setContent {
            TestHost(graph, shell = testShell(stack = stack)) {
                CompositionLocalProvider(LocalContentGate provides shownGate) {
                    MediaLinkScreen(MediaLinkRoute(id), { played += it }, onBack = {}, viewModel = remember { viewModel })
                }
            }
        }
        return graph to id
    }

    // why: a card is read by one description, a row by its texts
    private fun entry(title: String) = hasText(title, substring = true) or hasContentDescription(title, substring = true)

    private fun follows(graph: TestGraph) = runBlocking { graph.db.subscriptions().observe().first().map { it.name }.toSet() }

    private fun ComposeUiTest.openMember(n: Int) {
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("link-tab-member").fetchSemanticsNodes().size > n }
        onAllNodesWithTag("link-tab-member")[n].performScrollTo().performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-member"), 5_000)
    }

    @Test fun recentAndEveryMemberAreTabsReadWithTheirSource() = runComposeUiTest(420, 1000) {
        open()
        waitUntilAtLeastOneExists(hasTestTag("link-tab-recent"), 5_000)
        onNodeWithTag("link-tab-recent").assertIsSelected()
        onAllNodesWithTag("link-tab-member").assertCountEquals(2)
        onNode(hasTestTag("link-tab-member") and hasContentDescription("Alpha clips, Channel on other")).assertExists()
        onNodeWithText("Lamps").assertExists()
    }

    @Test fun theFiltersNarrowRecentByMediaAndSource() = runComposeUiTest(420, 1600) {
        open { db.feed().upsertAll(listOf(FeedItem(clips.source, "c1", clips.creatorId, clips.name, ContentType.COMIC, "Lamp comic", "https://h/c1", publishedAtMillis = 2, fetchedAtMillis = 1))) }
        waitUntilAtLeastOneExists(hasTestTag("link-media-COMICS"), 5_000)
        onNodeWithTag("link-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-filter-source-other"), 5_000)
        viewModel.filters.cancel()
        waitForIdle()
        // why: a card draws its title without semantics and says it in its description
        waitUntilAtLeastOneExists(hasContentDescription("Harbour film", substring = true), 5_000)
        viewModel.filters.pickMedia(FeedKind.COMICS)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("Harbour film", substring = true)).fetchSemanticsNodes().isEmpty() }
        onAllNodes(hasContentDescription("Lamp comic", substring = true)).onFirst().assertExists()
        viewModel.filters.pickMedia(FeedKind.MUSIC)
        waitUntilAtLeastOneExists(hasText("Nothing matches", substring = true), 5_000)
    }

    @Test fun aMemberKeepsAFollowOfItsOwn() = runComposeUiTest(420, 1000) {
        val (graph, _) = open()
        openMember(1)
        onNodeWithText("Channel on other").assertExists()
        onNodeWithTag("detail-follow").assertIsOn().performClick()
        waitUntilAtLeastOneExists(hasText("Unfollow"), 5_000)
        assertEquals(setOf("Alpha", "Alpha clips"), follows(graph))
        onNodeWithText("Unfollow").performClick()
        waitUntilAtLeastOneExists(hasTestTag("detail-follow") and isOff(), 5_000)
        assertEquals(setOf("Alpha"), follows(graph))
        onAllNodesWithTag("link-tab-member").assertCountEquals(2)
    }

    @Test fun aTorrentOffersNoFollow() = runComposeUiTest(420, 1000) {
        open { mediaLinkRepository.addToMediaLink(it, Subscription(TORRENT_SOURCE, "a".repeat(40), "Harbor Lights", kind = SubscriptionKind.SERIES).asMember(ContentType.VIDEO)) }
        openMember(2)
        onNodeWithTag("detail-follow").assertDoesNotExist()
        onNodeWithText("Go to series").assertExists()
        onNodeWithText("Edit members").performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-edit-list"), 5_000)
        onNodeWithText("Not followed").assertDoesNotExist()
        onAllNodesWithText("Unfollow").assertCountEquals(2)
        onNodeWithText("Follow").assertDoesNotExist()
    }

    @Test fun aMemberOpensItsOwnPage() = runComposeUiTest(420, 1000) {
        open()
        openMember(1)
        onNodeWithText("Go to channel").performClick()
        waitForIdle()
        assertEquals(ChannelRoute(clips.source, clips.creatorId, clips.name), stack.shown.lastOrNull())
    }

    @Test fun aboutKeepsEachMembersDescriptionUnderItsNameAndSource() = runComposeUiTest(420, 1000) {
        open()
        waitUntilAtLeastOneExists(hasTestTag("detail-tab-about"), 5_000)
        onNodeWithTag("detail-tab-about").performClick()
        waitForIdle()
        onAllNodesWithTag("detail-part").assertCountEquals(2)
        onNodeWithText("Films about lamps.").assertExists()
        onNodeWithText("Alpha clips · other").assertExists()
        onNodeWithText("Lamps, but shorter.").assertExists()
        // why: a fact of the whole page would have no member it comes from
        onNodeWithText("Source").assertDoesNotExist()
    }

    @Test fun aMemberTheAgeLimitHidesIsLeftOutAndTheOthersStay() = runComposeUiTest(420, 1000) {
        open(ContentGate(max = ContentRating.SUGGESTIVE, adultSources = setOf(clips.source)))
        waitUntilAtLeastOneExists(hasTestTag("link-tab-recent"), 5_000)
        onAllNodesWithTag("link-tab-member").assertCountEquals(1)
        onNodeWithText("Lamps").assertExists()
        assertNotTold("Alpha clips")
    }

    @Test fun aMemberOfAGeneralSourceBesideAnAdultOneStaysWithItsUploads() = runComposeUiTest(420, 1600) {
        open { link ->
            val manifest = """{"id":"t.ext","name":"Lamp Source","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["creator"],"sources":[{"id":"calm","name":"Calm"},{"id":"night","name":"Night","audience":"adult"}]}"""
            extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), "globalThis.extension = {};".encodeToByteArray()), approved = setOf("t.test"))
            val lantern = Subscription("t.ext", "c", "Lantern Films")
            db.subscriptions().insertIgnore(listOf(lantern))
            db.feed().upsertAll(listOf(FeedItem(lantern.source, "r1", lantern.creatorId, lantern.name, ContentType.VIDEO, "Lamp reel", "https://t.test/r1", publishedAtMillis = 2, fetchedAtMillis = 1)))
            mediaLinkRepository.addToMediaLink(link, lantern.asMember())
            shownGate = gatekeeper.contentGate().first()
        }
        waitUntilAtLeastOneExists(hasContentDescription("Lamp reel", substring = true), 5_000)
        onAllNodesWithTag("link-tab-member").assertCountEquals(3)
    }

    @Test fun anAdultMemberMasksThePageInSfwMode() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true, adultSources = setOf(clips.source)))
        openMember(1)
        listOf("Alpha", "Lamps", "other").forEach { assertNotTold(it) }
        onNodeWithTag("detail-follow").assertExists()
    }

    /** Adds a followed series of the general source, whose own rating is above its source's default, to the link [open] makes. */
    private suspend fun TestGraph.addEroticSeries(link: Long) {
        val series = Subscription("other", "night", "Night lamps", kind = SubscriptionKind.SERIES)
        db.channelCache().put(ChannelCacheEntry(series.source, series.creatorId, "series", """{"id":"night","title":"Night lamps","url":"https://h/night","contentRating":"erotica"}""", 1))
        db.subscriptions().insertIgnore(listOf(series))
        mediaLinkRepository.addToMediaLink(link, series.asMember(ContentType.COMIC))
    }

    @Test fun aSeriesRatedAboveItsSourceMasksThePage() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true)) { addEroticSeries(it) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("link-tab-member").fetchSemanticsNodes().size == 3 }
        waitForIdle()
        listOf("Night lamps", "Alpha", "Lamps").forEach { assertNotTold(it) }
    }

    @Test fun aSeriesRatedAboveTheAgeLimitIsLeftOut() = runComposeUiTest(420, 1000) {
        open(ContentGate(max = ContentRating.SUGGESTIVE)) { addEroticSeries(it) }
        waitUntilAtLeastOneExists(hasTestTag("link-tab-recent"), 5_000)
        waitForIdle()
        onAllNodesWithTag("link-tab-member").assertCountEquals(2)
        assertNotTold("Night lamps")
    }

    @Test fun aMaskedPageMasksTheRowsOfItsGeneralMembersToo() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true, adultSources = setOf(clips.source)))
        waitUntilAtLeastOneExists(hasContentDescription("Adult content, blurred", substring = true), 5_000)
        assertNotTold("Harbour film")
        assertNotTold("Alpha")
    }

    @Test fun aMaskedTabStillSaysItsTypeAndThatItFailed() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true, adultSources = setOf(clips.source))) { mediaLinkRepository.addToMediaLink(it, Subscription("t.ext", "c", "Lantern Films").asMember()) }
        waitUntilAtLeastOneExists(hasTestTag("link-tab-member") and hasContentDescription("Channel, Not followed, Could not load"), 5_000)
        onAllNodes(hasTestTag("link-tab-member") and hasContentDescription("Channel", substring = true)).assertCountEquals(3)
        assertNotTold("Lantern Films")
        assertNotTold("Alpha")
    }

    @Test fun unfollowingOnAMaskedPageNamesNoOne() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true, adultSources = setOf(clips.source)))
        openMember(1)
        onNodeWithTag("detail-follow").performClick()
        waitUntilAtLeastOneExists(hasText("Unfollow"), 5_000)
        assertNotTold("Alpha")
    }

    @Test fun aMaskedPageOffersNoWayToEditTheLink() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true, adultSources = setOf(clips.source)))
        waitUntilAtLeastOneExists(hasTestTag("link-tab-member"), 5_000)
        // why: editing the link needs its members' names, avatars and sources, which are what the page masks
        onNodeWithText("Edit members").assertDoesNotExist()
        onNodeWithTag("detail-actions").assertDoesNotExist()
        onNodeWithTag("detail-more").assertDoesNotExist()
    }

    @Test fun aDialogClosedByTheMaskStaysClosedOnceTheMaskGoes() = runComposeUiTest(420, 1000) {
        val clear = ContentGate(adultSources = setOf(clips.source))
        open(clear)
        waitUntilAtLeastOneExists(hasText("Edit members"), 5_000)
        onNodeWithText("Edit members").performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-edit-list"), 5_000)

        runOnIdle { shownGate = clear.copy(sfwMode = true) }
        waitUntil(timeoutMillis = 5_000) { !viewModel.uiState.value.editing }
        runOnIdle { shownGate = clear }

        waitUntilAtLeastOneExists(hasText("Edit members"), 5_000)
        onNodeWithTag("link-edit-list").assertDoesNotExist()
    }

    @Test fun aPageThatComesToBeHiddenTakesItsDialogsWithIt() = runComposeUiTest(420, 1000) {
        val clear = ContentGate(adultSources = setOf(alpha.source, clips.source))
        val hides = clear.copy(sfwMode = true, style = SfwStyle.HIDE)
        open(clear)
        waitUntilAtLeastOneExists(hasText("Edit members"), 5_000)
        onNodeWithText("Edit members").performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-edit-list"), 5_000)

        runOnIdle { shownGate = hides }
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 5_000)
        onNodeWithTag("link-edit-list").assertDoesNotExist()
        assertNotTold("Alpha")

        runOnIdle { shownGate = clear }
        openMember(1)
        onNodeWithTag("link-edit-list").assertDoesNotExist()
        onNodeWithTag("detail-follow").performClick()
        waitUntilAtLeastOneExists(hasText("Unfollow"), 5_000)

        runOnIdle { shownGate = hides }
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"), 5_000)
        onNodeWithText("Unfollow").assertDoesNotExist()
        assertNotTold("Alpha")
    }

    @Test fun editMembersLeavesOutAHiddenMemberAndKeepsItsPlace() = runComposeUiTest(420, 1000) {
        val gamma = Subscription("rss", "https://h/gamma", "Gamma")
        val (graph, id) = open(ContentGate(sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf(clips.source))) { link ->
            db.subscriptions().insertIgnore(listOf(gamma))
            mediaLinkRepository.addToMediaLink(link, gamma.asMember())
        }
        waitUntilAtLeastOneExists(hasText("Edit members"), 5_000)
        onNodeWithText("Edit members").performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-edit-list"), 5_000)
        onAllNodesWithTag("link-edit-member").assertCountEquals(2)
        assertNotTold("Alpha clips")

        onAllNodesWithTag("link-edit-member")[1].performCustomAccessibilityActionWithLabel("Move Gamma up")

        val moved = listOf(gamma, clips, alpha).map { it.creatorId }
        waitUntil(timeoutMillis = 5_000) { runBlocking { graph.db.mediaLinks().members(id).map { it.refId } } == moved }
    }

    @Test fun recentLeftFarDownOpensAgainOnTheSameEntry() = runComposeUiTest(420, 1000) {
        val graph = testGraph()
        val id = runBlocking {
            graph.db.subscriptions().insertIgnore(listOf(alpha, clips))
            graph.db.feed().upsertAll(
                (10..69).map { FeedItem(alpha.source, "u$it", alpha.creatorId, alpha.name, ContentType.VIDEO, "Upload $it", "https://h/u$it", publishedAtMillis = 1_000L - it, fetchedAtMillis = 1) },
            )
            graph.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
        }
        val page = ReopenedPage()
        setContent {
            TestHost(graph) {
                page.Content { MediaLinkScreen(MediaLinkRoute(id), {}, onBack = {}, viewModel = remember { testMediaLinkViewModel(graph, MediaLinkRoute(id)) }) }
            }
        }
        waitUntilAtLeastOneExists(entry("Upload 10"), 5_000)
        onNode(hasScrollToIndexAction()).performScrollToNode(entry("Upload 45"))
        waitForIdle()
        runOnIdle { page.leave() }
        waitForIdle()
        runOnIdle { page.reopen() }
        waitUntilAtLeastOneExists(entry("Upload 45"), 5_000)
    }

    @Test fun aMembersTabIsBackAtItsRowAfterRecent() = runComposeUiTest(420, 1000) {
        open { link ->
            val code = """globalThis.extension = {
  async creator(id) { return { id, name: "Pier films", url: "https://t.test/c" }; },
  async uploads(id) { return { items: Array.from({ length: 60 }, (_, i) => ({ id: "u" + i, type: "video", title: "Upload " + (i + 10), url: "https://t.test/u" + i })) }; } };"""
            install(code)
            val pier = Subscription("t.ext", "pier", "Pier films")
            db.subscriptions().insertIgnore(listOf(pier))
            mediaLinkRepository.addToMediaLink(link, pier.asMember())
        }
        openMember(2)
        waitUntilAtLeastOneExists(entry("Upload 10"), 10_000)
        onNode(hasScrollToIndexAction()).performScrollToNode(entry("Upload 45"))
        waitForIdle()
        val top = onAllNodes(entry("Upload 45")).onFirst().getUnclippedBoundsInRoot().top.value
        // why: the row of tabs is wider than the page, and a tab out of it takes no click
        onNodeWithTag("link-tab-recent").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("link-member").fetchSemanticsNodes().isEmpty() }
        onNode(hasScrollToIndexAction()).performScrollToIndex(10)
        onAllNodesWithTag("link-tab-member")[2].performScrollTo().performClick()
        waitUntilAtLeastOneExists(entry("Upload 45"), 10_000)
        waitForIdle()
        assertEquals(top, onAllNodes(entry("Upload 45")).onFirst().getUnclippedBoundsInRoot().top.value, 1f)
    }

    private suspend fun TestGraph.install(code: String) {
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["creator"]}"""
        extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test"))
    }

    /** Adds a followed series of a general source to [link], whose own rating is known only once its source is asked. */
    private suspend fun TestGraph.addUnreadEroticSeries(link: Long) {
        val code = """globalThis.extension = { async series(id) { return { id, title: "Night lamps", url: "https://t.test/s", contentRating: "erotica", sections: [] }; } };"""
        install(code)
        val night = Subscription("t.ext", "night", "Night lamps", kind = SubscriptionKind.SERIES)
        db.subscriptions().insertIgnore(listOf(night))
        mediaLinkRepository.addToMediaLink(link, night.asMember(ContentType.COMIC))
    }

    @Test fun aSeriesItsOwnTabFindsAboveTheAgeLimitGoesAndRecentShows() = runComposeUiTest(420, 1000) {
        open(ContentGate(max = ContentRating.SUGGESTIVE)) { addUnreadEroticSeries(it) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("link-tab-member").fetchSemanticsNodes().size == 3 }
        onAllNodesWithTag("link-tab-member")[2].performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("link-tab-member").fetchSemanticsNodes().size == 2 }
        waitForIdle()
        onNodeWithTag("link-tab-recent").assertIsSelected()
        onAllNodesWithTag("link-member").assertCountEquals(0)
        assertNotTold("Night lamps")
        onNodeWithText("Lamps").assertExists()
    }

    @Test fun aSeriesItsOwnTabFindsToBeAdultMasksThePageAndRecentAfterIt() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true)) { addUnreadEroticSeries(it) }
        openMember(2)
        waitUntil(timeoutMillis = 10_000) { viewModel.items.value.member?.series != null }
        waitForIdle()
        listOf("Night lamps", "Alpha", "Lamps").forEach { assertNotTold(it) }
        onNodeWithTag("link-tab-recent").performClick()
        waitForIdle()
        onNodeWithTag("link-tab-recent").assertIsSelected()
        listOf("Night lamps", "Alpha", "Lamps").forEach { assertNotTold(it) }
    }

    /** Adds a series of eight pages, an episode on each, to [link], with episode [n] finished last. */
    private suspend fun TestGraph.addLongSeries(link: Long, n: Int) {
        install(
            """globalThis.extension = {
  async series(id) { return { id, title: "Long lamps", url: "https://t.test/s", type: "video", sections: [{ id: "s1", title: "Season 1", number: 1 }] }; },
  async section(seriesId, sectionId, cursor) {
    const n = Number(cursor || 1);
    const entry = { seriesId: "long", seriesTitle: "Long lamps", sectionId: "s1", section: 1, number: n };
    return { items: [{ id: "e" + n, type: "video", title: "Episode " + n, url: "https://t.test/" + n, entry }], nextCursor: n < 8 ? String(n + 1) : undefined };
  } };""",
        )
        val long = Subscription("t.ext", "long", "Long lamps", kind = SubscriptionKind.SERIES)
        db.subscriptions().insertIgnore(listOf(long))
        mediaLinkRepository.addToMediaLink(link, long.asMember(ContentType.VIDEO))
        history.markWatched(PlayItem("t.ext", "e$n", ContentType.VIDEO, "Episode $n", "https://t.test/$n", entry = EntryRef("long", "Long lamps", "s1", 1, n.toDouble())))
    }

    private fun ComposeUiTest.pressContinue() {
        val button = hasAnyAncestor(hasTestTag("link-continue")) and hasClickAction()
        waitUntilAtLeastOneExists(button, 10_000)
        onNode(button).performClick()
    }

    @Test fun continueLooksForTheEntryAfterAFinishedOneThatIsManyPagesAway() = runComposeUiTest(420, 1000) {
        open { addLongSeries(it, 6) }
        pressContinue()
        waitUntil(timeoutMillis = 10_000) { played.isNotEmpty() }
        assertEquals(listOf("e7"), played.map { it.itemId })
    }

    @Test fun continueOpensTheSeriesWhenNothingFollowsTheEntryFinishedLast() = runComposeUiTest(420, 1000) {
        open { addLongSeries(it, 8) }
        pressContinue()
        waitUntil(timeoutMillis = 10_000) { stack.shown.lastOrNull() is SeriesRoute }
        assertEquals("long", (stack.shown.last() as SeriesRoute).seriesId)
        assertEquals(emptyList(), played)
    }

    private fun ComposeUiTest.assertNotTold(text: String) = onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true), useUnmergedTree = true).assertCountEquals(0)
}
