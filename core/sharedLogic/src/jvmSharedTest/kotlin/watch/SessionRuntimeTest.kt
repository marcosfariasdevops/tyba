package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import app.cash.turbine.test
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionRuntimeTest {
    @Test
    fun joinReceivesFullStateAndGuestPlaybackCommandsReachEveryone() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        assertEquals(SessionState(0, "host", participants = listOf(Participant("host", "Host", Readiness.Ready))), host.state.value)
        assertIs<Outcome.Applied>(host.command(Command.Open(watchItem, 125)))
        val first = guest(network.join("first"))
        runCurrent()
        assertEquals(host.state.value, first.state.value)
        assertEquals(watchItem, first.state.value?.item)
        assertEquals(Readiness.Loading, first.state.value?.participants?.last()?.readiness)

        val second = guest(network.join("second"))
        runCurrent()
        val joined = host.state.value
        assertEquals(joined, first.state.value)
        assertEquals(joined, second.state.value)

        first.command(Command.Play)
        assertFalse(assertNotNull(first.state.value).playing)
        runCurrent()
        // why: everyone is still loading the item, so the play is held
        val playing = joined.copy(playing = true, stalled = true, revision = joined.revision + 1)
        assertEquals(playing, host.state.value)
        assertEquals(playing, first.state.value)
        assertEquals(playing, second.state.value)

        advanceTimeBy(80)
        second.command(Command.Seek(450))
        runCurrent()
        val sought = playing.copy(positionMillis = 450, atMillis = 80, revision = playing.revision + 1)
        assertEquals(sought, host.state.value)
        assertEquals(sought, first.state.value)
        assertEquals(sought, second.state.value)
    }

    @Test
    fun hostOnlyRejectionReachesOnlyTheSenderWithoutAStateChange() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        host.command(Command.Open(watchItem))
        host.command(Command.SetHostOnly(true))
        val first = guest(network.join("first"))
        val second = guest(network.join("second"))
        runCurrent()
        val before = host.state.value

        second.rejections.test {
            first.rejections.test {
                first.command(Command.Seek(450))
                assertEquals(RejectReason.HOST_ONLY, awaitItem())
                assertEquals(before, host.state.value)
                assertEquals(before, first.state.value)
                assertEquals(before, second.state.value)
            }
            expectNoEvents()
        }
    }

    @Test
    fun simultaneousCommandsConvergeInHostOrder() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        host.command(Command.Open(watchItem))
        val first = guest(network.join("first"))
        val second = guest(network.join("second"))
        runCurrent()
        val before = host.state.value

        launch { first.command(Command.Seek(400)) }
        launch { second.command(Command.Seek(700)) }
        runCurrent()

        val after = before.copy(positionMillis = 700, revision = before.revision + 2)
        assertEquals(after, host.state.value)
        assertEquals(after, first.state.value)
        assertEquals(after, second.state.value)
    }

    @Test
    fun transferOrdersCommandsOnTheCreatingDeviceAndKeepsGuestsConnected() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope, toHostMillis = 40)
        val creator = host(network)
        creator.command(Command.Open(watchItem))
        creator.command(Command.SetHostOnly(true))
        val first = guest(network.join("first"))
        val second = guest(network.join("second"))
        runCurrent()
        val revision = creator.state.value.revision

        // why: the authenticated guest's seek was sent before transfer but is still in flight
        first.command(Command.Seek(450))
        assertEquals(revision, creator.state.value.revision)
        assertIs<Outcome.Applied>(creator.command(Command.TransferHost("first")))
        assertEquals(Outcome.Rejected(RejectReason.HOST_ONLY), creator.command(Command.Seek(700)))
        advanceTimeBy(41)
        runCurrent()

        val updated = creator.state.value
        assertEquals("first", updated.hostId)
        assertEquals("host", updated.creatorId)
        assertEquals(revision + 2, updated.revision)
        assertEquals(450L, updated.positionMillis)
        assertEquals(updated, first.state.value)
        assertEquals(updated, second.state.value)

        network.leave("first")
        runCurrent()
        assertEquals("host", creator.state.value.hostId)
        assertEquals(creator.state.value, second.state.value)
    }

    @Test
    fun aControlRequestUsesTheSendingConnectionAndTheNewHostCanTransferBack() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val creator = host(network)
        val first = guest(network.join("first"))
        val second = guest(network.join("second"))
        runCurrent()

        second.command(Command.RequestControl)
        runCurrent()
        assertEquals(setOf("second"), first.state.value?.controlRequests)

        val transfer = Command.ResolveControlRequest("second", ControlRequestResolution.TRANSFER_HOST)
        first.rejections.test {
            first.command(transfer)
            assertEquals(RejectReason.NOT_HOST, awaitItem())
        }
        assertIs<Outcome.Applied>(creator.command(transfer))
        runCurrent()
        assertEquals("second", first.state.value?.hostId)
        assertEquals(emptySet(), creator.state.value.controlRequests)

        second.command(Command.TransferHost("host"))
        runCurrent()
        assertEquals("host", first.state.value?.hostId)
        assertEquals(creator.state.value, second.state.value)
    }

    @Test
    fun theDelegatedHostCanRemoveAnotherGuestButCannotRemoveTheCreator() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val creator = host(network)
        val first = guest(network.join("first"))
        val secondLink = network.join("second")
        val second = guest(secondLink)
        runCurrent()
        creator.command(Command.TransferHost("first"))
        runCurrent()
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), creator.command(Command.RemoveGuest("second")))
        first.rejections.test {
            first.command(Command.RemoveGuest("host"))
            assertEquals(RejectReason.INVALID, awaitItem())
        }

        first.command(Command.RemoveGuest("second"))
        runCurrent()
        assertTrue(secondLink.failSends)
        assertEquals(listOf("host", "first"), creator.state.value.participants.map { it.id })
        assertEquals(creator.state.value, first.state.value)
        assertEquals("first", second.state.value?.hostId)
    }

    @Test
    fun readinessAndDepartureReachEveryone() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        host.command(Command.Open(watchItem))
        val first = guest(network.join("first"))
        val second = guest(network.join("second"))
        runCurrent()
        val before = host.state.value

        host.ready(Readiness.Ready)
        first.ready(Readiness.Buffering)
        second.ready(Readiness.Failed(LoadFailure.REGION_BLOCKED))
        runCurrent()
        val reported = host.state.value
        assertEquals(before.revision + 3, reported.revision)
        assertEquals(
            listOf(Readiness.Ready, Readiness.Buffering, Readiness.Failed(LoadFailure.REGION_BLOCKED)),
            reported.participants.map { it.readiness },
        )
        assertEquals(reported, first.state.value)
        assertEquals(reported, second.state.value)

        network.leave("first")
        runCurrent()
        val after = reported.copy(revision = reported.revision + 1, participants = reported.participants.filterNot { it.id == "first" })
        assertEquals(after, host.state.value)
        assertEquals(after, second.state.value)
    }

    @Test
    fun guestIgnoresStaleAndEqualRevisions() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        val guest = guest(network.join("guest"))
        runCurrent()
        val current = host.state.value
        listOf(current.revision - 1, current.revision).forEach { revision ->
            network.host.send("guest", SessionMessage.State(current.copy(revision = revision, hostOnly = true)).toFrame())
        }
        runCurrent()
        assertEquals(current, guest.state.value)
    }

    @Test
    fun pingBurstSynchronizesGuestsWithPositiveAndNegativeClockSkew() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope, toHostMillis = 40, toGuestMillis = 40)
        host(network)
        val aheadLink = network.join("ahead")
        val behindLink = network.join("behind")
        val ahead = SessionGuest(aheadLink, { currentTime + 10_000 }, backgroundScope)
        val behind = SessionGuest(behindLink, { currentTime - 10_000 }, backgroundScope)
        assertNull(ahead.sessionNow())
        assertNull(behind.sessionNow())

        advanceTimeBy(881)
        assertEquals(5, aheadLink.sendAttempts)
        assertEquals(5, behindLink.sendAttempts)
        assertTrue(abs(assertNotNull(ahead.sessionNow()) - currentTime) <= 5)
        assertTrue(abs(assertNotNull(behind.sessionNow()) - currentTime) <= 5)
    }

    @Test
    fun periodicPingsStopWhenFramesComplete() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        host(network)
        val link = network.join("guest")
        SessionGuest(link, { currentTime }, backgroundScope, pingBurst = 2, burstGapMillis = 10, pingEveryMillis = 50)

        advanceTimeBy(61)
        assertEquals(3, link.sendAttempts)
        network.leave("guest")
        advanceTimeBy(100)
        assertEquals(3, link.sendAttempts)
    }

    @Test
    fun failedGuestSendEndsTheRuntimeQuietly() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        val link = network.join("guest")
        val guest = SessionGuest(link, { currentTime }, backgroundScope, pingEveryMillis = 50)
        runCurrent()
        val before = guest.state.value
        link.failSends = true

        guest.command(Command.Play)
        val attempts = link.sendAttempts
        host.command(Command.Open(watchItem))
        advanceTimeBy(1_000)
        guest.ready(Readiness.Ready)
        assertEquals(attempts, link.sendAttempts)
        assertEquals(before, guest.state.value)
    }

    @Test
    fun hostCanStartWithoutWaitingAfterAGuestPausesUnderThePauseMode() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        host.command(Command.Open(watchItem))
        val guest = guest(network.join("guest"))
        runCurrent()
        host.ready(Readiness.Ready)
        guest.ready(Readiness.Ready)
        runCurrent()
        host.command(Command.SetPauseMakesGuestNotReady(true))
        guest.command(Command.Play)
        runCurrent()
        assertTrue(host.state.value.playing)
        assertFalse(host.state.value.stalled)
        assertEquals(WATCH_COUNTDOWN_MILLIS, host.state.value.countdownEndsAtMillis)

        advanceTimeBy(1_000)
        guest.command(Command.Pause)
        runCurrent()
        val waiting = host.state.value
        assertTrue(waiting.playing)
        assertTrue(waiting.stalled)
        assertEquals(Readiness.Paused, waiting.participants.first { it.id == "guest" }.readiness)
        assertEquals(waiting, guest.state.value)

        host.command(Command.StartNow)
        runCurrent()
        val started = host.state.value
        assertTrue(started.playing)
        assertFalse(started.stalled)
        assertEquals(setOf("guest"), started.bypassed)
        assertEquals(Readiness.Paused, started.participants.first { it.id == "guest" }.readiness)
        assertEquals(started, guest.state.value)
        assertEquals(1_000L + WATCH_COUNTDOWN_MILLIS, started.countdownEndsAtMillis)

        guest.command(Command.Play)
        runCurrent()
        val resumed = host.state.value
        assertEquals(Readiness.Ready, resumed.participants.first { it.id == "guest" }.readiness)
        assertEquals(emptySet(), resumed.bypassed)
        assertEquals(resumed, guest.state.value)
    }

    @Test
    fun guestLiveReachUpdatesTheParticipantForEveryone() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        host.command(Command.Open(watchItem))
        val guest = guest(network.join("guest"))
        runCurrent()

        guest.liveReachable(false)
        runCurrent()
        val limited = host.state.value
        assertTrue(limited.participants.first { it.id == "guest" }.liveLimited)
        assertEquals(limited, guest.state.value)

        guest.liveReachable(true)
        runCurrent()
        val reachable = host.state.value
        assertFalse(reachable.participants.first { it.id == "guest" }.liveLimited)
        assertEquals(reachable, guest.state.value)
    }

    @Test
    fun queueCommandsAndProbesReachEveryParticipant() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        host.command(Command.Open(watchItem))
        val guest = guest(network.join("guest"))
        runCurrent()
        val next = watchItem.copy(itemId = "next")
        host.command(Command.AddToQueue(next))
        runCurrent()
        assertEquals(listOf("movie", "next"), host.state.value.queue.map { it.item.itemId })
        assertEquals(host.state.value, guest.state.value)

        guest.probe(1L, LoadFailure.NOT_FOUND)
        host.probe(1L, null)
        runCurrent()
        val probed = host.state.value.queue.first { it.id == 1L }
        assertEquals(LoadFailure.NOT_FOUND, probed.availability["guest"])
        assertTrue(probed.availability.containsKey("host"))
        assertEquals(host.state.value, guest.state.value)

        guest.command(Command.SuggestToQueue(watchItem.copy(itemId = "suggested")))
        runCurrent()
        val suggestion = host.state.value.suggestions.single()
        assertEquals("guest", suggestion.suggestedBy)
        val queueBefore = host.state.value.queue
        host.command(Command.ResolveSuggestion(suggestion.id, accept = true))
        host.command(Command.SetRepeat(SessionRepeat.QUEUE))
        host.command(Command.SetAutoplay(false))
        runCurrent()
        val updated = host.state.value
        assertTrue(updated.queue.any { it.id == suggestion.id && it.item.itemId == "suggested" && it.addedBy == "guest" })
        assertEquals(queueBefore.size + 1, updated.queue.size)
        assertEquals(SessionRepeat.QUEUE, updated.repeat)
        assertFalse(updated.autoplay)
        assertEquals(updated, guest.state.value)
    }

    @Test
    fun endedHostDoesNotApplyLocalCommands() = runTest {
        val network = InMemoryWatchNetwork(backgroundScope)
        val host = host(network)
        runCurrent()
        network.end()
        runCurrent()
        val before = host.state.value
        assertFailsWith<CancellationException> { host.command(Command.Open(watchItem)) }
        assertEquals(before, host.state.value)
    }

    private fun TestScope.host(network: InMemoryWatchNetwork): SessionHost = SessionHost(network.host, "Host", { currentTime }, backgroundScope)

    private fun TestScope.guest(link: GuestLink): SessionGuest = SessionGuest(link, { currentTime }, backgroundScope, pingBurst = 0)
}
