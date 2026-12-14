package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.seriesHandleOf
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedui.testSeriesViewModel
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

/** SeriesViewModel over the test library's repositories (docs/ui.md): what the page shows, and the open dialogs that survive process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val route = SeriesRoute("s.ext", "m", "Title")

    private fun TestScope.viewModel(handle: SavedStateHandle = seriesHandleOf(route)): SeriesViewModel = testSeriesViewModel(testLibrary(), route, handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun startsWithNothingLoadedAndNoDialog() {
        val state = testSeriesViewModel(testLibrary(), route).uiState.value
        assertNull(state.info)
        assertTrue(state.dialogs.isEmpty())
        assertTrue(state.hasCopy)
    }

    @Test fun loadsTheSeriesAsNeitherFollowedNorTracked() = runTest {
        val state = viewModel().uiState.first { it.info != null }
        assertFalse(state.followed)
        assertNull(state.tracked)
    }

    @Test fun showsAndHidesADialog() = runTest {
        val vm = viewModel()
        vm.show(SeriesDialog.EDIT)
        assertTrue(vm.uiState.first { it.shows(SeriesDialog.EDIT) }.shows(SeriesDialog.EDIT))
        vm.hide(SeriesDialog.EDIT)
        assertFalse(vm.uiState.first { !it.shows(SeriesDialog.EDIT) }.shows(SeriesDialog.EDIT))
    }

    @Test fun theOpenDialogsAreRestoredFromTheSavedState() = runTest {
        val handle = seriesHandleOf(route)
        viewModel(handle).show(SeriesDialog.LINK)
        val vm = viewModel(handle.restored())
        assertEquals(setOf(SeriesDialog.LINK), vm.uiState.first { it.dialogs.isNotEmpty() }.dialogs)
    }
}
