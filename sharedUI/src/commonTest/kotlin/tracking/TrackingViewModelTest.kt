package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.CollectionFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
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

    private fun trackingViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()) = TrackingViewModel(graph.tracking, graph.seriesRepository, graph.artwork, handle, graph.prefs).also { made += it }

    private fun TestScope.viewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): TrackingViewModel = trackingViewModel(graph, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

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

    @Test fun theFiltersSortStatsPageAndDialogsAreRestoredFromTheSavedState() = runTest {
        val graph = testGraph()
        val handle = SavedStateHandle()
        val vm = viewModel(graph, handle)
        vm.pickFamily(FeedKind.SERIES)
        vm.pickStatus(cozy, TrackStatus.COMPLETED)
        vm.search(cozy, "work")
        vm.sortBy(TrackSort.TITLE)
        vm.showStats(true)
        vm.renaming(true)
        vm.deleting(true)
        val again = viewModel(graph, handle.restored())
        val restored = again.uiState.value
        assertEquals(CollectionFilter(TrackStatus.COMPLETED, "Cozy", FeedKind.SERIES, "work"), restored.filter(cozy))
        assertEquals("work", again.query(cozy))
        assertEquals(TrackSort.TITLE, restored.sort)
        assertTrue(restored.stats && restored.renaming && restored.deleting)
    }

    @Test fun clearingTheFiltersAndClosingTheDialogsResetsThem() = runTest {
        val vm = viewModel(testGraph())
        vm.pickFamily(FeedKind.SERIES)
        vm.pickStatus(cozy, TrackStatus.PAUSED)
        vm.search(cozy, "work")
        vm.showStats(true)
        vm.renaming(true)
        vm.clearFilters(cozy)
        vm.showStats(false)
        vm.renaming(false)
        // why: the state follows the repositories, so it shows the picks once the rows are read
        val state = vm.uiState.first { it.rows != null && it.filter(cozy) == CollectionFilter(tag = "Cozy") && !it.stats }
        assertEquals("", vm.query(cozy))
        assertFalse(state.stats || state.renaming || state.deleting)
    }

    @Test fun theFiltersOfOneListDoNotReachAnother() = runTest {
        val vm = viewModel(testGraph())
        val all = CollectionList()
        vm.pickStatus(all, TrackStatus.COMPLETED)
        vm.pickTag(all, "Cozy")
        vm.search(all, "work")
        val inAll = vm.uiState.first { it.filter(all) == CollectionFilter(TrackStatus.COMPLETED, "Cozy", query = "work") }
        assertEquals(CollectionFilter(tag = "Cozy"), inAll.filter(cozy))
        assertEquals("", vm.query(cozy))
        vm.pickStatus(cozy, TrackStatus.PAUSED)
        val inCozy = vm.uiState.first { it.filter(cozy) == CollectionFilter(TrackStatus.PAUSED, "Cozy") }
        assertEquals(CollectionFilter(), inCozy.filter(all))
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
