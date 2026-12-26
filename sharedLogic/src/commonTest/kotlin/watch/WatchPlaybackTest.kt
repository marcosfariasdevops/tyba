package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AutoplayPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.RepositoryNavigation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.playerParts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchPlaybackTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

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

    @Test fun partLoopLiveAndSleepControlsAreIgnoredDuringASession() = runTest {
        val f = fixture()
        follow(f)
        f.controller.playPart(0)
        f.controller.setLoop(true)
        f.controller.setLoopStart(1_000)
        f.controller.setLoopEnd(2_000)
        f.controller.goLive()
        f.controller.perform(PlayerCommand.SleepIn(10))
        f.controller.perform(PlayerCommand.SleepAtEnd)
        f.controller.perform(PlayerCommand.SleepExtend(5))
        runCurrent()

        assertFalse(f.controller.loop.value)
        assertEquals(AbLoop(), f.controller.abLoop.value)
        assertEquals(SleepState.Off, f.controller.sleepTimer.state.value)
        assertFalse(f.engine.state.value.atLiveEdge)
        assertTrue(f.engine.seeks.isEmpty())
        assertEquals(1, f.engine.loaded.size)
        assertTrue(f.session.commands.isEmpty())
    }

    @Test fun settingPlayStateSendsCommandsWithoutChangingTheEngine() = runTest {
        val f = fixture()
        follow(f)
        val paused = f.engine.state.value
        f.controller.setPlaying(true)
        assertEquals(paused, f.engine.state.value)
        runCurrent()
        assertEquals(listOf<Command>(Command.Play), f.session.commands)

        f.session.state.update { it?.copy(playing = true) }
        runCurrent()
        val playing = f.engine.state.value
        assertTrue(playing.playing)
        f.controller.setPlaying(false)
        assertEquals(playing, f.engine.state.value)
        runCurrent()
        assertEquals(listOf<Command>(Command.Play, Command.Pause), f.session.commands)
    }

    @Test fun temporarySpeedSendsACommandAndSpeedStepsUseTheSessionRate() = runTest {
        val f = fixture()
        f.session.clockAvailable = false
        follow(f)
        f.session.state.update { it?.copy(speed = 1.5) }
        runCurrent()
        assertEquals(1f, f.engine.state.value.speed)

        f.controller.setTemporarySpeed(2f)
        f.controller.stepSpeed(up = true)
        runCurrent()

        assertEquals(listOf<Command>(Command.Speed(2.0), Command.Speed(1.75)), f.session.commands)
        assertEquals(1f, f.engine.state.value.speed)
    }

    @Test fun frameSteppingRequiresBothTheSessionAndTheEngineToBePaused() = runTest {
        val f = fixture()
        follow(f)
        f.session.state.update { it?.copy(playing = true, stalled = true) }
        runCurrent()
        assertFalse(f.engine.state.value.playing)
        f.controller.frameStep(forward = true)
        assertTrue(f.engine.frameSteps.isEmpty())

        f.session.state.update { it?.copy(playing = false, stalled = false) }
        runCurrent()
        f.controller.frameStep(forward = false)
        assertEquals(listOf(false), f.engine.frameSteps)
    }

    @Test fun guestsCannotAdvanceTheQueueFromControlsOrEngineEvents() = runTest {
        val f = fixture()
        f.library.queueRepository.enqueue(track.copy(itemId = "next"))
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

    @Test fun onlyGuestsWithItemChangePermissionCanProposeAnItemFromTheLibrary() = runTest {
        val f = fixture()
        follow(f)
        val next = track.copy(itemId = "next")
        val guest = Participant(f.session.selfId, "Guest", Readiness.Ready)
        f.session.state.update { it?.copy(participants = listOf(guest)) }
        f.controller.prepare(next, 500)
        runCurrent()
        assertTrue(f.session.commands.isEmpty())

        val withPermission = guest.copy(guestPermissions = GuestPermissions(changeItem = true))
        f.session.state.update { it?.copy(participants = listOf(withPermission)) }
        f.controller.prepare(next, 500)
        runCurrent()
        assertEquals<List<Command>>(listOf(Command.Open(next.toWire(), 500)), f.session.commands)
        assertEquals(1, f.engine.loaded.size)
    }

    @Test fun permittedReaderItemsOpenWithTheirReaderPositionThroughTheSession() = runTest {
        val f = fixture(host = true)
        follow(f)
        val comic = track.copy(itemId = "comic", type = ContentType.COMIC)
        val book = track.copy(itemId = "book", type = ContentType.BOOK)
        f.controller.open(comic, 4)
        f.controller.open(book, 250)
        runCurrent()
        assertEquals<List<Command>>(
            listOf(Command.Open(comic.toWire(), reader = ReaderPosition(4, 0), autoplay = true), Command.Open(book.toWire(), positionMillis = 250, autoplay = true)),
            f.session.commands,
        )
        assertEquals(1, f.engine.loaded.size)
    }

    @Test fun permittedPlaybackItemOpenForwardsAutoplayThroughTheSession() = runTest {
        val f = fixture(host = true)
        follow(f)
        val video = track.copy(itemId = "video", type = ContentType.VIDEO)
        f.controller.open(video, 1_200)
        runCurrent()

        assertEquals(listOf<Command>(Command.Open(video.toWire(), 1_200, autoplay = true)), f.session.commands)
        assertEquals(1, f.engine.loaded.size)
    }

    @Test fun openingAPodcastDuringASessionSendsNoCommandAndLoadsNothing() = runTest {
        val f = fixture(host = true)
        follow(f)
        f.controller.open(track.copy(itemId = "podcast", type = ContentType.PODCAST))
        runCurrent()

        assertTrue(f.session.commands.isEmpty())
        assertEquals(1, f.engine.loaded.size)
    }

    @Test fun hostPreviousProposesThePreviousSharedQueueEntry() = runTest {
        val f = fixture(host = true)
        val previous = track.copy(itemId = "previous")
        follow(f)
        f.session.state.update {
            it?.copy(
                queue = listOf(SessionQueueEntry(1, previous.toWire(), "host"), SessionQueueEntry(2, track.toWire(), "host")),
                currentQueueId = 2,
                nextQueueId = 3,
            )
        }
        runCurrent()

        f.controller.previous()
        runCurrent()

        assertEquals(listOf<Command>(Command.PlayEntry(1, autoplay = true)), f.session.commands)
        assertEquals(1, f.engine.loaded.size)
        assertTrue(f.engine.seeks.isEmpty())
    }

    @Test fun hostEndOfItemProposesTheNextSharedQueueEntryWithoutTouchingThePersonalQueue() = runTest {
        val f = fixture(host = true)
        val next = track.copy(itemId = "video", type = ContentType.VIDEO)
        f.library.queueRepository.enqueue(next)
        follow(f, playing = true)
        f.session.state.update {
            it?.copy(
                queue = listOf(SessionQueueEntry(1, track.toWire(), "host"), SessionQueueEntry(2, next.toWire(), "host")),
                currentQueueId = 1,
                nextQueueId = 3,
                autoplay = true,
            )
        }
        val personalBefore = f.library.queueRepository.queue().first()
        runCurrent()
        f.engine.finish()
        runCurrent()

        assertEquals(listOf<Command>(Command.PlayEntry(2, autoplay = true)), f.session.commands)
        assertEquals(personalBefore, f.library.queueRepository.queue().first())
        assertEquals(1, f.engine.loaded.size)
    }

    @Test fun endingAStaleItemIsIgnoredAndEndingTheSessionItemDoesNotLoop() = runTest {
        val f = fixture(host = true)
        f.active.value = null
        f.controller.setLoop(true)
        assertTrue(f.controller.loop.value)
        val next = track.copy(itemId = "next")
        f.active.value = f.session
        follow(f)
        assertFalse(f.controller.loop.value)

        // why: a reader item leaves the old media loaded when the engine reports its end
        val comic = track.copy(itemId = "comic", type = ContentType.COMIC)
        f.session.state.update { it?.copy(item = comic.toWire()) }
        runCurrent()
        f.engine.events.emit(EngineEvent.Ended)
        runCurrent()
        assertTrue(f.session.commands.isEmpty())
        assertEquals(1, f.engine.loaded.size)
        assertTrue(f.engine.seeks.isEmpty())

        follow(f, playing = true)
        f.session.state.update {
            it?.copy(
                queue = listOf(SessionQueueEntry(1, track.toWire(), "host"), SessionQueueEntry(2, next.toWire(), "host")),
                currentQueueId = 1,
                nextQueueId = 3,
                autoplay = true,
            )
        }
        runCurrent()
        f.engine.finish()
        runCurrent()
        assertEquals(listOf<Command>(Command.PlayEntry(2, autoplay = true)), f.session.commands)
        assertEquals(1, f.engine.loaded.size)
        assertTrue(f.engine.seeks.isEmpty())
    }

    @Test fun hostEndRepeatsItemWrapsQueueOrStopsWhenAutoplayIsOff() = runTest {
        val first = track
        val second = track.copy(itemId = "second")
        suspend fun endWith(repeat: SessionRepeat, current: Long, autoplay: Boolean): List<Command> {
            val f = fixture(host = true)
            follow(f, playing = true)
            f.session.state.update {
                it?.copy(
                    queue = listOf(SessionQueueEntry(1, first.toWire(), "host"), SessionQueueEntry(2, second.toWire(), "host")),
                    currentQueueId = current,
                    nextQueueId = 3,
                    repeat = repeat,
                    autoplay = autoplay,
                )
            }
            runCurrent()
            f.engine.finish()
            runCurrent()
            return f.session.commands.toList()
        }
        assertEquals(listOf<Command>(Command.PlayEntry(1, autoplay = true)), endWith(SessionRepeat.ITEM, current = 1, autoplay = false))
        assertEquals(listOf<Command>(Command.PlayEntry(1, autoplay = true)), endWith(SessionRepeat.QUEUE, current = 2, autoplay = true))
        assertTrue(endWith(SessionRepeat.OFF, current = 1, autoplay = false).isEmpty())
    }

    @Test fun theSessionsAutoplayRulesAndNotTheDevicesOwn() = runTest {
        val next = track.copy(itemId = "next")
        suspend fun endWith(own: Boolean, shared: Boolean): List<Command> {
            val f = fixture(host = true)
            f.library.prefs.set(AutoplayPref, own)
            f.library.queueRepository.enqueue(next)
            follow(f, playing = true)
            f.session.state.update {
                it?.copy(
                    queue = listOf(SessionQueueEntry(1, track.toWire(), "host"), SessionQueueEntry(2, next.toWire(), "host")),
                    currentQueueId = 1,
                    nextQueueId = 3,
                    autoplay = shared,
                )
            }
            runCurrent()
            f.engine.finish()
            runCurrent()
            assertEquals(1, f.engine.loaded.size, "the personal queue stays out of the session")
            return f.session.commands.toList()
        }
        assertEquals(listOf<Command>(Command.PlayEntry(2, autoplay = true)), endWith(own = false, shared = true))
        assertTrue(endWith(own = true, shared = false).isEmpty())
    }

    @Test fun hostNextAndPreviousWrapOnlyWithQueueRepeat() = runTest {
        val first = track
        val second = track.copy(itemId = "second")
        suspend fun navigate(forward: Boolean, current: Long, repeat: SessionRepeat): List<Command> {
            val f = fixture(host = true)
            follow(f)
            f.session.state.update {
                it?.copy(
                    queue = listOf(SessionQueueEntry(1, first.toWire(), "host"), SessionQueueEntry(2, second.toWire(), "host")),
                    currentQueueId = current,
                    nextQueueId = 3,
                    repeat = repeat,
                )
            }
            runCurrent()
            if (forward) f.controller.next() else f.controller.previous()
            runCurrent()
            return f.session.commands.toList()
        }
        assertEquals(listOf<Command>(Command.PlayEntry(1, autoplay = true)), navigate(forward = true, current = 2, repeat = SessionRepeat.QUEUE))
        assertEquals(listOf<Command>(Command.PlayEntry(2, autoplay = true)), navigate(forward = false, current = 1, repeat = SessionRepeat.QUEUE))
        assertTrue(navigate(forward = true, current = 2, repeat = SessionRepeat.OFF).isEmpty())
        assertTrue(navigate(forward = false, current = 1, repeat = SessionRepeat.OFF).isEmpty())
    }

    @Test fun aGuestWithUnknownLocalLiveEdgeDoesNotReportLimited() = runTest {
        val f = fixture()
        follow(f, playing = true)
        f.engine.state.update { it.copy(live = true, durationMillis = null, positionMillis = 10_000) }
        f.session.state.update { it?.copy(playing = true, live = true, atMillis = 0, liveEdgeDistanceMillis = 1_000) }
        runCurrent()

        assertTrue(f.session.liveReports.isEmpty())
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

    @Test fun sharedCountdownHoldsPlaybackUntilItsEndOnTheSessionClock() = runTest {
        val f = fixture()
        follow(f, playing = true)
        assertTrue(f.engine.state.value.playing)
        val start = 10_000L
        f.session.state.update { it?.copy(playing = true, countdownEndsAtMillis = 3_000, atMillis = 3_000, positionMillis = start) }
        runCurrent()
        assertFalse(f.engine.state.value.playing)

        advanceTimeBy(2_999)
        runCurrent()
        assertFalse(f.engine.state.value.playing)
        advanceTimeBy(1)
        runCurrent()
        assertTrue(f.engine.state.value.playing)
    }

    @Test fun aGuestPausedInThePauseModeStaysLocallyPausedAndTogglePlayResumesIt() = runTest {
        val f = fixture()
        follow(f, playing = true)
        assertTrue(f.engine.state.value.playing)
        val state = f.session.state.value!!
        f.session.state.value = state.copy(
            playing = true,
            positionMillis = 10_500,
            atMillis = 0,
            countdownEndsAtMillis = 2_000,
            participants = listOf(
                Participant("host", "Host", Readiness.Ready),
                Participant(f.session.selfId, "Guest", Readiness.Paused),
            ),
        )
        runCurrent()
        assertFalse(f.engine.state.value.playing)
        val reports = f.session.reports

        f.controller.togglePlay()
        runCurrent()
        assertEquals(Command.Play, f.session.commands.last())
        assertEquals(reports, f.session.reports)
    }

    @Test fun hostAnnouncesItsLiveDistanceAndWindowEvenWhenItSitsBehindTheEdge() = runTest {
        val f = fixture(host = true)
        follow(f)
        f.engine.state.update { it.copy(live = true, durationMillis = 20_000, seekableStartMillis = 0, positionMillis = 18_500, atLiveEdge = true) }
        runCurrent()
        assertTrue(f.session.commands.contains(Command.SetLive(1_500, 20_000)))
        assertTrue(f.engine.seeks.isEmpty())
    }

    @Test fun aHostWithoutAnEngineLiveEdgeDoesNotEnterLiveMode() = runTest {
        val f = fixture(host = true)
        follow(f)
        f.engine.state.update { it.copy(live = true, durationMillis = null, seekableStartMillis = 0, positionMillis = 18_500) }
        runCurrent()
        assertTrue(f.session.commands.none { it is Command.SetLive })
    }

    @Test fun aGuestWithALiveEdgeButNoEngineLiveFlagStillSyncs() = runTest {
        val f = fixture()
        follow(f, playing = true)
        f.engine.state.update { it.copy(live = false, durationMillis = 20_000, seekableStartMillis = 0, positionMillis = 10_000) }
        f.session.state.update {
            it?.copy(playing = true, live = true, atMillis = 0, liveEdgeDistanceMillis = 1_000, liveWindowMillis = 20_000)
        }
        runCurrent()

        assertEquals(listOf(true), f.session.liveReports)
        assertEquals(listOf(19_000L), f.engine.seeks)
    }

    @Test fun aGuestCorrectsTowardTheHostLiveEdgeDistance() = runTest {
        val f = fixture()
        follow(f, playing = true)
        f.engine.state.update { it.copy(live = true, durationMillis = 20_000, seekableStartMillis = 0, positionMillis = 10_000) }
        f.session.state.update {
            it?.copy(playing = true, live = true, atMillis = 0, liveEdgeDistanceMillis = 1_000, liveWindowMillis = 20_000)
        }
        runCurrent()

        assertEquals(listOf(true), f.session.liveReports)
        assertEquals(listOf(19_000L), f.engine.seeks)
        assertEquals(19_000L, f.engine.state.value.positionMillis)
    }

    @Test fun aGuestWhoseStreamCannotReachTheLiveDistanceReportsItAndClampsBestEffort() = runTest {
        val f = fixture()
        follow(f, playing = true)
        f.engine.state.update { it.copy(live = true, durationMillis = 20_000, seekableStartMillis = 15_000, positionMillis = 10_000) }
        f.session.state.update {
            it?.copy(playing = true, live = true, atMillis = 0, liveEdgeDistanceMillis = 8_000, liveWindowMillis = 30_000)
        }
        runCurrent()

        assertEquals(listOf(false), f.session.liveReports)
        assertEquals(15_000L, f.engine.state.value.positionMillis)
        assertEquals(listOf(15_000L), f.engine.seeks)
    }

    @Test fun aGuestWithALocalLiveEdgeFollowsAbsolutePositionWhenTheHostDidNotAnnounceLive() = runTest {
        val f = fixture()
        follow(f, playing = true)
        f.engine.state.update { it.copy(live = true, durationMillis = 20_000, seekableStartMillis = 0, positionMillis = 10_000) }
        f.session.state.update { it?.copy(playing = true, positionMillis = 12_000, atMillis = 0, live = false) }
        runCurrent()

        assertEquals(listOf(12_000L), f.engine.seeks)
        assertTrue(f.session.liveReports.isEmpty())
    }

    @Test fun liveSeekAndGoLiveSendDistanceCommands() = runTest {
        val f = fixture()
        follow(f, playing = true)
        f.engine.state.update { it.copy(live = true, durationMillis = 20_000, seekableStartMillis = 0, positionMillis = 19_000) }
        f.session.state.update {
            it?.copy(playing = true, live = true, atMillis = 0, liveEdgeDistanceMillis = 1_000, liveWindowMillis = 20_000)
        }
        runCurrent()

        f.controller.goLive()
        f.controller.seekTo(17_500)
        runCurrent()
        assertEquals(listOf<Command>(Command.SeekLive(0), Command.SeekLive(2_500)), f.session.commands)
        assertTrue(f.engine.seeks.isEmpty())
    }

    @Test fun missingExtensionReportsFailureForTheRequestedItem() = runTest {
        val f = fixture()
        follow(f)
        f.session.state.update { it?.copy(item = track.copy(source = "missing").toWire()) }
        settleUntil { f.session.reports.lastOrNull() is Readiness.Failed }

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
        assertFalse(f.engine.state.value.playing)
        f.controller.togglePlay()
        f.controller.seekTo(5_000)
        f.controller.setSpeed(1.5f)
        runCurrent()

        assertTrue(f.engine.state.value.playing)
        assertEquals(listOf(5_000L), f.engine.seeks)
        assertEquals(1.5f, f.engine.state.value.speed)
        assertTrue(f.session.commands.isEmpty())
    }

    private fun TestScope.fixture(autoStart: Boolean = true, host: Boolean = false): Fixture {
        val clock = { testScheduler.currentTime }
        val library = testGraph(clock = clock)
        val engine = FakeEngine(autoStart = autoStart)
        val session = FakeSessionControl(if (host) "host" else "guest", clock)
        val active = MutableStateFlow<SessionControl?>(session)
        val controller = PlayerController(
            playerParts(library),
            engine,
            backgroundScope,
            { "en" },
            library.cacheDir,
            RepositoryNavigation(library.queueRepository, library.seriesRepository),
            watchSessions = active,
            watchDispatcher = StandardTestDispatcher(testScheduler),
        )
        return Fixture(library, controller, engine, session, active)
    }

    // why: the load runs off the test scheduler, so runCurrent can return before its result lands; wait for it instead of reading early
    private suspend fun TestScope.settleUntil(done: () -> Boolean) {
        threads.run {
            withTimeout(10_000) {
                while (true) {
                    testScheduler.runCurrent()
                    if (done()) break
                    delay(5)
                }
            }
        }
    }

    private fun TestScope.follow(f: Fixture, playing: Boolean = false) {
        f.session.state.value = SessionState(1, "host", item = track.toWire(), playing = playing, positionMillis = 10_000)
        runCurrent()
    }

    private class Fixture(
        val library: TestGraph,
        val controller: PlayerController,
        val engine: FakeEngine,
        val session: FakeSessionControl,
        val active: MutableStateFlow<SessionControl?>,
    )

    private companion object {
        val track = PlayItem(RSS_SOURCE, "track", ContentType.MUSIC, "Track", "https://example.org/track.mp3")
    }
}
