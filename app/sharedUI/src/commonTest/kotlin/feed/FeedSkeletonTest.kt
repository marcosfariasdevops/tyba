package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedPager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxView
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.TestCore
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** The Feed's loading skeletons follow the selected tab's known shape (#1426). */
@OptIn(ExperimentalTestApi::class)
class FeedSkeletonTest : UiTest() {
    private val noOffer = object : ArchiveOffer {
        override fun shown(): Flow<Boolean> = flowOf(false)
        override suspend fun accept() = Unit
        override suspend fun decline() = Unit
    }

    private fun neverLoadingFeed(graph: TestGraph): FeedRepository = object : FeedRepository by graph.feed {
        override fun pager(scope: CoroutineScope, limit: Int): FeedPager = FeedPager(scope, { _, _, _ -> flow<List<FeedItem>> { awaitCancellation() } })
    }

    private fun seeded(kind: FeedKind, other: ContentType): TestGraph {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = 1_000L
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.subscriptions().upsert(Subscription("rss", "c2", "Beta"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "v1", "c1", "Alpha", ContentType.VIDEO, "A video", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("rss", "x1", "c2", "Beta", other, "Other", "x1", publishedAtMillis = now - 1, fetchedAtMillis = now),
                ),
            )
            lib.prefs.set(FeedKindPref, kind)
        }
        return lib
    }

    private fun slowInbox(graph: TestGraph): InboxRepository = object : InboxRepository by graph.inbox {
        override fun view(filter: Flow<InboxFilter>): InboxView = object : InboxView by graph.inbox.view(filter) {
            override val listing: Flow<InboxListing> = flow { awaitCancellation() }
        }
    }

    private fun slowFeedViewModel(graph: TestGraph, inbox: InboxRepository = graph.inbox): FeedViewModel {
        val core = TestCore(graph)
        return FeedViewModel(
            feed = neverLoadingFeed(graph),
            groups = graph.groups,
            subscriptions = graph.subscriptions,
            mediaLinks = graph.mediaLinkRepository,
            highlights = graph.get<FeedHighlights>(),
            inbox = inbox,
            prefs = graph.prefs,
            archive = noOffer,
            refresher = {},
            titles = {},
            status = core.status,
            itemActions = core.actions,
            gate = core.gate,
            layout = core.density,
            installedSources = core.sources,
            artwork = WorkArtUseCase(graph.subscriptions, graph.artwork),
            views = graph.get(),
            clock = { 1_000L },
            handle = SavedStateHandle(),
        )
    }

    @Composable
    private fun TestLists(vm: FeedViewModel) = FeedListsScreen({}, {}, {}, viewModel = vm) { FeedModeButtons(vm.shownMode.collectAsState().value, 0, vm::selectMode, remember { ModeFocus() }) }

    @Test fun theComicsTabLoadsWithComicWorkSkeletons() = runComposeUiTest(400, 800) {
        val lib = seeded(FeedKind.COMICS, ContentType.COMIC)
        val vm = slowFeedViewModel(lib)
        setContent { TestHost(lib) { TestLists(vm) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("comic-work-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodesWithTag("comic-work-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun theMusicTabLoadsWithTheMusicShelvesSkeleton() = runComposeUiTest(400, 800) {
        val lib = seeded(FeedKind.MUSIC, ContentType.MUSIC)
        val vm = slowFeedViewModel(lib)
        setContent { TestHost(lib) { TestLists(vm) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("music-shelves-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodesWithTag("music-shelves-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun theDynamicFeedLoadsWithMediaCardsNotWorkGroupSkeletons() = runComposeUiTest(400, 800) {
        val lib = seeded(FeedKind.DYNAMIC, ContentType.COMIC)
        val vm = slowFeedViewModel(lib)
        setContent { TestHost(lib) { TestLists(vm) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(onAllNodesWithTag("work-group-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun theInboxTabLoadsWithCardSkeletons() = runComposeUiTest(400, 800) {
        val lib = seeded(FeedKind.DYNAMIC, ContentType.COMIC)
        val vm = slowFeedViewModel(lib, slowInbox(lib))
        setContent { TestHost(lib) { TestLists(vm) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("feed-inbox-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodesWithTag("feed-inbox-skeleton", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
