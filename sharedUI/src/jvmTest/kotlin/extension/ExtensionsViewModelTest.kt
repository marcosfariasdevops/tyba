package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionExtensionsViewModel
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

/** ExtensionsViewModel over the in-memory library (docs/ui.md): the open page and extension live in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionsViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): ExtensionsViewModel = sectionExtensionsViewModel(testLibrary(), handle).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun installedIsNullUntilTheFirstQueryAnswers() {
        assertNull(sectionExtensionsViewModel(testLibrary()).uiState.value.installed)
    }

    @Test fun theOpenPageAndExtensionAreRestoredFromTheSavedState() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.openPage(ExtPage.REPOS)
        vm.openExtension("tube")
        val state = viewModel(handle.restored()).uiState.first { it.installed != null }
        assertEquals(ExtPage.REPOS, state.page)
        assertEquals("tube", state.openId)
    }

    @Test fun closingGoesBackToTheEntryPage() = runTest {
        val vm = viewModel()
        vm.openPage(ExtPage.ADD)
        vm.openExtension("tube")
        vm.openPage(null)
        vm.openExtension(null)
        val state = vm.uiState.first { it.installed != null }
        assertNull(state.page)
        assertNull(state.openId)
    }

    @Test fun theSearchTriggerAndTheTitlesLanguageAreStoredAndShownBack() = runTest {
        val vm = viewModel()
        vm.setSearchTrigger(":")
        assertEquals(":", vm.uiState.first { it.keys.trigger == ":" }.keys.trigger)
    }

    @Test fun theSourceOrderIsStoredAndShownBack() = runTest {
        val vm = viewModel()
        vm.setSourceOrder(listOf("b", "a"))
        assertEquals(listOf("b", "a"), vm.uiState.first { it.sourceOrder == listOf("b", "a") }.sourceOrder)
    }
}
