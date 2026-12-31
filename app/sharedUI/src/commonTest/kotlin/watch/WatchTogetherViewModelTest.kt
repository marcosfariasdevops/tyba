package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.FakeSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchInvite
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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
        val state = vm.uiState.value
        assertNull(state.link)
        assertFalse(state.enteringLink)
        assertNull(state.joining)
        assertNull(state.invitation)
        assertNull(state.ending)
        assertFalse(state.working)
    }

    @Test fun theLinkAndItsEntryAreRestoredFromTheSavedState() {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.setEnteringLink(true)
        vm.setLink("tyba://watch?n=Alice")
        assertTrue(vm.uiState.value.enteringLink)
        assertEquals("tyba://watch?n=Alice", vm.uiState.value.link)
        val restored = viewModel(handle.restored())
        assertTrue(restored.uiState.value.enteringLink)
        assertEquals("tyba://watch?n=Alice", restored.uiState.value.link)
        restored.setLink(null)
        assertNull(restored.uiState.value.link)
    }

    @Test fun presentingALinkClosesTheEntryAndRestoresTheShownLink() {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.setEnteringLink(true)
        vm.presentLink("tyba://watch?n=Bob")
        val state = vm.uiState.value
        assertFalse(state.enteringLink)
        assertEquals("tyba://watch?n=Bob", state.link)
        val restored = viewModel(handle.restored())
        assertFalse(restored.uiState.value.enteringLink)
        assertEquals("tyba://watch?n=Bob", restored.uiState.value.link)
    }

    // why: real time, not runTest's: a notice is sent after its string loads on another thread, which virtual time would skip past and never see
    @Test fun noNoticeShowsBeforeASessionRuns() = runBlocking {
        val vm = viewModel()
        vm.cancelEnd()
        vm.closeInvite()
        assertNull(withTimeoutOrNull(1_000) { vm.messages.first() })
    }

    @Test fun withoutSocketsEveryWayInSaysItIsUnavailable() = runBlocking {
        val graph = testGraph(syncSockets = FakeSyncSockets(available = false))
        val vm = WatchTogetherViewModel(graph.watchTogether, graph.deviceSync, SavedStateHandle())
        val ways = listOf<WatchTogetherViewModel.() -> Unit>(
            { setEnteringLink(true) },
            { presentLink("tyba://watch?n=Bob") },
            { start(PlayItem("source", "id", ContentType.VIDEO, "title", "https://example.org/id"), 0L, null) },
            { join(WatchInvite("a".repeat(64), "A".repeat(22), 42L, "Alice", listOf("localhost:47111"))) },
        )
        for (way in ways) {
            vm.way()
            assertEquals(WatchMessage(PlayerRes.string.watch_unavailable), withTimeout(10_000) { vm.messages.first() })
            assertEquals(WatchTogetherUiState(), vm.uiState.value)
        }
    }
}
