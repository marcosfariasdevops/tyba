package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enqueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.LibraryNavigation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchPlaybackTest {
    @Test fun playerActionsSendCommandsWithoutChangingTheEngine() = runTest {
        val f = fixture()
        follow(f)
        val before = f.engine.state.value
        f.controller.perform(PlayerAction.TogglePlay)
        f.controller.perform(PlayerAction.SeekBy(1_000))
        f.controller.perform(PlayerCommand.SetSpeed(1.5f))
        runCurrent()

        assertEquals(listOf(Command.Play, Command.Seek(11_000), Command.Speed(1.5)), f.session.commands)
        assertEquals(before, f.engine.state.value)
        assertTrue(f.engine.seeks.isEmpty())
    }

    @Test fun guestsCannotAdvanceTheQueueFromControlsOrEngineEvents() = runTest {
        val f = fixture()
        f.library.enqueue(track.copy(itemId = "next"))
        follow(f)
        f.controller.next()
        f.controller.previous()
        f.engine.events.emit(EngineEvent.NextRequested)
        f.engine.events.emit(EngineEvent.PreviousRequested)
        runCurrent()

        assertTrue(f.session.commands.isEmpty())
        assertEquals(1, f.engine.loaded.size)
        assertTrue(f.engine.seeks.isEmpty())
    }

    @Test fun stateOpensMusicAtTheAnchorAndReportsLoadingThenReady() = runTest {
        val f = fixture(autoStart = false)
        follow(f)
        assertEquals(10_000L, f.engine.loaded.single().startMillis)
        assertFalse(f.engine.state.value.playing)
        assertEquals(listOf<Readiness>(Readiness.Loading), f.session.reports)

        f.engine.state.update { it.copy(prepared = true) }
        runCurrent()
        assertEquals(listOf(Readiness.Loading, Readiness.Ready), f.session.reports)
        assertFalse(f.engine.state.value.playing)
    }

    @Test fun aStallPausesAndSeeksOnlyOnceToTheHeldPosition() = runTest {
        val f = fixture()
        follow(f, playing = true)
        assertTrue(f.engine.state.value.playing)
        f.session.state.update { it?.copy(stalled = true, positionMillis = 12_000) }
        runCurrent()
        assertFalse(f.engine.state.value.playing)
        assertEquals(listOf(12_000L), f.engine.seeks)

        f.engine.state.update { it.copy(positionMillis = 11_000) }
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(listOf(12_000L), f.engine.seeks)

        f.controller.togglePlay()
        runCurrent()
        assertEquals(listOf<Command>(Command.Pause), f.session.commands)
    }

    @Test fun playingTicksKeepSpeedForSmallDriftNudgeMediumDriftAndSeekLargeDrift() = runTest {
        val f = fixture()
        follow(f, playing = true)
        advanceTimeBy(500)
        f.engine.state.update { it.copy(positionMillis = 10_600) }
        runCurrent()
        assertEquals(1f, f.engine.state.value.speed)

        advanceTimeBy(500)
        f.engine.state.update { it.copy(positionMillis = 12_000) }
        runCurrent()
        assertEquals(0.95f, f.engine.state.value.speed)
        assertTrue(f.engine.seeks.isEmpty())

        advanceTimeBy(500)
        f.engine.state.update { it.copy(positionMillis = 8_500) }
        runCurrent()
        assertEquals(1f, f.engine.state.value.speed)
        assertEquals(listOf(11_500L), f.engine.seeks)
    }

    @Test fun bufferingAndRecoveryAreReportedOnlyWhenReadinessChanges() = runTest {
        val f = fixture()
        follow(f, playing = true)
        f.engine.state.update { it.copy(buffering = true) }
        runCurrent()
        advanceTimeBy(500)
        runCurrent()
        f.engine.state.update { it.copy(buffering = false) }
        runCurrent()

        assertEquals(listOf(Readiness.Loading, Readiness.Ready, Readiness.Buffering, Readiness.Ready), f.session.reports)
    }

    @Test fun hostOpenWaitsForTheAuthoritativeItem() = runTest {
        val f = fixture(host = true)
        follow(f)
        val next = track.copy(itemId = "next")
        f.controller.prepare(next, 500)
        runCurrent()
        assertEquals(listOf<Command>(Command.Open(next.toWire(), 500)), f.session.commands)
        assertEquals(1, f.engine.loaded.size)

        f.session.state.update { it?.copy(item = next.toWire(), positionMillis = 500) }
        runCurrent()
        assertEquals(next.itemId, f.controller.nowPlaying.value?.item?.itemId)
        assertEquals(500L, f.engine.loaded.last().startMillis)
    }

    @Test fun hostEndOfItemProposesTheNextQueuedVideo() = runTest {
        val f = fixture(host = true)
        val next = track.copy(itemId = "video", type = ContentType.VIDEO)
        f.library.enqueue(next)
        follow(f, playing = true)
        f.engine.finish()
        runCurrent()

        assertEquals(listOf<Command>(Command.Open(next.toWire(), 0)), f.session.commands)
        assertEquals(1, f.engine.loaded.size)
    }

    @Test fun openingBeforeTheGuestClockSampleWaitsToApplyPlayState() = runTest {
        val f = fixture()
        f.session.clockAvailable = false
        follow(f, playing = true)
        assertEquals(1, f.engine.loaded.size)
        assertFalse(f.engine.state.value.playing)
        assertTrue(f.engine.seeks.isEmpty())

        f.session.clockAvailable = true
        advanceTimeBy(500)
        runCurrent()
        assertTrue(f.engine.state.value.playing)
    }

    @Test fun missingExtensionReportsFailureForTheRequestedItem() = runTest {
        val f = fixture()
        follow(f)
        f.session.state.update { it?.copy(item = track.copy(source = "missing").toWire()) }
        runCurrent()

        assertEquals(
            listOf(Readiness.Loading, Readiness.Ready, Readiness.Loading, Readiness.Failed(LoadFailure.EXTENSION_MISSING)),
            f.session.reports,
        )
        assertEquals(1, f.engine.loaded.size)
    }

    @Test fun leavingRestoresDirectControl() = runTest {
        val f = fixture()
        follow(f)
        f.session.state.update { it?.copy(speed = 2.0) }
        runCurrent()
        assertEquals(2f, f.engine.state.value.speed)
        f.active.value = null
        runCurrent()
        assertEquals(1f, f.engine.state.value.speed)
        f.controller.togglePlay()
        f.controller.seekTo(5_000)
        f.controller.setSpeed(1.5f)

        assertTrue(f.engine.state.value.playing)
        assertEquals(listOf(5_000L), f.engine.seeks)
        assertEquals(1.5f, f.engine.state.value.speed)
        assertTrue(f.session.commands.isEmpty())
    }

    private fun TestScope.fixture(autoStart: Boolean = true, host: Boolean = false): Fixture {
        val clock = { testScheduler.currentTime }
        val library = testLibrary(clock = clock)
        val engine = FakeEngine(autoStart = autoStart)
        val session = FakeSessionControl(if (host) "host" else "guest", clock)
        val active = MutableStateFlow<SessionControl?>(session)
        val controller = PlayerController(
            library,
            engine,
            backgroundScope,
            { "en" },
            library.cacheDir,
            LibraryNavigation(library),
            watchSessions = active,
            watchDispatcher = StandardTestDispatcher(testScheduler),
        )
        return Fixture(library, controller, engine, session, active)
    }

    private fun TestScope.follow(f: Fixture, playing: Boolean = false) {
        f.session.state.value = SessionState(1, "host", item = track.toWire(), playing = playing, positionMillis = 10_000)
        runCurrent()
    }

    private class Fixture(
        val library: Library,
        val controller: PlayerController,
        val engine: FakeEngine,
        val session: FakeSessionControl,
        val active: MutableStateFlow<SessionControl?>,
    )

    private companion object {
        val track = PlayItem(RSS_SOURCE, "track", ContentType.MUSIC, "Track", "https://example.org/track.mp3")
    }
}
