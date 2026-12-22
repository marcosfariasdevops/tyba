package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** DevicesViewModel over a test library's sync service, host and prefs (docs/ui.md): what Settings › Devices, sync & backup shows, and the open device in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class DevicesViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun viewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()) = DevicesViewModel(graph.deviceSync, graph.syncHost, graph.networkPolicy, graph.prefs, handle)

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    // why: the state is only live while something collects it; the answers come from the database on other threads, so the wait is real time
    private fun <T> DevicesViewModel.whileCollected(block: suspend () -> T): T = runBlocking {
        val collector = launch { uiState.collect {} }
        try {
            withTimeout(15_000) { block() }
        } finally {
            collector.cancelAndJoin()
        }
    }

    @Test fun theCardStartsWithSyncOffAndTheHostsName() {
        val graph = testGraph()
        val state = viewModel(graph).uiState.value
        assertFalse(state.syncOn)
        assertEquals(graph.syncHost.deviceName, state.name)
        assertNull(state.open)
    }

    @Test fun syncStoredOnShowsOnBeforeTheStateIsCollected() {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(SyncOnPref, true)
            // why: prefState holds the stored rows once they have loaded, which a running app has done long before Settings opens
            withTimeout(15_000) { graph.prefs.prefState(SyncOnPref).first { it } }
        }
        assertTrue(viewModel(graph).uiState.value.syncOn)
    }

    @Test fun turningSyncOnAndPausingShowInTheState() {
        val vm = viewModel(testGraph())
        vm.whileCollected {
            vm.setSyncOn(true)
            assertTrue(vm.uiState.first { it.syncOn }.syncOn)
            vm.setPaused(true)
            assertTrue(vm.uiState.first { it.paused }.paused)
        }
    }

    @Test fun theNetworkPolicyIsKept() {
        val vm = viewModel(testGraph())
        vm.whileCollected {
            vm.setPolicy(SyncNetworkPolicy.ALWAYS)
            assertEquals(SyncNetworkPolicy.ALWAYS, vm.uiState.first { it.net.policy == SyncNetworkPolicy.ALWAYS }.net.policy)
        }
    }

    @Test fun aTypeTurnedOffLeavesTheSyncedTypes() {
        val vm = viewModel(testGraph())
        vm.whileCollected {
            assertTrue(SyncType.HISTORY in vm.uiState.first { it.syncedTypes.isNotEmpty() }.syncedTypes)
            vm.setSyncType(SyncType.HISTORY, false)
            assertFalse(SyncType.HISTORY in vm.uiState.first { SyncType.HISTORY !in it.syncedTypes }.syncedTypes)
        }
    }

    @Test fun theOpenDeviceIsRestoredFromTheSavedState() {
        val graph = testGraph()
        val handle = SavedStateHandle()
        val vm = viewModel(graph, handle)
        vm.whileCollected {
            vm.openDevice("p")
            assertEquals("p", vm.uiState.first { it.open != null }.open)
        }
        val restored = viewModel(graph, handle.restored())
        restored.whileCollected { assertEquals("p", restored.uiState.first { it.open != null }.open) }
        restored.whileCollected {
            restored.closeDevice()
            assertNull(restored.uiState.first { it.open == null }.open)
        }
    }
}
