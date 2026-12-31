package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.LinkTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.LinkedWorks
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WaitingWorksUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/** Library › To link (#840): what it lists and picks, and how a work leaves it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ToLinkViewModelTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) = ToLinkViewModel(
        handle,
        graph.get(),
        WaitingWorksUseCase(graph.get(), sectionContentGate(graph), sectionInstalledSources(graph)),
        sectionInstalledSources(graph),
        graph.prefs,
        graph.get(),
        graph.get(),
    ).also { made += it }

    private suspend fun ToLinkViewModel.listing(total: Int) = uiState.first { it.all?.size == total }

    private fun ToLinkUiState.ids() = rows.map { it.id }

    private suspend fun saved(source: String, seriesId: String) = graph.db.tracked().get(source, seriesId)

    @Test fun theChipsTellFoundWorksFromTheOthers() = runTest {
        graph.seedToLink()
        val vm = viewModel()
        val all = vm.listing(3)
        assertEquals(2, all.found)
        assertEquals(emptySet(), all.selected, "nothing is picked for the user")
        assertEquals(listOf("harbor.shows", "pier.archive"), all.rows.first { it.id == "a" }.finds.map { it.sourceKey })
        val expected = mapOf(ToLinkFilter.FOUND to setOf("a", "b"), ToLinkFilter.NO_SOURCE to setOf("c"), ToLinkFilter.SERIES to setOf("b", "c"), ToLinkFilter.COMICS to setOf("a"))
        for ((chip, ids) in expected) {
            vm.setFilter(chip)
            assertEquals(ids, vm.uiState.first { it.filter == chip }.ids().toSet(), chip.name)
        }
    }

    @Test fun selectFoundPicksOnlyWhatASourceHasAndLinksItAtOnce() = runTest {
        graph.seedToLink()
        val vm = viewModel()
        vm.listing(3)
        vm.selectFound()
        val picked = vm.uiState.first { it.selected.isNotEmpty() }.selected
        assertEquals(setOf("a", "b"), picked)
        val done = CompletableDeferred<LinkedWorks>()
        vm.linkFound(picked) { done.complete(it) }
        assertEquals(2, done.await().count)
        assertEquals(listOf("c"), vm.listing(1).ids())
        val work = assertNotNull(saved("harbor.shows", "harbor.shows-b"))
        assertEquals(listOf("Paper Moon Station", TrackStatus.CURRENT, 80), listOf(work.title, work.status, work.score))
        vm.undo(done.await())
        assertEquals(3, vm.listing(3).total)
        assertNull(saved("harbor.shows", "harbor.shows-b"))
    }

    @Test fun aWorkThatNoSourceHasIsNotPicked() = runTest {
        graph.seedToLink()
        val vm = viewModel()
        vm.listing(3)
        vm.toggle("c")
        vm.toggle("a")
        assertEquals(setOf("a"), vm.uiState.first { it.selected.isNotEmpty() }.selected)
    }

    @Test fun aRefusedWorkWaitsWithoutASourceUntilTheUndo() = runTest {
        graph.seedToLink()
        val vm = viewModel()
        vm.listing(3)
        val refused = vm.refuse(setOf("b"))
        val left = vm.uiState.first { it.found == 1 }
        assertEquals(3, left.total)
        vm.offerAgain(refused)
        assertEquals(2, vm.uiState.first { it.found == 2 }.found)
    }

    @Test fun aRemovedWorkComesBackWithTheUndo() = runTest {
        graph.seedToLink()
        val vm = viewModel()
        vm.listing(3)
        val removed = assertNotNull(vm.remove("a"))
        assertEquals(1, vm.listing(2).found)
        vm.restore(removed)
        assertEquals(2, vm.listing(3).found)
    }

    @Test fun aSeriesFoundByHandIsAskedAboutAndThenLinked() = runTest {
        graph.seedToLink()
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.listing(3)
        vm.choose("c")
        assertEquals("c", vm.uiState.first { it.choosing != null }.choosing?.id)
        assertEquals("c", viewModel(handle).uiState.first { it.choosing != null }.choosing?.id, "the page is there after the process died")
        vm.ask("c", LinkTarget("harbor.shows", "s9", ContentType.VIDEO, "Static Nine", "https://harbor.shows.test/s9"), "harbor.shows", blurred = false)
        val pick = assertNotNull(vm.uiState.first { it.pick?.target?.entries != null }.pick)
        assertEquals(listOf<Any?>(2024, 12, false), listOf(pick.year, pick.target.entries, pick.saved))
        assertNull(saved("harbor.shows", "s9"), "nothing is linked before the user says so")
        val done = CompletableDeferred<LinkedWorks>()
        vm.linkPick { done.complete(it) }
        assertEquals(1, done.await().count)
        val after = vm.listing(2)
        assertNull(after.choosing)
        assertNull(after.pick)
        assertEquals("2026-05-03", saved("harbor.shows", "s9")?.startedOn)
    }

    @Test fun theQuestionSaysThatTheSeriesIsInLibraryAlready() = runTest {
        graph.seedToLink()
        graph.db.tracked().upsert(TrackedWork("harbor.shows", "harbor.shows-b", ContentType.VIDEO, "Paper Moon Station", addedAtMillis = 1, updatedAtMillis = 1))
        val vm = viewModel()
        val find = vm.listing(3).rows.first { it.id == "b" }.finds.first()
        vm.ask("b", find.target, find.sourceKey, blurred = false, year = find.year)
        assertTrue(assertNotNull(vm.uiState.first { it.pick != null }.pick).saved)
        vm.dismissPick()
        assertNull(vm.uiState.first { it.pick == null }.pick)
    }

    @Test fun aBlurredWorkStaysBlurredOnceItsSeriesIsRefused() = runTest {
        graph.seedToLink()
        graph.db.pendingFinds().insertAll(listOf(findOf("b", "harbor.shows", "Paper Moon Station", rating = ContentRating.EROTICA)))
        graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        graph.prefs.set(SfwModePref, true)
        val vm = viewModel()
        assertTrue(vm.listing(3).rows.first { it.id == "b" }.blurred)
        vm.refuse(setOf("b"))
        val row = vm.uiState.first { it.found == 1 }.rows.first { it.id == "b" }
        assertEquals(listOf(0, true), listOf<Any>(row.finds.size, row.blurred))
    }

    @Test fun aWorkOverTheAgeLimitIsNeitherListedNorCounted() = runTest {
        graph.seedToLink()
        graph.db.pendingFinds().insertAll(listOf(findOf("b", "harbor.shows", "Paper Moon Station", rating = ContentRating.EROTICA)))
        graph.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        val vm = viewModel()
        assertEquals(setOf("a", "c"), vm.listing(2).ids().toSet())
    }
}
