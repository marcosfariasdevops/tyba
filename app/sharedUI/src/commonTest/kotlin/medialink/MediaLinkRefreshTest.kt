package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A media link's Refresh asks the members of different sources together, and one source's channels one at a time, as a round does. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaLinkRefreshTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val db = testDatabase()
    private val graph = testGraph(db)

    /** The app's feed, but a member's refresh only notes that it was asked and ends as [answers] says. */
    private class AskedFeed(feed: FeedRepository) : FeedRepository by feed {
        val asked = mutableListOf<String>()
        var cancelled = 0
        val answers = mutableMapOf<String, CompletableDeferred<Unit>>()
        var failing = emptySet<String>()
        var hanging = emptySet<String>()

        override suspend fun refreshSubscription(source: String, creatorId: String): String? {
            asked += creatorId
            check(creatorId !in failing) { creatorId }
            try {
                if (creatorId in hanging) awaitCancellation()
                answers[creatorId]?.await()
            } finally {
                if (creatorId in hanging) cancelled++
            }
            return null
        }
    }

    private val feed by lazy { AskedFeed(graph.feed) }

    private suspend fun TestScope.opened(vararg members: Pair<String, String>): MediaLinkViewModel {
        val subs = members.map { (source, id) -> Subscription(source, id, "Member $id") }
        db.subscriptions().insertIgnore(subs)
        val id = graph.mediaLinkRepository.newMediaLink(subs[0].asMember(), subs[1].asMember())
        subs.drop(2).forEach { graph.mediaLinkRepository.addToMediaLink(id, it.asMember()) }
        val vm = testMediaLinkViewModel(graph, MediaLinkRoute(id), feed = feed)
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
        vm.uiState.first { it.page?.link?.followed?.size == members.size }
        return vm
    }

    @Test fun aMemberThatHangsHoldsBackNoneOfTheOtherSources() = runTest {
        val vm = opened("a.ext" to "a", "b.ext" to "b", "c.ext" to "c")
        feed.hanging = setOf("a")
        vm.refresh()
        assertEquals(listOf("a", "b", "c"), feed.asked)
        assertTrue(vm.uiState.first { it.refreshing }.refreshing)
    }

    @Test fun aMemberThatFailsStopsNoneOfTheOthers() = runTest {
        val vm = opened("a.ext" to "a", "a.ext" to "a2", "b.ext" to "b")
        feed.failing = setOf("a")
        vm.refresh()
        assertEquals(setOf("a", "a2", "b"), feed.asked.toSet())
        vm.uiState.first { !it.refreshing }
    }

    @Test fun theChannelsOfOneSourceAreAskedOneAtATime() = runTest {
        val vm = opened("a.ext" to "a1", "a.ext" to "a2", "b.ext" to "b")
        val first = CompletableDeferred<Unit>()
        feed.answers["a1"] = first
        vm.refresh()
        assertEquals(listOf("a1", "b"), feed.asked)
        first.complete(Unit)
        vm.uiState.first { !it.refreshing }
        assertEquals(listOf("a1", "b", "a2"), feed.asked)
    }

    @Test fun theFeedsOfOneHostAreAskedOneAtATime() = runTest {
        val vm = opened(RSS_SOURCE to "https://h/1", RSS_SOURCE to "https://H/2", RSS_SOURCE to "https://i/1")
        val first = CompletableDeferred<Unit>()
        feed.answers["https://h/1"] = first
        vm.refresh()
        assertEquals(listOf("https://h/1", "https://i/1"), feed.asked)
        first.complete(Unit)
        vm.uiState.first { !it.refreshing }
        assertEquals(listOf("https://h/1", "https://i/1", "https://H/2"), feed.asked)
    }

    @Test fun atMostFourFeedsAreAskedAtOnce() = runTest {
        val urls = List(6) { "https://h$it/feed" }
        val vm = opened(*urls.map { RSS_SOURCE to it }.toTypedArray())
        feed.hanging = urls.toSet()
        vm.refresh()
        assertEquals(urls.take(4), feed.asked)
    }

    @Test fun leavingTheScreenCancelsWhatIsStillAsked() = runTest {
        val vm = opened("a.ext" to "a", "b.ext" to "b")
        feed.hanging = setOf("a", "b")
        vm.refresh()
        vm.viewModelScope.cancel()
        assertEquals(2, feed.cancelled)
    }
}
