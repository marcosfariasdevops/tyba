package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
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
import kotlinx.coroutines.runBlocking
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

/**
 * TrackingViewModel (docs/ui.md): the rows and covers it reads, its writes, and the state that survives process death in its SavedStateHandle.
 */
// why: TrackingRepository has twenty members that Tracking never reads, so the ViewModel runs over the real in-memory repositories of testGraph() and not a fake of them
@OptIn(ExperimentalCoroutinesApi::class)
class TrackingViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val cozy = CollectionList(tag = "Cozy")

    private fun work(id: String, status: TrackStatus = TrackStatus.CURRENT, vararg tags: String) = TrackedWork("s", id, ContentType.VIDEO, "Work $id", status = status, addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList())

    private fun trackingViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()) = TrackingViewModel(graph.tracking, graph.seriesRepository, graph.artwork, graph.extensions, handle, graph.prefs, graph.get()).also { made += it }

    private fun TestScope.viewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): TrackingViewModel = trackingViewModel(graph, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    private val completed = FacetValue(FacetKind.STATUS, TrackStatus.COMPLETED.name)

    private val calm = FacetValue(FacetKind.WORK_TAG, "Calm")

    private val seriesOnly = familyFacet(FeedKind.SERIES)

    private val series = FacetSelection().include(seriesOnly, collectionFacets)

    /** Picks [facets] in the editor of [list] and applies them. */
    private fun TrackingViewModel.filterBy(list: CollectionList, vararg facets: Pair<FacetValue, Polarity>) {
        openEditor(list)
        facets.forEach { (value, polarity) -> edit(value, polarity) }
        applyEditor()
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun rowsAreNullUntilTheFirstQueryAnswers() {
        assertNull(trackingViewModel(testGraph()).uiState.value.rows)
    }

    @Test fun exposesEveryTrackedWork() = runTest {
        val graph = testGraph()
        listOf(work("a"), work("b", TrackStatus.COMPLETED)).forEach { graph.tracking.save(it) }
        val vm = viewModel(graph)
        assertEquals(setOf("a", "b"), vm.uiState.first { it.rows?.size == 2 }.rows.orEmpty().map { it.seriesId }.toSet())
    }

    @Test fun movingAWorkToAnotherStatusWritesIt() = runTest {
        val graph = testGraph()
        graph.tracking.save(work("a"))
        val vm = viewModel(graph)
        val row = vm.uiState.first { it.rows?.size == 1 }.rows.orEmpty().single()
        vm.setStatus(row, TrackStatus.DROPPED)
        assertEquals(TrackStatus.DROPPED, vm.uiState.first { it.rows?.singleOrNull()?.status == TrackStatus.DROPPED }.rows.orEmpty().single().status)
    }

    @Test fun renamingAndDeletingATagWriteThroughTheRepository() = runTest {
        val graph = testGraph()
        graph.tracking.save(work("a", TrackStatus.CURRENT, "Cozy"))
        val vm = viewModel(graph)
        vm.renameTag("Cozy", "Calm")
        assertEquals(listOf("Calm"), vm.uiState.first { it.rows?.singleOrNull()?.tagList == listOf("Calm") }.rows.orEmpty().single().tagList)
        vm.deleteTag("Calm")
        assertTrue(vm.uiState.first { it.rows?.singleOrNull()?.tagList?.isEmpty() == true }.rows.orEmpty().single().tagList.isEmpty())
    }

    @Test fun aNewListIsInTheStateOnceItIsMadeAndAPinShowsInIt() = runTest {
        val graph = testGraph()
        graph.tracking.save(work("a"))
        val vm = viewModel(graph)
        assertEquals("Cozy", vm.createList("Cozy"))
        assertTrue(vm.uiState.value.hasList("Cozy"))
        vm.pinList("Cozy", true)
        vm.uiState.first { it.marks["Cozy"]?.pinned == true }
        vm.addToNewList(work("a"), "Films")
        vm.setInList(work("a"), "Cozy", true)
        assertEquals(setOf("Films", "Cozy"), vm.uiState.first { it.rows?.singleOrNull()?.tagList?.size == 2 }.rows.orEmpty().single().tagList.toSet())
        vm.setInList(work("a"), "Films", false)
        vm.uiState.first { it.rows?.singleOrNull()?.tagList == listOf("Cozy") }
        vm.uiState.first { it.hasList("Films") }
    }

    @Test fun theWorkWhoseListsArePickedIsRestoredFromTheSavedState() = runTest {
        val graph = testGraph()
        val handle = SavedStateHandle()
        val vm = viewModel(graph, handle)
        vm.pickLists(work("a"))
        assertEquals(SubKey("s", "a"), viewModel(graph, handle.restored()).uiState.value.listing)
        vm.pickLists(null)
        assertNull(vm.uiState.first { it.listing == null }.listing)
    }

    @Test fun theFiltersSortStatsPageAndDialogsAreRestoredFromTheSavedState() = runTest {
        val graph = testGraph()
        val handle = SavedStateHandle()
        val vm = viewModel(graph, handle)
        vm.filterBy(cozy, seriesOnly to Polarity.INCLUDE)
        vm.pickStatus(cozy, TrackStatus.COMPLETED)
        vm.search(cozy, "work")
        vm.openEditor(cozy)
        vm.edit(calm, Polarity.EXCLUDE)
        vm.sortBy(TrackSort.TITLE)
        vm.showStats(true)
        vm.renaming(true)
        vm.deleting(true)
        val again = viewModel(graph, handle.restored())
        val restored = again.uiState.value
        val applied = series.include(completed, collectionFacets)
        assertEquals(CollectionFilter(cozy, applied, "work"), restored.filter(cozy))
        assertEquals(applied.exclude(calm, collectionFacets), restored.draft(cozy))
        assertEquals("work", again.query(cozy))
        assertEquals(TrackSort.TITLE, restored.sort)
        assertTrue(restored.stats && restored.renaming && restored.deleting)
    }

    @Test fun clearingTheFiltersAndClosingTheDialogsResetsThem() = runTest {
        val vm = viewModel(testGraph())
        vm.filterBy(cozy, seriesOnly to Polarity.EXCLUDE)
        vm.pickStatus(cozy, TrackStatus.COMPLETED)
        vm.search(cozy, "work")
        vm.showStats(true)
        vm.renaming(true)
        vm.clearFilters(cozy)
        vm.showStats(false)
        vm.renaming(false)
        // why: the state follows the repositories, so it shows the picks once the rows are read
        val state = vm.uiState.first { it.rows != null && it.filter(cozy) == CollectionFilter(cozy) && !it.stats }
        assertEquals("", vm.query(cozy))
        assertFalse(state.stats || state.renaming || state.deleting)
    }

    @Test fun whatNarrowsOneListDoesNotReachAnother() = runTest {
        val vm = viewModel(testGraph())
        val comics = CollectionList(family = FeedKind.COMICS)
        vm.filterBy(comics, calm to Polarity.EXCLUDE)
        vm.pickStatus(comics, TrackStatus.COMPLETED)
        vm.search(comics, "work")
        val inComics = vm.uiState.first { it.filter(comics) == CollectionFilter(comics, FacetSelection().include(completed, collectionFacets).exclude(calm, collectionFacets), "work") }
        assertEquals(CollectionFilter(), inComics.filter(CollectionList()))
        assertEquals(CollectionFilter(cozy), inComics.filter(cozy))
        assertEquals("", vm.query(cozy))
    }

    @Test fun aStatusChipReplacesEveryOtherStatusAndAllLiftsIt() = runTest {
        val vm = viewModel(testGraph())
        val comics = CollectionList(family = FeedKind.COMICS)
        vm.filterBy(comics, completed to Polarity.EXCLUDE, statusFacet(TrackStatus.PLANNED) to Polarity.INCLUDE, calm to Polarity.INCLUDE)
        vm.pickStatus(comics, TrackStatus.COMPLETED)
        vm.uiState.first { it.filter(comics).facets == FacetSelection().include(completed, collectionFacets).include(calm, collectionFacets) }
        vm.pickStatus(comics, null)
        vm.uiState.first { it.filter(comics).facets == FacetSelection().include(calm, collectionFacets) }
    }

    @Test fun theEditorStagesItsPicksUntilTheyAreApplied() = runTest {
        val vm = viewModel(testGraph())
        val all = CollectionList()
        vm.filterBy(all, completed to Polarity.INCLUDE)
        vm.openEditor(all)
        vm.edit(completed, Polarity.EXCLUDE)
        vm.edit(calm, Polarity.INCLUDE)
        vm.edit(calm, null)
        val open = vm.uiState.first { it.draft(all) == FacetSelection().exclude(completed, collectionFacets) }
        assertEquals(FacetSelection().include(completed, collectionFacets), open.filter(all).facets)
        assertNull(open.draft(cozy))
        vm.closeEditor()
        val closed = vm.uiState.first { it.draft(all) == null }
        assertEquals(FacetSelection().include(completed, collectionFacets), closed.filter(all).facets)
        vm.openEditor(all)
        vm.resetEditor()
        assertEquals(FacetSelection(), vm.uiState.first { it.draft(all) != null && it.draft(all) != closed.filter(all).facets }.draft(all))
        vm.applyEditor()
        assertNull(vm.uiState.first { it.filter(all) == CollectionFilter() && it.draft == null }.draft(all))
    }

    @Test fun removingAndClearingChipsKeepTheSearchAndTheQuickStatus() = runTest {
        val vm = viewModel(testGraph())
        val all = CollectionList()
        val done = FacetSelection().include(completed, collectionFacets)
        vm.filterBy(all, seriesOnly to Polarity.INCLUDE, calm to Polarity.EXCLUDE)
        vm.pickStatus(all, TrackStatus.COMPLETED)
        vm.search(all, "work")
        vm.removeFilter(all, calm)
        vm.uiState.first { it.filter(all) == CollectionFilter(all, series.include(completed, collectionFacets), "work") }
        vm.clearApplied(all)
        vm.uiState.first { it.filter(all) == CollectionFilter(all, done, "work") }
        vm.filterBy(all, statusFacet(TrackStatus.PLANNED) to Polarity.INCLUDE)
        vm.clearApplied(all)
        assertEquals("work", vm.uiState.first { it.filter(all) == CollectionFilter(all, query = "work") }.filter(all).query)
    }

    /** On a wide window the editor is a pane beside the chips. */
    @Test fun aChipUsedWhileTheEditorIsOpenOutlivesItsApply() = runTest {
        val vm = viewModel(testGraph())
        val all = CollectionList()
        vm.filterBy(all, seriesOnly to Polarity.INCLUDE, calm to Polarity.EXCLUDE)
        vm.openEditor(all)
        vm.pickStatus(all, TrackStatus.COMPLETED)
        vm.removeFilter(all, calm)
        vm.applyEditor()
        vm.uiState.first { it.draft == null && it.filter(all).facets == series.include(completed, collectionFacets) }

        vm.openEditor(all)
        vm.edit(calm, Polarity.INCLUDE)
        vm.clearApplied(all)
        vm.applyEditor()
        // why: the edit made in the editor is no chip, so clearing the chips leaves it
        assertEquals(FacetSelection().include(completed, collectionFacets).include(calm, collectionFacets), vm.uiState.first { it.draft == null && seriesOnly !in it.filter(all).facets.included[FacetKind.MEDIA].orEmpty() }.filter(all).facets)
    }

    private fun opened(finished: Boolean) = HistoryEntry("s", "a-1", ContentType.VIDEO, "E1", "u", lastWatchedAtMillis = 5, finished = finished, entry = EntryRef("a", "Work a", null, null, 1.0))

    @Test fun aSavedWorkInProgressIsOfferedToContinueAndResumesItsEntry() = runTest {
        val graph = testGraph()
        graph.tracking.save(work("a"))
        graph.db.history().upsert(opened(finished = false))
        val vm = viewModel(graph)
        val offered = vm.uiState.first { it.continuing.isNotEmpty() }.continuing.single()
        val saved = checkNotNull(offered.work)
        assertEquals("a", saved.seriesId)
        assertEquals("a-1", vm.next(saved)?.itemId)
    }

    @Test fun aWorkWhoseSourceNamesNoNextEntryResumesNothing() = runTest {
        val graph = testGraph()
        graph.tracking.save(work("a"))
        graph.db.history().upsert(opened(finished = true))
        val vm = viewModel(graph)
        val offered = vm.uiState.first { it.continuing.isNotEmpty() }.continuing.single()
        assertNull(vm.next(checkNotNull(offered.work)))
    }

    // why: an extension's call has a timeout, which the test clock of runTest would run out at once
    @Test fun aTapOnAContinueCardLooksForTheNextEntryHoweverFarItIs() = runBlocking<Unit> {
        val graph = testGraph()
        val manifest = """{"id":"s","name":"S","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["s.test"],"capabilities":["detail"]}"""
        val code = """globalThis.extension = {
  async series(id) { return { id, title: "Work a", url: "https://s.test/a", type: "video", sections: [{ id: "s1", title: "Season 1", number: 1 }] }; },
  async section(seriesId, sectionId, cursor) {
    const n = Number(cursor || 1);
    if (n === 9) throw new Error("down");
    const entry = { seriesId: "a", seriesTitle: "Work a", sectionId: "s1", section: 1, number: n };
    return { items: [{ id: "a-" + n, type: "video", title: "E" + n, url: "https://s.test/" + n, entry }], nextCursor: String(n + 1) };
  } };"""
        graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("s.test"))
        val vm = trackingViewModel(graph)
        suspend fun after(n: Int): String? {
            graph.db.history().upsert(opened(finished = true).copy(itemId = "a-$n", lastWatchedAtMillis = 5L + n, entry = EntryRef("a", "Work a", "s1", 1, n.toDouble())))
            return vm.next(work("a"))?.itemId
        }
        assertEquals("a-8", after(7))
        assertNull(after(8), "the page with the next one does not load, so the work's page opens and not the finished entry")
    }

    private val erotica = opened(finished = false).copy(contentRating = ContentRating.EROTICA)

    private suspend fun TestScope.stateWithAnAdultWork(): TrackingUiState {
        val graph = testGraph()
        listOf(work("a", TrackStatus.CURRENT, "Cozy"), work("b")).forEach { graph.tracking.save(it) }
        graph.db.history().upsert(erotica)
        return viewModel(graph).uiState.first { it.rows?.size == 2 && it.continuing.isNotEmpty() && it.ratings.isNotEmpty() }
    }

    private val openGate = ContentGate(max = ContentRating.PORNOGRAPHIC)

    @Test fun theGateLeavesAHiddenWorkOutOfTheRowsAndOfContinue() = runTest {
        val state = stateWithAnAdultWork()
        listOf(openGate.copy(sfwMode = true, style = SfwStyle.HIDE), ContentGate(max = ContentRating.SUGGESTIVE)).forEach { gate ->
            val shown = state.shown(gate)
            assertEquals(listOf("b"), shown.rows?.map { it.seriesId })
            assertTrue(shown.continuing.isEmpty())
        }
        assertEquals(HiddenBy.SFW_MODE, state.hiddenBy(openGate.copy(sfwMode = true, style = SfwStyle.HIDE), cozy))
        assertEquals(HiddenBy.AGE_LIMIT, state.hiddenBy(ContentGate(max = ContentRating.SUGGESTIVE), cozy))
        assertNull(state.hiddenBy(ContentGate(max = ContentRating.SUGGESTIVE), CollectionList()))
    }

    @Test fun aWorkOfAChannelGoesByItsChannel() {
        fun own(channel: String?, audience: Audience) = BrowseSource("@own", channel, "c", null, emptySet(), audience)
        val gate = contentGateOf(ContentRating.SAFE, sfwMode = false, SfwStyle.HIDE, listOf(own(null, Audience.ADULT), own("-1", Audience.GENERAL), own("-2", Audience.ADULT)))
        fun of(id: String) = TrackedWork("@own", id, ContentType.VIDEO, id, addedAtMillis = 1, updatedAtMillis = 1)
        val state = TrackingUiState(rows = listOf(of("-1:video:calm"), of("-2:video:night")))
        assertEquals(listOf("-1:video:calm"), state.shown(gate).rows?.map { it.seriesId })
        assertNull(state.hiddenBy(gate, CollectionList()))
    }

    @Test fun aSavedWorkGoesByTheMostAdultSourceOfItsExtension() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE, storedAdultSources = setOf("x"))
        val work = TrackedWork("x", "w", ContentType.VIDEO, "w", addedAtMillis = 1, updatedAtMillis = 1)
        val state = TrackingUiState(rows = listOf(work))
        assertEquals(ContentVisibility.HIDE, state.visibility(gate, work))
        assertEquals(HiddenBy.AGE_LIMIT, state.hiddenBy(gate, CollectionList()))
    }

    @Test fun theGateKeepsABlurredWorkAndSaysSo() = runTest {
        val state = stateWithAnAdultWork()
        val gate = openGate.copy(sfwMode = true, style = SfwStyle.BLUR)
        assertEquals(state, state.shown(gate))
        assertEquals(setOf("a" to ContentVisibility.BLUR, "b" to ContentVisibility.SHOW), state.rows.orEmpty().map { it.seriesId to state.visibility(gate, it) }.toSet())
        assertEquals(ContentVisibility.BLUR, state.visibility(gate, state.continuing.single()))
    }

    @Test fun turningSfwOffWritesThePref() = runTest {
        val graph = testGraph()
        graph.prefs.set(SfwModePref, true)
        viewModel(graph).turnSfwOff()
        assertFalse(graph.prefs.pref(SfwModePref).first { !it })
    }

    // why: a saved work can be of any type, and a type with no scale to draw its score in would take the whole list down
    @Test fun everyTypeHasAScaleAndLivesAndAudiobooksShareTheirFamilys() = runTest {
        val graph = testGraph()
        graph.prefs.set(scoreScalePref(ContentType.VIDEO), ScoreScale.FACES_3)
        graph.prefs.set(scoreScalePref(ContentType.BOOK), ScoreScale.POINT_100)
        val state = trackingViewModel(graph).uiState.first { it.scaleOf(ContentType.BOOK) == ScoreScale.POINT_100 && it.scaleOf(ContentType.VIDEO) == ScoreScale.FACES_3 }
        assertEquals(ScoreScale.POINT_100, state.scaleOf(ContentType.AUDIOBOOK))
        assertEquals(ScoreScale.FACES_3, state.scaleOf(ContentType.LIVE))
        ContentType.entries.forEach { state.scaleOf(it) }
    }

    @Test fun eachTypeHasItsStoredScoreScale() = runTest {
        val graph = testGraph()
        graph.prefs.set(scoreScalePref(ContentType.COMIC), ScoreScale.STARS_5)
        val vm = trackingViewModel(graph)
        assertEquals(ScoreScale.STARS_5, vm.uiState.first { it.scales[ContentType.COMIC] == ScoreScale.STARS_5 }.scales.getValue(ContentType.COMIC))
        assertEquals(ScoreScaleTypes.toSet(), vm.uiState.value.scales.keys)
    }
}
