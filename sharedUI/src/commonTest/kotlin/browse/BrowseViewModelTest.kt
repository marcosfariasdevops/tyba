package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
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
class BrowseViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): BrowseViewModel = testBrowseViewModel(testGraph(), handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun theQueryAndItsScopeAreRestoredFromTheSavedState() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.field.only = "a"
        vm.field.widened = true
        vm.field.query = "cats"
        val back = viewModel(handle.restored())
        assertEquals("cats", back.field.query)
        assertEquals("a", back.field.only)
        assertEquals(true, back.field.widened)
    }

    @Test fun clearingForgetsTheQueryAndTheScope() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.field.query = "cats"
        vm.field.only = "a"
        vm.field.clear()
        val back = viewModel(handle.restored())
        assertEquals("", back.field.query)
        assertNull(back.field.only)
        assertEquals(false, back.field.widened)
    }

    @Test fun closingTheSearchPutsTheFieldBackToTheSubmittedQuery() = runTest {
        val vm = viewModel()
        vm.field.submit("cats")
        vm.field.query = "dogs"
        vm.field.restoreQuery()
        assertEquals("cats", vm.field.query)
    }

    @Test fun pickingATypeStoresItAndWidensNoMore() = runTest {
        val vm = viewModel()
        vm.field.widened = true
        vm.selectType(ContentType.COMIC)
        assertEquals(ContentType.COMIC, vm.uiState.first { it.type != null }.type)
        assertEquals(false, vm.field.widened)
    }

    @Test fun theDensityAndHideSubscribedAreStoredAndShownBack() = runTest {
        val vm = viewModel()
        vm.setDensity(LayoutScreen.SEARCH, FeedDensity.LIST)
        vm.setHideSubscribed(true)
        val s = vm.uiState.first { it.hideSubscribed && it.searchDensity == FeedDensity.LIST }
        assertEquals(LayoutScreen.BROWSE.default, s.density)
    }

    @Test fun turningSfwOffStoresIt() = runTest {
        val vm = viewModel()
        vm.setSfw(true)
        vm.uiState.first { it.sfw.on }
        vm.turnSfwOff()
        assertEquals(false, vm.uiState.first { !it.sfw.on }.sfw.on)
    }

    @Test fun showingTheSeeAllPageSearchesItsRoute() = runTest {
        val vm = viewModel()
        vm.showResults(BrowseResultsRoute("ext", "cats"))
        assertEquals("cats", vm.resultsSearch.state.value.searched)
        vm.showResults(BrowseResultsRoute("ext", "dogs"))
        assertEquals("dogs", vm.resultsSearch.state.value.searched)
    }

    @Test fun aSourceIsPinnedMovedAndUnpinned() = runTest {
        val vm = viewModel()
        for (key in listOf("a", "b", "c")) vm.toggleSourcePin(key)
        vm.uiState.first { it.sourcePins == listOf("a", "b", "c") }
        vm.moveSourcePin("c", -2)
        vm.uiState.first { it.sourcePins == listOf("c", "a", "b") }
        vm.toggleSourcePin("a")
        assertEquals(listOf("c", "b"), vm.uiState.first { it.sourcePins.size == 2 }.sourcePins)
    }
}
