package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WatchTogetherViewModel over a test library's watch session (docs/ui.md): the link and its entry survive process death, and nothing shows before a session runs. */
@OptIn(ExperimentalCoroutinesApi::class)
class WatchTogetherViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()): WatchTogetherViewModel {
        val graph = testGraph()
        return WatchTogetherViewModel(graph.watchTogether, graph.deviceSync, handle)
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun startsWithNothingOpen() {
        val vm = viewModel()
        assertNull(vm.link)
        assertFalse(vm.enteringLink)
        assertNull(vm.joining)
        assertNull(vm.invitation)
        assertNull(vm.ending)
        assertFalse(vm.working)
    }

    @Test fun theLinkAndItsEntryAreRestoredFromTheSavedState() {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.enteringLink = true
        vm.link = "tyba://watch?n=Alice"
        assertTrue(vm.enteringLink)
        assertEquals("tyba://watch?n=Alice", vm.link)
        val restored = viewModel(handle.restored())
        assertTrue(restored.enteringLink)
        assertEquals("tyba://watch?n=Alice", restored.link)
        restored.link = null
        assertNull(restored.link)
    }

    // why: real time, not runTest's: a notice is sent after its string loads on another thread, which virtual time would skip past and never see
    @Test fun noNoticeShowsBeforeASessionRuns() = runBlocking {
        val vm = viewModel()
        vm.cancelEnd()
        vm.closeInvite()
        assertNull(withTimeoutOrNull(1_000) { vm.messages.first() })
    }
}
