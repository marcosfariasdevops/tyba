package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val AT = 600_000L
private const val MINUTE = 60_000L

// why: #2104. The player opens what the handoff hands it in a turn of its own. Its scheduler runs here only when a test says so, which is the wait of a loaded device
@OptIn(ExperimentalCoroutinesApi::class)
class HandoffTakeUpTest {
    private var now = 1_000_000_000L
    private val player = TestCoroutineScheduler()
    private val playerScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(player))
    private val library = testGraph(clock = { now })
    private val engine = FakeEngine()
    private val controller = PlayerController(library, engine, playerScope)
    private val peers = MutableStateFlow<List<RemotePlayback>>(emptyList())

    private fun episode(id: String) = PlayItem(RSS_SOURCE, id, ContentType.PODCAST, "Episode $id", "https://x/$id.mp3", durationSeconds = 3_600)

    private fun TestScope.peerPlays(id: String, playing: Boolean) {
        peers.value = listOf(RemotePlayback("other", "Tablet", episode(id).toWire(), AT, playing, now))
        runCurrent()
    }

    /** The engine says something while the player has not opened what it was handed yet. */
    private fun TestScope.engineStirs() {
        engine.setVolume(engine.state.value.volume / 2)
        runCurrent()
    }

    private fun TestScope.playerOpens(id: String) {
        player.runCurrent()
        runCurrent()
        assertEquals(id to false, controller.nowPlaying.value?.let { it.item.itemId to it.loading })
    }

    private fun withHandoff(block: suspend TestScope.() -> Unit) = runTest {
        val handoff = launch { Handoff(library.deviceSync, library.watchTogether, library.prefs, library.clock, controller, peers, MutableStateFlow(0L)).run { } }
        runCurrent()
        block()
        handoff.cancel()
        playerScope.cancel()
    }

    private fun TestScope.assertPlayCatchesUp() {
        now += MINUTE
        controller.togglePlay()
        runCurrent()
        assertEquals(AT + MINUTE, engine.state.value.positionMillis)
    }

    @Test fun anItemThePlayerHasNotOpenedYetIsNotOneTheUserClosed() = withHandoff {
        peerPlays("e1", playing = true)
        engineStirs()
        playerOpens("e1")
        assertPlayCatchesUp()
    }

    @Test fun theItemBeforeItIsNotOneTheUserChose() = withHandoff {
        peerPlays("e1", playing = false)
        playerOpens("e1")
        peerPlays("e2", playing = true)
        engineStirs()
        playerOpens("e2")
        assertPlayCatchesUp()
    }

    @Test fun anItemPlayedInsteadBeforeItOpensIsThisDevicesOwn() = withHandoff {
        library.prefs.set(SyncOnPref, true)
        peerPlays("e1", playing = true)
        launch { controller.play(episode("mine")) }
        runCurrent()
        playerOpens("mine")
        assertEquals("mine", library.prefs.prefValue(HandoffPref)?.item?.itemId)
    }
}
