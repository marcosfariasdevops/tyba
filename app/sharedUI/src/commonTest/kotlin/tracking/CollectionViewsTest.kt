package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val COZY = FacetValue(FacetKind.WORK_TAG, "Cozy")

/** docs/library.md: the saved views of All works, over what its filters, its sort and its search hold. */
@OptIn(ExperimentalCoroutinesApi::class)
class CollectionViewsTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<TrackingViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph: TestGraph = testGraph()
    private val stored: SavedViewRepository = graph.get()
    private val all = CollectionList()

    private suspend fun save(id: String, type: ContentType, vararg tags: String) = graph.tracking.save(TrackedWork("s", id, type, id, status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList()))

    private suspend fun seed() {
        save("show", ContentType.VIDEO, "Cozy")
        save("comic", ContentType.COMIC)
    }

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): TrackingViewModel = TrackingViewModel(graph.tracking, graph.seriesRepository, graph.artwork, graph.extensions, handle, graph.prefs, stored).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
        backgroundScope.launch { vm.savedViews.collect {} }
    }

    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private fun TrackingViewModel.filterBy(value: FacetValue, polarity: Polarity = Polarity.INCLUDE) {
        openEditor(all)
        edit(value, polarity)
        applyEditor()
    }

    private suspend fun TrackingViewModel.saved(name: String, search: Boolean = false): String {
        viewEvents.save(name, search)
        return savedViews.first { it.active?.name == name }.active!!.id
    }

    @Test fun aViewBringsItsFiltersAndItsOrderBackAndTheDefaultLiftsThem() = runTest {
        seed()
        val vm = viewModel()
        vm.filterBy(COZY)
        vm.sortBy(TrackSort.TITLE)
        val id = vm.saved("Calm nights")
        assertFalse(vm.savedViews.first { it.active != null }.changed)

        vm.viewEvents.open(null)
        assertNull(vm.savedViews.first { it.active == null }.active)
        val plain = vm.uiState.first { it.picks == CollectionFilter() }
        assertEquals(TrackSort.UPDATED, plain.sort)

        vm.viewEvents.open(id)
        val shown = vm.uiState.first { it.picks != CollectionFilter() }
        assertEquals(FacetSelection(included = mapOf(FacetKind.WORK_TAG to setOf(COZY))), shown.picks.facets)
        assertEquals(TrackSort.TITLE, vm.uiState.first { it.sort == TrackSort.TITLE }.sort)
    }

    @Test fun aChangeLeavesTheViewAsItWasUntilItIsSaved() = runTest {
        seed()
        val vm = viewModel()
        vm.filterBy(COZY)
        val id = vm.saved("Cozy")
        vm.filterBy(familyFacet(FeedKind.SERIES))
        assertTrue(vm.savedViews.first { it.changed }.canSave)
        assertEquals(1, stored.views(ViewSurface.COLLECTION).first { it.isNotEmpty() }.single().query.facets.size)

        vm.viewEvents.saveChanges(id)
        assertFalse(vm.savedViews.first { !it.changed }.changed)
        assertEquals(setOf("Cozy", "SERIES"), stored.views(ViewSurface.COLLECTION).first { it.single().query.facets.size == 2 }.single().query.facets.map { it.id }.toSet())
    }

    @Test fun aSearchIsKeptOnlyWhenAsked() = runTest {
        seed()
        val vm = viewModel()
        vm.search(all, " tides ")
        val without = vm.saved("Without")
        val with = vm.saved("With", search = true)
        val queries = stored.views(ViewSurface.COLLECTION).first { it.size == 2 }.associate { it.id to it.query.text }
        assertEquals(mapOf(without to null, with to "tides"), queries)
        vm.viewEvents.open(without)
        assertEquals("", vm.query(all))
        vm.viewEvents.open(with)
        assertEquals("tides", vm.query(all))
    }

    @Test fun aTagThatIsGoneIsNamedAndNeverReadsAsEveryWork() = runTest {
        seed()
        val vm = viewModel()
        vm.filterBy(COZY)
        vm.saved("Cozy")
        vm.deleteTag("Cozy")
        val views = vm.savedViews.first { it.blocked }
        assertEquals(listOf("Cozy"), views.active?.gone?.map { it.id })
        assertFalse(views.canSave)
        val state = vm.uiState.first { it.rows?.none { w -> w.tags.isNotEmpty() } == true }
        assertEquals(emptyList(), state.rows.orEmpty().collection(state.filter(all)))
    }

    @Test fun aTagThatIsGoneIsRemovedFromTheViewAndFromTheList() = runTest {
        seed()
        save("film", ContentType.VIDEO, "Calm")
        val vm = viewModel()
        vm.filterBy(COZY)
        vm.filterBy(COZY.copy(id = "Calm"))
        val id = vm.saved("Quiet")
        vm.deleteTag("Cozy")
        val lost = vm.savedViews.first { it.active?.whole == false && !it.blocked }.active!!.removable
        assertEquals(listOf("Cozy"), lost.map { it.id })
        vm.viewEvents.remove(id, lost)
        val views = vm.savedViews.first { it.active?.whole == true && !it.changed }
        assertFalse(views.blocked)
        assertEquals(setOf(COZY.copy(id = "Calm")), vm.uiState.first { COZY !in it.picks.facets.included[FacetKind.WORK_TAG].orEmpty() }.picks.facets.included[FacetKind.WORK_TAG])
    }

    @Test fun aRenamedTagIsRenamedInTheViewAndInWhatTheListShows() = runTest {
        seed()
        val vm = viewModel()
        vm.filterBy(COZY)
        vm.saved("Cozy")
        vm.renameTag("Cozy", "Calm")
        assertEquals(listOf("Calm"), stored.views(ViewSurface.COLLECTION).first { it.single().query.facets.single().id == "Calm" }.single().query.facets.map { it.id })
        val views = vm.savedViews.first { v -> !v.changed && v.active?.whole == true }
        assertFalse(views.blocked)
        val picks = vm.uiState.first { COZY !in it.picks.facets.included[FacetKind.WORK_TAG].orEmpty() }.picks
        assertEquals(setOf(COZY.copy(id = "Calm")), picks.facets.included[FacetKind.WORK_TAG])
    }

    @Test fun aFilterOnlyANewerVersionKnowsShowsNoWorkAndIsNeverOverwritten() = runTest {
        seed()
        val query = ViewQuery(listOf(ViewFacet("MOOD", "calm"), ViewFacet(FacetKind.STATUS.name, "CURRENT")))
        val id = stored.create(ViewSurface.COLLECTION, "Newer", query)
        val vm = viewModel()
        vm.savedViews.first { it.entries.isNotEmpty() }
        vm.viewEvents.open(id)
        val views = vm.savedViews.first { it.active != null }
        assertTrue(views.blocked)
        assertFalse(views.active!!.readable)
        assertFalse(views.canSave)
    }

    @Test fun theCollectionOpensOnTheViewPinnedAndARestoredOneAsItWasLeft() = runTest {
        seed()
        val id = stored.create(ViewSurface.COLLECTION, "Comics", ViewQuery(listOf(ViewFacet(FacetKind.MEDIA.name, FeedKind.COMICS.name)), sort = "TITLE"))
        stored.setStartView(ViewSurface.COLLECTION, id)
        stored.startView(ViewSurface.COLLECTION).first { it == id }
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        assertEquals(setOf(familyFacet(FeedKind.COMICS)), vm.uiState.value.picks.facets.included[FacetKind.MEDIA])
        assertEquals(TrackSort.TITLE, vm.uiState.value.sort)
        assertEquals(id, vm.savedViews.first { it.active != null }.active?.id)

        vm.clearFilters(all)
        val back = viewModel(handle.restored())
        assertEquals(CollectionFilter(), back.uiState.value.picks)
        assertNull(back.savedViews.first { it.entries.isNotEmpty() }.active)
    }
}
