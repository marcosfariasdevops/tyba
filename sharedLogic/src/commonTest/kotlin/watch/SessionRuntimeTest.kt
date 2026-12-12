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
