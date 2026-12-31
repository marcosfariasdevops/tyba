package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TYPING_PAUSE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.GROUP_FACET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.TestCore
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val NOW = 1_790_000_000_000L

/** Holds what it is given until [open], and from then on runs it in place. */
private class HeldDispatcher : CoroutineDispatcher() {
    private var waiting: ArrayDeque<Runnable>? = ArrayDeque()

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = waiting != null

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        waiting?.addLast(block) ?: block.run()
    }

    fun open() {
        val held = waiting.orEmpty()
        waiting = null
        held.forEach { it.run() }
    }
}

/** docs/ui.md: the Feed's saved views hold its tab, its picks and, when asked, its search; showing one writes no preference. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedSavedViewsTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<FeedViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private var graph: TestGraph = testGraph()
    private val stored: SavedViewRepository get() = graph.get()

    private val noOffer = object : ArchiveOffer {
        override fun shown(): Flow<Boolean> = flowOf(false)

        override suspend fun accept() = Unit

        override suspend fun decline() = Unit
    }

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): FeedViewModel {
        val core = TestCore(graph)
        return FeedViewModel(
            feed = graph.feed,
            groups = graph.groups,
            subscriptions = graph.subscriptions,
            mediaLinks = graph.mediaLinkRepository,
            highlights = graph.get<FeedHighlights>(),
            inbox = graph.inbox,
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
            views = stored,
            clock = { NOW },
            handle = handle,
        ).also { vm ->
            made += vm
            backgroundScope.launch { vm.uiState.collect {} }
            backgroundScope.launch { vm.savedViews.collect {} }
        }
    }

    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private suspend fun seed() {
        listOf("c1" to ContentType.VIDEO, "c2" to ContentType.COMIC).forEach { (creator, type) ->
            graph.db.subscriptions().upsert(Subscription("rss", creator, "Channel $creator", family = type.name))
            graph.db.feed().upsertAll(listOf(FeedItem("rss", "i$creator", creator, "Channel $creator", type, "Item $creator", "u$creator", publishedAtMillis = NOW - 1_000, fetchedAtMillis = NOW)))
        }
    }

    private val comics = ViewQuery(listOf(ViewFacet(FacetKind.MEDIA.name, ContentType.COMIC.name)), mode = "RECENT")

    private suspend fun FeedViewModel.saved(name: String, search: Boolean = false): String {
        viewEvents.save(name, search)
        return savedViews.first { it.active?.name == name }.active!!.id
    }

    /** Waits until the Feed knows its groups, whose picks it drops once they are gone. */
    private suspend fun FeedViewModel.loaded() = uiState.first { it.choices != null && it.subscriptions != null }

    @Test fun aViewBringsTheChoiceBackAndWritesNoPreference() = runTest {
        seed()
        val vm = viewModel()
        vm.loaded()
        vm.openChannelView(stored, "rss/c2", FeedFilter(types = setOf(ContentType.COMIC)))
        vm.savedViews.first { it.active?.name == "rss/c2" }
        vm.hideWatched(true)
        val id = vm.saved("Comics")
        assertFalse(vm.savedViews.first { it.active != null }.changed)

        vm.viewEvents.open(null)
        val plain = vm.uiState.first { it.selection == FeedFilter() && !it.hideWatched }
        assertNull(plain.channel)

        vm.viewEvents.open(id)
        val shown = vm.uiState.first { it.hideWatched }
        assertEquals(MediaChipState.Single(FeedKind.COMICS), shown.mediaChip)
        assertEquals("rss/c2", shown.channel)
        assertFalse(graph.prefs.prefValue(HideWatchedPref))
    }

    @Test fun aViewStoresNoLastUsedKindAndTheDefaultHoldsNoChip() = runTest {
        seed()
        val id = stored.create(ViewSurface.FEED, "Comics", comics)
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.pickMedia(FeedKind.VIDEOS)
        graph.prefs.pref(FeedKindPref).first { it == FeedKind.VIDEOS }

        vm.viewEvents.open(id)
        vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.COMICS) }
        vm.viewEvents.open(null)
        // why: the chip is a pick of the Feed, so the Default after it is the whole Feed and not the kind the chip stored
        val plain = vm.uiState.first { it.mediaChip == MediaChipState.All && it.items?.size == 2 }

        assertEquals(FeedKind.AUTOMATIC, plain.kind)
        assertEquals(FeedKind.VIDEOS, graph.prefs.prefValue(FeedKindPref))
    }

    @Test fun clearingAViewStoresNoLastUsedKind() = runTest {
        seed()
        graph.prefs.set(FeedKindPref, FeedKind.VIDEOS)
        val id = stored.create(ViewSurface.FEED, "Comics", comics)
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.COMICS) }

        vm.clearFilters()

        vm.uiState.first { it.mediaChip == MediaChipState.All }
        assertEquals(FeedKind.VIDEOS, graph.prefs.prefValue(FeedKindPref))
    }

    @Test fun aViewKeepsItsTabAndItsSearchOnlyWhenAsked() = runTest {
        seed()
        val vm = viewModel()
        vm.loaded()
        vm.selectMode(FeedMode.INBOX)
        vm.search(" tides ")
        vm.hideWatched(true)
        val without = vm.saved("Without")
        val with = vm.saved("With", search = true)
        val queries = stored.views(ViewSurface.FEED).first { it.size == 2 }.associate { it.id to it.query }
        assertEquals(mapOf(without to ViewQuery(mode = "INBOX"), with to ViewQuery(mode = "INBOX", text = "tides")), queries)

        vm.selectMode(FeedMode.RECENT)
        vm.viewEvents.open(with)
        assertEquals("tides", vm.query)
        assertEquals(FeedMode.INBOX, vm.uiState.first { it.mode == FeedMode.INBOX }.mode)
        vm.viewEvents.open(without)
        assertEquals("", vm.query)
    }

    @Test fun aChangeIsToldApartUntilItIsSavedAndClearFiltersLeavesTheView() = runTest {
        seed()
        val vm = viewModel()
        vm.loaded()
        vm.pickMedia(FeedKind.COMICS)
        val id = vm.saved("Comics")
        vm.hideWatched(true)
        assertTrue(vm.savedViews.first { it.changed }.canSave)
        assertNull(stored.views(ViewSurface.FEED).first { it.isNotEmpty() }.single().query.hideFinished)
        vm.viewEvents.saveChanges(id)
        vm.savedViews.first { !it.changed }
        assertEquals(true, stored.views(ViewSurface.FEED).first { it.single().query.hideFinished != null }.single().query.hideFinished)

        vm.selectMode(FeedMode.INBOX)
        assertTrue(vm.savedViews.first { it.changed }.changed)
        vm.clearFilters()
        assertNull(vm.savedViews.first { it.active == null }.active)
        assertEquals(1, stored.views(ViewSurface.FEED).first { it.isNotEmpty() }.size)
    }

    @Test fun aViewOverATypeFeedShowsItsOwnMediaAndTheDefaultBringsTheTypeFeedBack() = runTest {
        seed()
        graph.prefs.set(FeedKindPref, FeedKind.VIDEOS)
        val id = stored.create(ViewSurface.FEED, "Comics", comics)
        val vm = viewModel()
        vm.uiState.first { it.kind == FeedKind.VIDEOS && it.choices != null }
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        // why: the kind follows the view at once, and the page of the type feed stays until the view's own page is read
        val shown = vm.uiState.first { state -> state.kind == FeedKind.AUTOMATIC && state.items.orEmpty().none { it.itemId == "ic1" } && state.items?.size == 1 }
        assertEquals(listOf("ic2"), shown.items.orEmpty().map { it.itemId })
        assertFalse(vm.savedViews.first { it.active != null }.changed)
        assertEquals(FeedKind.VIDEOS, graph.prefs.prefValue(FeedKindPref))
        vm.viewEvents.open(null)
        assertEquals(FeedKind.VIDEOS, vm.uiState.first { it.kind == FeedKind.VIDEOS }.kind)
    }

    @Test fun aViewWhoseGroupIsDeletedNamesItAndNeverReadsAsAll() = runTest {
        seed()
        val group = graph.db.groups().insert(Group(name = "News", position = 0))
        val vm = viewModel()
        vm.uiState.first { it.choices?.groups?.isNotEmpty() == true }
        vm.select(FeedFilter(groupId = group))
        val id = vm.saved("News")
        assertFalse(vm.savedViews.first { it.active != null }.blocked)

        graph.db.groups().delete(group)
        val gone = vm.savedViews.first { it.blocked }
        assertEquals(listOf("News"), gone.active?.gone?.map { it.name })
        assertFalse(gone.canSave)

        vm.selectMode(FeedMode.INBOX)
        assertTrue(vm.savedViews.first { it.changed }.blocked, "the other tab does not make it read as all either")
        vm.viewEvents.open(null)
        assertFalse(vm.savedViews.first { it.active == null }.blocked)
        vm.viewEvents.open(id)
        assertTrue(vm.savedViews.first { it.active != null }.blocked)
    }

    /** What a restore leaves: the view names a group by the id it had on the device of the backup. */
    @Test fun aGroupIsFoundByNameUnderItsNewId() = runTest {
        seed()
        val group = graph.db.groups().insert(Group(name = "news", position = 0))
        val id = stored.create(ViewSurface.FEED, "News", ViewQuery(listOf(ViewFacet(GROUP_FACET, "1", name = "News")), mode = "RECENT"))
        stored.setStartView(ViewSurface.FEED, id)
        stored.startView(ViewSurface.FEED).first { it == id }
        val vm = viewModel()
        assertEquals(group, vm.uiState.first { it.choices != null && it.selection.groupId == group }.selection.groupId)
        val views = vm.savedViews.first { it.active != null && !it.changed }
        assertTrue(views.active!!.whole)
        assertFalse(views.blocked)
    }

    @Test fun aSourceThatIsGoneShowsNothingAndIsNamed() = runTest {
        seed()
        val id = stored.create(ViewSurface.FEED, "Old site", ViewQuery(listOf(ViewFacet(FacetKind.SOURCE.name, "old", name = "Old site")), mode = "RECENT"))
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        val views = vm.savedViews.first { it.blocked }
        assertEquals(listOf("Old site"), views.active?.gone?.map { it.name })
        assertEquals(setOf("old"), vm.uiState.first { it.selection.sources.isNotEmpty() }.selection.sources)
    }

    @Test fun aViewThatLostOneOfItsSourcesOpensUnchangedAndKeepsItsNameWhenSaved() = runTest {
        seed()
        val sources = listOf(ViewFacet(FacetKind.SOURCE.name, "rss", name = "RSS"), ViewFacet(FacetKind.SOURCE.name, "old", name = "Old site"))
        val id = stored.create(ViewSurface.FEED, "Two sites", ViewQuery(sources, mode = "RECENT"))
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        val views = vm.savedViews.first { it.active?.whole == false && !it.changed }
        assertEquals(listOf("Old site"), views.active?.gone?.map { it.name })
        assertFalse(views.blocked)

        vm.hideWatched(true)
        vm.savedViews.first { it.changed }
        vm.viewEvents.saveChanges(id)
        val query = stored.views(ViewSurface.FEED).first { it.single().query.hideFinished == true }.single().query
        assertEquals("Old site", query.facets.single { it.id == "old" }.name)
        assertFalse(vm.savedViews.first { !it.changed }.changed)
    }

    @Test fun theSourceThatIsGoneIsRemovedFromTheViewAndFromTheList() = runTest {
        seed()
        val sources = listOf(ViewFacet(FacetKind.SOURCE.name, "rss", name = "RSS"), ViewFacet(FacetKind.SOURCE.name, "old", name = "Old site"))
        val id = stored.create(ViewSurface.FEED, "Two sites", ViewQuery(sources, mode = "RECENT"))
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        val lost = vm.savedViews.first { it.active?.whole == false && !it.changed }.active!!.removable
        assertEquals(listOf("old"), lost.map { it.id })

        vm.viewEvents.remove(id, lost)
        val views = vm.savedViews.first { it.active?.whole == true && !it.changed }
        assertFalse(views.blocked)
        assertEquals(listOf("rss"), stored.views(ViewSurface.FEED).first { it.single().query.facets.size == 1 }.single().query.facets.map { it.id })
        assertEquals(setOf("rss"), vm.uiState.first { it.selection.sources.size == 1 }.selection.sources)
    }

    @Test fun aViewWhoseOnlyGroupIsGoneOffersNothingToRemoveAfterAnotherIsPicked() = runTest {
        seed()
        val id = stored.create(ViewSurface.FEED, "Old site", ViewQuery(listOf(ViewFacet(FacetKind.SOURCE.name, "old", name = "Old site")), mode = "RECENT"))
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        vm.savedViews.first { it.blocked }
        vm.select(FeedFilter(sources = setOf("old", "rss")))
        val views = vm.savedViews.first { it.active != null && !it.blocked }
        assertEquals(listOf("old"), views.active?.gone?.map { it.id })
        assertEquals(emptyList(), views.active?.removable, "without it the view would show every source")
    }

    @Test fun aViewBringsAHiddenSourceBack() = runTest {
        seed()
        graph.db.subscriptions().upsert(Subscription("yt", "c3", "Channel c3"))
        graph.db.feed().upsertAll(listOf(FeedItem("yt", "ic3", "c3", "Channel c3", ContentType.VIDEO, "Item c3", "uc3", publishedAtMillis = NOW - 1_000, fetchedAtMillis = NOW)))
        val vm = viewModel()
        vm.loaded()
        val picks = FeedFilter(excludedSources = setOf("rss"))
        vm.select(picks)
        val id = vm.saved("No RSS")
        assertEquals(listOf(ViewFacet(FacetKind.SOURCE.name, "rss", excluded = true)), stored.views(ViewSurface.FEED).first { it.isNotEmpty() }.single().query.facets)

        vm.viewEvents.open(null)
        vm.uiState.first { it.selection == FeedFilter() && it.items?.size == 3 }
        vm.viewEvents.open(id)
        assertEquals(listOf("ic3"), vm.uiState.first { it.selection == picks && it.items?.size == 1 }.items.orEmpty().map { it.itemId })
        assertTrue(vm.savedViews.first { it.active?.whole == true && !it.changed }.canSave)
    }

    @Test fun aViewThatHidesASourceNowGoneStillOpensAndIsNotBlocked() = runTest {
        seed()
        val id = stored.create(ViewSurface.FEED, "No old site", ViewQuery(listOf(ViewFacet(FacetKind.SOURCE.name, "old", excluded = true, name = "Old site")), mode = "RECENT"))
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        val views = vm.savedViews.first { it.active?.whole == false && !it.changed }
        assertEquals(listOf("Old site"), views.active?.gone?.map { it.name })
        assertFalse(views.blocked)
        val shown = vm.uiState.first { it.selection.excludedSources == setOf("old") && it.items?.size == 2 }
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Source("old", excluded = true)), shown.applied)
    }

    @Test fun aViewWhoseChannelIsGoneOpensUnchanged() = runTest {
        seed()
        val id = stored.create(ViewSurface.FEED, "Old channel", ViewQuery(listOf(ViewFacet(CHANNEL_FACET, "rss/old", name = "Old channel")), mode = "RECENT"))
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        val views = vm.savedViews.first { it.blocked && !it.changed }
        assertEquals(listOf("Old channel"), views.active?.gone?.map { it.name })
    }

    /** A group can be missing on one device alone, and the view is every device's. */
    @Test fun savingChangesKeepsAPickThisDeviceDoesNotHave() = runTest {
        seed()
        val elsewhere = ViewFacet(GROUP_FACET, "404", excluded = true, name = "Elsewhere")
        val id = stored.create(ViewSurface.FEED, "Comics", comics.copy(facets = comics.facets + elsewhere))
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        vm.savedViews.first { it.active?.whole == false && !it.changed }
        vm.hideWatched(true)
        vm.savedViews.first { it.changed }
        vm.viewEvents.saveChanges(id)
        assertTrue(elsewhere in stored.views(ViewSurface.FEED).first { it.single().query.hideFinished == true }.single().query.facets)
        assertFalse(vm.savedViews.first { !it.changed }.blocked)
    }

    @Test fun aViewTheFeedCannotShowWholeIsUnreadableAndNotWider() {
        fun query(vararg facets: ViewFacet, mode: String = "RECENT") = ViewQuery(comics.facets + facets, mode = mode)
        fun blocked(query: ViewQuery) = FeedPlace().fit(SavedView("a", "A", query)).let { it.unreadable && it.blocked }
        assertFalse(blocked(query(ViewFacet(GROUP_FACET, "1"), ViewFacet(CHANNEL_FACET, "rss/c1"))))
        assertFalse(blocked(query(ViewFacet(FacetKind.SOURCE.name, "rss", excluded = true))))
        assertTrue(blocked(query(ViewFacet(FacetKind.SOURCE.name, "rss"), ViewFacet(FacetKind.SOURCE.name, "rss", excluded = true))))
        assertTrue(blocked(query(ViewFacet(CHANNEL_FACET, "rss/c1", excluded = true))))
        assertTrue(blocked(query(ViewFacet(GROUP_FACET, "1"), ViewFacet(GROUP_FACET, "2"))))
        assertTrue(blocked(query(ViewFacet(FacetKind.FREQUENCY.name, "SOMETIMES"))))
        assertTrue(blocked(query(mode = "LATER")))
    }

    @Test fun theActsOfTheInboxWaitForTheListToFollowTheSearch() = runTest {
        seed()
        val vm = viewModel()
        vm.loaded()
        vm.selectMode(FeedMode.INBOX)
        var settled = false
        backgroundScope.launch { vm.inboxSettled.collect { settled = it } }
        runCurrent()
        assertTrue(settled)
        vm.search("tides")
        advanceTimeBy(TYPING_PAUSE_MILLIS + 1)
        runCurrent()
        // why: the pause is over, but nothing has listed the search yet
        assertFalse(settled)
        backgroundScope.launch { vm.inboxGroups.collect {} }
        assertTrue(vm.inboxSettled.first { it })
    }

    @Test fun aViewANewerVersionWroteIsNotShownWiderNorOverwritten() = runTest {
        seed()
        val query = comics.copy(facets = comics.facets + ViewFacet("MOOD", "calm"))
        val id = stored.create(ViewSurface.FEED, "Calm", query)
        val vm = viewModel()
        vm.loaded()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        val views = vm.savedViews.first { it.active != null }
        assertTrue(views.blocked)
        assertFalse(views.active!!.readable)
        assertFalse(views.canSave)
    }

    @Test fun theFeedOpensOnThePinnedViewAndARestoredOneAsItWasLeft() = runTest {
        seed()
        val id = stored.create(ViewSurface.FEED, "Comics", comics)
        stored.setStartView(ViewSurface.FEED, id)
        stored.startView(ViewSurface.FEED).first { it == id }
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        assertEquals(MediaChipState.Single(FeedKind.COMICS), vm.uiState.value.mediaChip)
        assertEquals(id, vm.savedViews.first { it.active != null }.active?.id)
        vm.clearFilters()

        val back = viewModel(handle.restored())
        assertEquals(FeedFilter(), back.uiState.value.selection)
        assertNull(back.savedViews.first { it.entries.isNotEmpty() }.active)
    }

    /** A Feed made in the frame the app starts in, with its pinned view stored but the settings' rows not read until [settings] open. */
    private suspend fun TestScope.startedBefore(settings: HeldDispatcher): FeedViewModel {
        graph = testFixture { db, clock -> coreTestGraph(db = db, clock = clock, dispatcher = settings, defaultDispatcher = UnconfinedTestDispatcher(testScheduler)) }.graph
        seed()
        stored.setStartView(ViewSurface.FEED, stored.create(ViewSurface.FEED, "Comics", comics))
        return viewModel().also { assertNull(stored.startView(ViewSurface.FEED).value, "the settings are read already") }
    }

    @Test fun theFeedOpensOnThePinnedViewWhenTheSettingsLoadAfterIt() = runTest {
        val settings = HeldDispatcher()
        val vm = startedBefore(settings)
        settings.open()
        assertEquals("Comics", vm.savedViews.first { it.active != null }.active?.name)
        assertEquals(MediaChipState.Single(FeedKind.COMICS), vm.uiState.first { it.selection != FeedFilter() }.mediaChip)
    }

    @Test fun aPickMadeBeforeTheSettingsLoadStaysOverThePinnedView() = runTest {
        val settings = HeldDispatcher()
        val vm = startedBefore(settings)
        vm.selectMode(FeedMode.INBOX)
        settings.open()
        assertNull(vm.savedViews.first { it.entries.isNotEmpty() }.active)
        assertEquals(FeedMode.INBOX, vm.uiState.first { it.choices != null }.mode)
    }

    @Test fun theDefaultIsTheHideFinishedPreferenceAndAViewCanSayOtherwise() = runTest {
        seed()
        graph.prefs.set(HideWatchedPref, true)
        val vm = viewModel()
        vm.uiState.first { it.hideWatched && it.choices != null }
        vm.hideWatched(false)
        val id = vm.saved("With finished")
        vm.viewEvents.open(null)
        vm.uiState.first { it.hideWatched }
        vm.viewEvents.open(id)
        assertFalse(vm.uiState.first { !it.hideWatched }.hideWatched)
        assertTrue(graph.prefs.prefValue(HideWatchedPref))
    }
}
