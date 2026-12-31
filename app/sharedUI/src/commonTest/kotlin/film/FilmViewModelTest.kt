package io.gitlab.marcosfariasdev.tyba.sharedui.film

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** FilmViewModel over the test library's repositories: what of the source, history and the library the page goes by. */
@OptIn(ExperimentalCoroutinesApi::class)
class FilmViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(graph: TestGraph = filmGraph(), route: FilmRoute = harborRoute, handle: SavedStateHandle = SavedStateHandle()): FilmViewModel = testFilmViewModel(graph, route, handle).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    @Test fun theFirstFrameIsWhatTheCardKnewWithItsRatingToBeKnown() {
        val state = testFilmViewModel(filmGraph(), harborRoute).also { made += it }.uiState.value
        assertEquals(harborRoute.item(), state.item)
        assertTrue(state.ratingPending)
        assertNull(state.detail)
    }

    @Test fun theCardsOwnRatingWaitsForTheOnesKeptHere() {
        val safe = FilmUiState(harborRoute.item().copy(contentRating = ContentRating.SAFE), loading = false)
        assertNull(safe.rating)
        assertTrue(safe.ratingPending, "with no rating and one to come, the gate takes the strictest")
        assertEquals(ContentRating.SAFE, safe.copy(read = true).rating)
    }

    @Test fun aFilmSavedUnratedKeepsTheRatingItsSourceGives() = runTest {
        val graph = filmGraph(ADULT_FILM)
        graph.tracking.saveFilm(harborRoute.item())
        viewModel(graph).uiState.first { it.detail != null }
        val key = SubKey(FILM_SOURCE, filmId("h"))
        assertEquals(ContentRating.EROTICA, graph.tracking.savedWorks().first { it.films[key]?.rating != null }.films[key]?.rating)
    }

    @Test fun theEditorKeepsItsRowWhileThePageComesBack() = runTest {
        val graph = filmGraph()
        val answers = MutableStateFlow(true)
        val library = object : TrackingRepository by graph.tracking {
            override fun work(source: String, seriesId: String): Flow<TrackedWork?> = flow {
                answers.first { it }
                emitAll(graph.tracking.work(source, seriesId))
            }
        }
        val vm = testFilmViewModel(graph, harborRoute, tracking = library).also { made += it }
        val visit = launch(start = CoroutineStart.UNDISPATCHED) { vm.uiState.collect {} }
        vm.show(FilmDialog.EDIT)
        val row = assertNotNull(vm.uiState.first { it.editing != null && it.read }.editing)

        visit.cancelAndJoin()
        // why: the library is held, so the state after the return is the one made before it was read again
        answers.value = false
        // why: the page's flows feed each other, so each stops its own timeout after the one that reads it
        advanceTimeBy(60_000)
        val states = mutableListOf<FilmUiState>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { vm.uiState.collect { states += it } }
        advanceTimeBy(1_000)
        assertTrue(states.isNotEmpty())
        assertTrue(states.all { it.editing == row && it.read }, "neither the editor nor what was read of the film goes away meanwhile")
    }

    @Test fun theSourceMarksAFilmTheUserSaved() = runTest {
        val vm = viewModel(route = harborRoute.copy(title = "Saved long ago", marked = false))
        val item = vm.uiState.first { it.detail != null }.item
        assertEquals(ItemKind.WORK, item.kind)
        assertEquals("Harbor", item.title)
        assertEquals(6_720L, item.durationSeconds)
    }

    @Test fun theStrictestRatingEverSeenOfTheFilmHolds() = runTest {
        val graph = filmGraph()
        graph.tracking.saveFilm(harborRoute.copy(rating = ContentRating.EROTICA).item())
        val state = viewModel(graph).uiState.first { it.read && it.detail != null }
        assertEquals(ContentRating.EROTICA, state.item.contentRating)
        assertEquals(false, state.ratingPending)
    }

    @Test fun theEditorOpensOnANewRowAndComesBackAfterProcessDeath() = runTest {
        val handle = SavedStateHandle()
        val graph = filmGraph()
        val vm = viewModel(graph, handle = handle)
        assertNull(vm.uiState.first { it.read }.editing)
        vm.show(FilmDialog.EDIT)
        assertNotNull(vm.uiState.first { it.editing != null }.editing)
        val restored = viewModel(graph, handle = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null))
        assertNotNull(restored.uiState.first { it.editing != null }.editing)
        restored.show(null)
        assertNull(restored.uiState.first { it.editing == null }.editing)
    }

    @Test fun aSourceThatFailsLeavesWhatItsCardKnew() = runTest {
        val state = viewModel(filmGraph("""globalThis.extension = { async detail() { throw new Error("down"); } };""")).uiState.first { it.error != null }
        assertEquals("Harbor", state.item.title)
        assertEquals(false, state.loading)
    }
}
