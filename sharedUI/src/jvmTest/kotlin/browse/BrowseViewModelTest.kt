package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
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
import kotlin.test.assertNull

/** BrowseViewModel over the in-memory library (docs/ui.md): the search state that survives process death in its SavedStateHandle, and the type picked on the home. */
@OptIn(ExperimentalCoroutinesApi::class)
class BrowseViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): BrowseViewModel = testBrowseViewModel(testLibrary(), handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun theQueryAndItsScopeAreRestoredFromTheSavedState() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.only = "a"
        vm.widened = true
        vm.query = "cats"
        val back = viewModel(handle.restored())
        assertEquals("cats", back.query)
        assertEquals("a", back.only)
        assertEquals(true, back.widened)
    }

    @Test fun clearingForgetsTheQueryAndTheScope() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.query = "cats"
        vm.only = "a"
        vm.clear()
        val back = viewModel(handle.restored())
        assertEquals("", back.query)
        assertNull(back.only)
        assertEquals(false, back.widened)
    }

    @Test fun closingTheSearchPutsTheFieldBackToTheSubmittedQuery() = runTest {
        val vm = viewModel()
        vm.submit("cats")
        vm.query = "dogs"
        vm.restoreQuery()
        assertEquals("cats", vm.query)
    }

    @Test fun pickingATypeStoresItAndWidensNoMore() = runTest {
        val vm = viewModel()
        vm.widened = true
        vm.selectType(ContentType.COMIC)
        assertEquals(ContentType.COMIC, vm.uiState.first { it.type != null }.type)
        assertEquals(false, vm.widened)
    }
}
