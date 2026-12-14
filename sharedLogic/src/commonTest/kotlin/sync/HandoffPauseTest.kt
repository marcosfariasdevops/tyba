package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HandoffPauseTest {
    // why: #793. The test scheduler runs the request between the start of Handoff.run and the first run of its collectors, the window a busy player thread opens on a loaded machine. drop(1) took that request for the baseline and the device kept playing
    @Test fun aPauseRequestBeforeTheCollectorSubscribesPausesTheDevice() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val library = testLibrary()
        val engine = FakeEngine()
        val controller = PlayerController(library, engine, backgroundScope)
        val requests = MutableStateFlow(0L)
        engine.begin()
        assertTrue(engine.state.value.playing)

        val handoff = launch(dispatcher) { Handoff(library.deviceSync, library.watchTogether, library.prefs, library.clock, controller, emptyFlow(), requests).run { } }
        launch(dispatcher) { requests.value = 1 }
        advanceUntilIdle()
        handoff.cancel()

        assertFalse(engine.state.value.playing)
    }
}
