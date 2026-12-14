package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * TrackingViewModel (docs/ui.md): the rows and covers it reads, its writes, and the state that survives process death in its SavedStateHandle.
 */
// why: TrackingRepository has twenty members that Tracking never reads, so the ViewModel runs over the real in-memory repositories of testLibrary() and not a fake of them
@OptIn(ExperimentalCoroutinesApi::class)
class TrackingViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun work(id: String, status: TrackStatus = TrackStatus.CURRENT, vararg tags: String) = TrackedWork("s", id, ContentType.VIDEO, "Work $id", status = status, addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList())

    private fun trackingViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()) = TrackingViewModel(library.tracking, library.artwork, handle, library.prefs).also { made += it }

    private fun TestScope.viewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): TrackingViewModel = trackingViewModel(library, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun rowsAreNullUntilTheFirstQueryAnswers() {
        assertNull(trackingViewModel(testLibrary()).uiState.value.rows)
    }

    @Test fun exposesEveryTrackedWork() = runTest {
        val library = testLibrary()
        listOf(work("a"), work("b", TrackStatus.COMPLETED)).forEach { library.tracking.save(it) }
        val vm = viewModel(library)
        assertEquals(setOf("a", "b"), vm.uiState.first { it.rows?.size == 2 }.rows.orEmpty().map { it.seriesId }.toSet())
    }

    @Test fun movingAWorkToAnotherStatusWritesIt() = runTest {
        val library = testLibrary()
        library.tracking.save(work("a"))
        val vm = viewModel(library)
        val row = vm.uiState.first { it.rows?.size == 1 }.rows.orEmpty().single()
        vm.setStatus(row, TrackStatus.DROPPED)
        assertEquals(TrackStatus.DROPPED, vm.uiState.first { it.rows?.singleOrNull()?.status == TrackStatus.DROPPED }.rows.orEmpty().single().status)
    }

    @Test fun renamingAndDeletingATagWriteThroughTheRepository() = runTest {
        val library = testLibrary()
        library.tracking.save(work("a", TrackStatus.CURRENT, "Cozy"))
        val vm = viewModel(library)
        vm.renameTag("Cozy", "Calm")
        assertEquals(listOf("Calm"), vm.uiState.first { it.rows?.singleOrNull()?.tagList == listOf("Calm") }.rows.orEmpty().single().tagList)
        vm.deleteTag("Calm")
        assertTrue(vm.uiState.first { it.rows?.singleOrNull()?.tagList?.isEmpty() == true }.rows.orEmpty().single().tagList.isEmpty())
    }

    @Test fun theChipsSortStatsPageAndDialogsAreRestoredFromTheSavedState() = runTest {
        val library = testLibrary()
        val handle = SavedStateHandle()
        val vm = viewModel(library, handle)
        vm.pickType("VIDEO")
        vm.pickTagStatus("Cozy", TrackStatus.COMPLETED)
        vm.sortBy(TrackSort.TITLE)
        vm.showStats(true)
        vm.renaming(true)
        vm.deleting(true)
        val restored = viewModel(library, handle.restored()).uiState.value
        assertEquals("VIDEO", restored.typeName)
        assertEquals("Cozy", restored.tagStatusTag)
        assertEquals(TrackStatus.COMPLETED.name, restored.tagStatusName)
        assertEquals(TrackSort.TITLE, restored.sort)
        assertTrue(restored.stats && restored.renaming && restored.deleting)
    }

    @Test fun clearingTheChipsAndClosingTheDialogsResetsThem() = runTest {
        val vm = viewModel(testLibrary())
        vm.pickType("VIDEO")
        vm.pickTagStatus("Cozy", TrackStatus.PAUSED)
        vm.showStats(true)
        vm.renaming(true)
        vm.pickType(null)
        vm.pickTagStatus("Cozy", null)
        vm.showStats(false)
        vm.renaming(false)
        val state = vm.uiState.value
        assertNull(state.typeName)
        assertNull(state.tagStatusName)
        assertFalse(state.stats || state.renaming || state.deleting)
    }

    @Test fun eachTypeHasItsStoredScoreScaleOnTheFirstFrame() = runTest {
        val library = testLibrary()
        library.prefs.set(scoreScalePref(ContentType.COMIC), ScoreScale.STARS_5)
        val vm = trackingViewModel(library)
        assertEquals(ScoreScale.STARS_5, vm.uiState.first { it.scales[ContentType.COMIC] == ScoreScale.STARS_5 }.scales.getValue(ContentType.COMIC))
        assertEquals(ScoreScaleTypes.toSet(), vm.uiState.value.scales.keys)
    }
}
