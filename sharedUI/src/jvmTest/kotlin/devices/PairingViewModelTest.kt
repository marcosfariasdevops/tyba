package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** PairingViewModel over a test library's sync service (docs/ui.md): one connection check per opened dialog, and closing ends pairing. */
@OptIn(ExperimentalCoroutinesApi::class)
class PairingViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    // why: the state is only live while something collects it; the answers come from the database on other threads, so the wait is real time
    private fun <T> PairingViewModel.whileCollected(block: suspend () -> T): T = runBlocking {
        val collector = launch { uiState.collect {} }
        try {
            withTimeout(15_000) { block() }
        } finally {
            collector.cancelAndJoin()
        }
    }

    @Test fun aCheckOpenedAgainStartsFromNothing() {
        val vm = PairingViewModel(testLibrary().deviceSync)
        vm.whileCollected {
            vm.openCheck()
            vm.checkDevices(listOf("p"))
            assertTrue(vm.uiState.first { it.check.check.started }.check.check.started)
            vm.closeCheck()
            vm.openCheck()
            assertFalse(vm.uiState.first { !it.check.check.started }.check.check.started)
        }
    }

    @Test fun aClosedCheckIgnoresItsEvents() {
        val vm = PairingViewModel(testLibrary().deviceSync)
        vm.whileCollected {
            vm.closeCheck()
            vm.checkDevices(listOf("p"))
            vm.probe("10.0.0.5:47110")
            val check = vm.uiState.first().check.check
            assertFalse(check.started)
            assertNull(check.typed)
        }
    }

    @Test fun closingEndsPairing() {
        val library = testLibrary()
        val vm = PairingViewModel(library.deviceSync)
        try {
            vm.whileCollected {
                vm.open(null)
                vm.close()
                assertNull(vm.uiState.first { it.pair.pairing == null }.pair.pairing)
            }
            assertNull(library.deviceSync.pairing.value)
        } finally {
            // why: opening pairing starts the sync service, whose dial loop would otherwise outlive the test and reach for Main after resetMain
            runBlocking { library.deviceSync.stop() }
        }
    }
}
