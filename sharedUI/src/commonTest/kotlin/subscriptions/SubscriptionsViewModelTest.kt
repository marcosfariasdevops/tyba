package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SuggestionEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The subscriptions feature's ViewModels (docs/ui.md) over the repositories of an in-memory library: what each shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    private fun <T : ViewModel> T.tracked(): T = also { made += it }

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val beta = Subscription("rss", "https://h/beta", "Beta", lastError = "boom")
    private val db = testDatabase()
    private val graph = testGraph(db)

    private suspend fun seed() {
        db.subscriptions().upsert(alpha)
        db.subscriptions().upsert(beta)
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private fun TestScope.subscriptions(handle: SavedStateHandle = SavedStateHandle()): SubscriptionsViewModel = testSubscriptionsViewModel(graph, handle).tracked().also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun subscriptionsAreNullUntilLoaded() {
        assertNull(testSubscriptionsViewModel(graph).tracked().uiState.value.subscriptions)
    }

    @Test fun listsTheSubscriptions() = runTest {
        seed()
        val vm = subscriptions()
        assertEquals(setOf("Alpha", "Beta"), vm.uiState.first { it.subscriptions != null }.subscriptions.orEmpty().map { it.name }.toSet())
    }

    @Test fun theListDoesNotWaitForTheSuggestedLinksAndKeepsThemWhenItIsReadAgain() = runTest {
        seed()
        val found = MutableSharedFlow<List<LinkSuggestion>>()
        val vm = testSubscriptionsViewModel(graph, mediaLinks = suggesting(graph, found)).tracked()
        val watching = launch { vm.uiState.collect {} }
        assertEquals(null, vm.uiState.first { it.rows.size == 2 }.suggestions)
        val pair = LinkSuggestion(alpha, beta, SuggestionEvidence.SimilarTitles(null))
        found.subscriptionCount.first { it > 0 }
        found.emit(listOf(pair))
        assertEquals(listOf(pair), vm.uiState.first { it.suggestions != null }.suggestions)
        // why: past what the list outlives its last reader, so it starts over while the links are compared again
        watching.cancel()
        advanceTimeBy(10_000)
        backgroundScope.launch { vm.uiState.collect {} }
        db.subscriptions().upsert(alpha.copy(name = "Alpha two"))
        assertEquals(listOf(pair), vm.uiState.first { s -> s.rows.any { it.name == "Alpha two" } }.suggestions)
    }

    @Test fun theUnsubscribeQuestionIsRestoredAndConfirmingRemovesTheChannel() = runTest {
        seed()
        val handle = SavedStateHandle()
        val vm = subscriptions(handle)
        vm.askUnsubscribe(alpha)
        assertEquals("Alpha", vm.uiState.first { it.unsubFor != null }.unsubFor?.name)
        val restored = subscriptions(handle.restored())
        val asked = restored.uiState.first { it.unsubFor != null }.unsubFor
        assertEquals("Alpha", asked?.name)
        restored.unsubscribe(checkNotNull(asked))
        assertEquals(listOf("Beta"), restored.uiState.first { it.subscriptions?.size == 1 }.subscriptions.orEmpty().map { it.name })
        assertNull(restored.uiState.value.unsubFor)
    }

    @Test fun theGroupsDialogTargetIsRestored() = runTest {
        seed()
        val handle = SavedStateHandle()
        subscriptions(handle).openGroups(listOf(alpha.key), null)
        val restored = subscriptions(handle.restored())
        assertEquals(listOf(SubKey("rss", "https://h/alpha")), restored.uiState.first { it.groupsFor != null }.groupsFor)
    }

    @Test fun aGroupPickIsKeptWhileTheGroupExistsAndDropsOnceItGoes() = runTest {
        seed()
        val music = groupFacet(graph.groups.create("Music", members = listOf(alpha.key)))
        val vm = subscriptions()
        assertEquals(listOf(music), vm.uiState.first { it.choices != null }.filter.offers[FacetKind.GROUP])
        vm.filters.toggleEditor()
        vm.filters.edit(music, Polarity.EXCLUDE)
        vm.filters.apply()
        assertEquals(listOf("Beta"), vm.uiState.first { it.rows.size == 1 }.rows.map { it.name })
        graph.groups.delete(music.id.toLong())
        assertEquals(0, vm.uiState.first { it.rows.size == 2 }.filter.picks.activeCount)
    }

    @Test fun theSearchNarrowsTheRowsOnTheDefaultDispatcher() = runTest {
        seed()
        // why: work handed to this dispatcher waits for runCurrent, while Main runs at once
        val vm = testSubscriptionsViewModel(graph, default = StandardTestDispatcher(testScheduler)).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        try {
            assertNull(vm.uiState.value.subscriptions)
            runCurrent()
            assertEquals(2, vm.uiState.value.rows.size)
            vm.search("beta")
            assertEquals(2, vm.uiState.value.rows.size)
            runCurrent()
            assertEquals(listOf("Beta"), vm.uiState.value.rows.map { it.name })
        } finally {
            // why: reset joins the ViewModel's work, which ends only once this dispatcher has run its cancellation
            vm.viewModelScope.cancel()
            runCurrent()
        }
    }

    @Test fun aPickOfADeletedGroupIsDroppedOnMainWhereTheFiltersAreEdited() = runTest {
        seed()
        val music = groupFacet(graph.groups.create("Music", members = listOf(alpha.key)))
        // why: here Main waits for runCurrent, while the default dispatcher runs at once
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = subscriptions()
            runCurrent()
            vm.filters.toggleEditor()
            vm.filters.edit(music, Polarity.EXCLUDE)
            vm.filters.apply()
            runCurrent()
            graph.groups.delete(music.id.toLong())
            assertEquals(1, vm.filters.now.picks.activeCount)
            runCurrent()
            assertEquals(0, vm.filters.now.picks.activeCount)
        } finally {
            // why: reset joins the ViewModel's work, which needs a Main that runs it
            Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        }
    }

    @Test fun theSearchFindsAMediaLinkByAnyOfItsChannels() = runTest {
        seed()
        val gamma = Subscription("other", "g", "Gâmma")
        db.subscriptions().upsert(gamma)
        graph.mediaLinkRepository.newMediaLink(alpha.asMember(), gamma.asMember())
        val vm = subscriptions()
        vm.uiState.first { it.rows.size == 2 }
        vm.search("gamma")
        val state = vm.uiState.first { it.rows.size == 1 }
        assertTrue(state.narrowed && state.rows.single() is SubscriptionRow.Linked)
    }

    private suspend fun pending(creator: String, vararg ids: String) {
        db.followStates().upsertAll(listOf(FollowState("rss", creator, baselineComplete = true, baselineAtMillis = 1)))
        db.inbox().insertIgnore(
            ids.map {
                InboxEvent(
                    source = "rss", itemId = it, creatorId = creator, creatorName = creator, type = ContentType.VIDEO, title = it, url = "https://x/$it", publishedAtMillis = 2,
                    entryKey = "rss:$it", subSource = "rss", subCreatorId = creator, generation = 0, firstSeenAtMillis = 2, discovery = InboxDiscovery.DATED,
                )
            },
        )
    }

    @Test fun theOrderIsRestoredAndWhatIsNewComesFirstUnderIt() = runTest {
        seed()
        pending("https://h/beta", "one", "two")
        val handle = SavedStateHandle()
        val vm = subscriptions(handle)
        val byName = vm.uiState.first { it.news != null && it.rows.size == 2 }
        assertEquals(listOf("Alpha", "Beta"), byName.rows.map { it.name })
        assertEquals(mapOf(beta.key to FollowNews(2)), byName.news)
        vm.sortBy(SubscriptionSort.NEW)
        assertEquals(listOf("Beta", "Alpha"), vm.uiState.first { it.sort == SubscriptionSort.NEW }.rows.map { it.name })
        assertEquals(listOf("Beta", "Alpha"), subscriptions(handle.restored()).uiState.first { it.news != null && it.rows.size == 2 }.rows.map { it.name })
    }

    @Test fun theSameNameOnTwoSourcesIsToldApart() = runTest {
        seed()
        db.subscriptions().upsert(Subscription("other", "a", "ALPHA"))
        assertEquals(setOf("alpha"), subscriptions().uiState.first { it.rows.size == 3 }.twins)
    }

    @Test fun failedSubscriptionsListsOnlyTheFailedOnes() = runTest {
        seed()
        val vm = testFailedSubscriptionsViewModel(graph).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        assertEquals(listOf("Beta"), vm.uiState.first { it.failed != null }.failed.orEmpty().map { it.name })
        vm.askUnsubscribe(beta)
        assertEquals("Beta", vm.uiState.first { it.unsubFor != null }.unsubFor?.name)
    }

    @Test fun groupsOpenTheEditorAndRestoreIt() = runTest {
        val handle = SavedStateHandle()
        val vm = testGroupsViewModel(graph, handle).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.openEditor(null)
        assertEquals(NEW_GROUP, vm.uiState.first { it.selected != null }.selected)
        val restored = testGroupsViewModel(graph, handle.restored()).tracked()
        backgroundScope.launch { restored.uiState.collect {} }
        assertEquals(NEW_GROUP, restored.uiState.first { it.selected != null }.selected)
        restored.closeEditor()
        assertNull(restored.uiState.first { it.selected == null }.selected)
    }

    @Test fun deletingAGroupClosesItsEditor() = runTest {
        val id = graph.groups.create("Music")
        val vm = testGroupsViewModel(graph).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.openEditor(id)
        val group = vm.uiState.first { it.grouped?.userGroups?.any { g -> g.id == id } == true }.grouped!!.userGroups.first { it.id == id }
        vm.askDelete(group)
        assertEquals(id, vm.uiState.first { it.deleting != null }.deleting?.id)
        vm.delete(group)
        assertNull(vm.uiState.first { it.selected == null && it.deleting == null }.selected)
        assertTrue(graph.groups.userGroups().first().none { it.id == id })
    }

    @Test fun aChannelFollowsItsSubscriptionAndTheSavedDialogs() = runTest {
        seed()
        val route = ChannelRoute("rss", "https://h/alpha", "Alpha")
        val handle = SavedStateHandle()
        val vm = testChannelViewModel(graph, route, handle).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        assertEquals("Alpha", vm.uiState.first { it.subscription != null }.subscription?.name)
        vm.askUnsubscribe(true)
        val restored = testChannelViewModel(graph, route, handle.restored()).tracked()
        backgroundScope.launch { restored.uiState.collect {} }
        assertTrue(restored.uiState.first { it.confirmUnsub }.confirmUnsub)
        restored.unsubscribe()
        assertNull(restored.uiState.first { it.subscription == null && !it.confirmUnsub }.subscription)
    }

    @Test fun theViewButtonsPickIsStoredAndShownAsTheLayout() = runTest {
        val vm = subscriptions()
        assertEquals(LayoutScreen.SUBSCRIPTIONS.default, vm.uiState.value.density)
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
    }

    @Test fun theChipsChannelsAreOpenedAndClosedInTheState() = runTest {
        seed()
        val id = graph.groups.create("Music")
        val vm = subscriptions()
        val group = vm.uiState.first { s -> s.choices?.groups?.any { it.id == id } == true }.choices!!.groups.first { it.id == id }
        vm.inspect(ChipInspect.UserGroup(group))
        assertEquals(ChipInspect.UserGroup(group), vm.uiState.first { it.inspecting != null }.inspecting)
        vm.inspect(ChipInspect.AutoCategory("gaming"))
        assertEquals(ChipInspect.AutoCategory("gaming"), vm.uiState.first { it.inspecting is ChipInspect.AutoCategory }.inspecting)
        vm.inspect(null)
        assertNull(vm.uiState.first { it.inspecting == null }.inspecting)
    }

    @Test fun theNotificationModeOfAChannelIsStored() = runTest {
        seed()
        val vm = subscriptions()
        vm.setNotify(alpha, NotifyMode.ALWAYS)
        assertEquals(NotifyMode.ALWAYS, vm.uiState.first { s -> s.subscriptions?.firstOrNull { it.key == alpha.key }?.notify == NotifyMode.ALWAYS }.subscriptions.orEmpty().first { it.key == alpha.key }.notify)
    }

    @Test fun whetherTheInboxShowsAChannelIsStoredFromTheListAndFromItsPage() = runTest {
        seed()
        val vm = subscriptions()
        vm.setShowInInbox(alpha, false)
        assertEquals(listOf(alpha.key), vm.uiState.first { s -> s.subscriptions.orEmpty().any { !it.showInInbox } }.subscriptions.orEmpty().filter { !it.showInInbox }.map { it.key })

        val page = testChannelViewModel(graph, ChannelRoute(alpha.source, alpha.creatorId, alpha.name)).tracked()
        backgroundScope.launch { page.uiState.collect {} }
        val hidden = assertNotNull(page.uiState.first { it.subscription != null }.subscription)
        assertEquals(false, hidden.showInInbox)
        page.setShowInInbox(hidden, true)
        assertEquals(true, page.uiState.first { it.subscription?.showInInbox == true }.subscription?.showInInbox)
    }

    @Test fun theSourcesAreInTheStateOfEveryList() = runTest {
        seed()
        assertEquals(emptyList(), subscriptions().uiState.first { it.sources.installed != null }.sources.installed)
        val failed = testFailedSubscriptionsViewModel(graph).tracked()
        backgroundScope.launch { failed.uiState.collect {} }
        assertEquals(emptyList(), failed.uiState.first { it.sources.installed != null }.sources.installed)
        val groups = testGroupsViewModel(graph).tracked()
        backgroundScope.launch { groups.uiState.collect {} }
        assertEquals(emptyList(), groups.uiState.first { it.sources.installed != null }.sources.installed)
    }

    @Test fun aChannelPageHoldsItsTabsItsLayoutAndTheGroupsOfTheSubscribeDialog() = runTest {
        val route = ChannelRoute("rss", "https://h/alpha", "Alpha")
        val id = graph.groups.create("Music")
        val vm = testChannelViewModel(graph, route).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        assertNull(vm.uiState.first { it.density == LayoutScreen.CHANNEL.default }.grouped)
        vm.showSubscribe(true)
        assertTrue(vm.uiState.first { it.grouped != null }.grouped!!.userGroups.any { it.id == id })
        vm.subscribe(CreatorRef(route.creatorId, "Alpha", null), setOf(id), emptyList())
        assertEquals("Alpha", vm.uiState.first { it.subscription != null }.subscription?.name)
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
    }
}
