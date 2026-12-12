package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal val watchItem = WireItem("source", "movie", ContentType.VIDEO, "Movie", "https://example.org/movie", durationSeconds = 10)

class SessionStateTest {
    private val host = Participant("host", "Host", Readiness.Ready)
    private val guest = Participant("guest", "Guest", Readiness.Buffering)
    private val empty = SessionState(revision = 7, hostId = host.id, participants = listOf(host, guest))
    private val opened = empty.copy(item = watchItem, positionMillis = 1_000, atMillis = 100)
    private val controls = listOf(
        Command.Play,
        Command.Pause,
        Command.Seek(150),
        Command.Speed(1.5),
        Command.Page(ReaderPosition(1, 4)),
    )

    @Test
    fun membershipIsRequiredAndOnlyHostCanOpenOrSetPolicy() {
        val hostCommands = listOf(Command.Open(watchItem), Command.SetHostOnly(true))
        (controls + hostCommands).forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.NOT_PARTICIPANT), opened.apply("unknown", command, 300))
        }
        hostCommands.forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), opened.copy(hostOnly = true).apply(guest.id, command, 300))
        }
        assertEquals(opened.copy(hostOnly = true, revision = 8), applied(opened, Command.SetHostOnly(true)))
    }

    @Test
    fun controlsRequirePermissionAndAnOpenItem() {
        controls.forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.HOST_ONLY), opened.copy(hostOnly = true).apply(guest.id, command, 300))
            assertEquals(Outcome.Rejected(RejectReason.NO_ITEM), empty.apply(host.id, command, 300))
        }
        val locked = opened.copy(hostOnly = true)
        assertEquals(locked.copy(playing = true, atMillis = 300, revision = 8), applied(locked, Command.Play))
    }

    @Test
    fun controlsRejectInvalidValues() {
        val invalid = listOf(
            Command.Seek(-1),
            Command.Speed(0.24),
            Command.Speed(4.01),
            Command.Speed(Double.NaN),
            Command.Speed(Double.POSITIVE_INFINITY),
            Command.Page(ReaderPosition(-1, 0)),
            Command.Page(ReaderPosition(0, -1)),
            Command.Open(watchItem, positionMillis = -1),
            Command.Open(watchItem, reader = ReaderPosition(0, -1)),
        )
        invalid.forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.INVALID), opened.apply(host.id, command, 300))
        }
    }

    @Test
    fun openKeepsSpeedAndResetsPlaybackAndReadiness() {
        val previous = opened.copy(
            playing = true,
            speed = 1.5,
            participants = listOf(host, guest.copy(readiness = Readiness.Failed(LoadFailure.NOT_FOUND))),
        )
        val item = watchItem.copy(itemId = "comic", type = ContentType.COMIC)
        val page = ReaderPosition(2, 5)
        val next = applied(previous, Command.Open(item, 200, page))
        assertEquals(
            previous.copy(
                revision = 8,
                item = item,
                playing = false,
                positionMillis = 200,
                atMillis = 300,
                reader = page,
                participants = previous.participants.map { it.copy(readiness = Readiness.Loading) },
            ),
            next,
        )
        assertEquals(next.participants, next.waitingFor)
    }

    @Test
    fun playbackControlsRebaseAndIncrementEvenWhenAlreadyPlayingOrPaused() {
        val playing = opened.copy(playing = true)
        val rebased = playing.copy(revision = 8, positionMillis = 1_200, atMillis = 300)
        val reader = ReaderPosition(3, 9)
        assertEquals(rebased, applied(playing, Command.Play))
        assertEquals(rebased.copy(playing = false), applied(playing, Command.Pause))
        assertEquals(opened.copy(revision = 8, atMillis = 300), applied(opened, Command.Pause))
        assertEquals(rebased.copy(speed = 1.5), applied(playing, Command.Speed(1.5)))
        assertEquals(rebased.copy(reader = reader), applied(playing, Command.Page(reader)))
        assertEquals(rebased.copy(positionMillis = 500), applied(playing, Command.Seek(500)))
        assertEquals(rebased.copy(positionMillis = 10_000), applied(playing, Command.Seek(20_000)))
        val unknownDuration = opened.copy(item = watchItem.copy(durationSeconds = null))
        assertEquals(20_000L, applied(unknownDuration, Command.Seek(20_000)).positionMillis)
        assertEquals(0.25, applied(playing, Command.Speed(0.25)).speed)
        assertEquals(4.0, applied(playing, Command.Speed(4.0)).speed)
    }

    @Test
    fun participantUpdatesBumpRevisionAndOnlyActiveUnreadyParticipantsHoldTheWait() {
        val peer = WatchPeer("another", "Another")
        val ready = empty.joined(peer, now = 400)
        assertEquals(empty.copy(revision = 8, participants = listOf(host, guest, Participant(peer.id, peer.name, Readiness.Ready))), ready)
        val joined = opened.joined(peer, now = 400)
        assertEquals(opened.copy(revision = 8, participants = listOf(host, guest, Participant(peer.id, peer.name, Readiness.Loading))), joined)
        val failed = joined.report(guest.id, Readiness.Failed(LoadFailure.REGION_BLOCKED))
        assertEquals(9L, failed.revision)
        assertEquals(
            listOf(host, guest.copy(readiness = Readiness.Failed(LoadFailure.REGION_BLOCKED)), joined.participants.last()),
            failed.participants,
        )
        assertEquals(listOf(joined.participants.last()), failed.waitingFor)
        assertEquals(failed, failed.report(guest.id, Readiness.Failed(LoadFailure.REGION_BLOCKED)))
        assertEquals(failed, failed.report("unknown", Readiness.Ready))
        assertEquals(listOf(guest, joined.participants.last()), joined.waitingFor)
        val replacement = failed.joined(peer.copy(name = "Renamed"), now = 500)
        assertEquals(
            failed.copy(revision = 10, participants = failed.participants.dropLast(1) + Participant(peer.id, "Renamed", Readiness.Loading)),
            replacement,
        )
        assertEquals(replacement.copy(revision = 11, participants = replacement.participants.dropLast(1)), replacement.left(peer.id))
        assertEquals(replacement, replacement.left(host.id))
        assertEquals(replacement, replacement.left("unknown"))
        assertEquals(replacement, replacement.report("unknown", Readiness.Ready))
    }

    @Test
    fun positionUsesSessionTimeAndSpeedOnlyWhilePlaying() {
        assertEquals(1_200L, opened.copy(playing = true).positionAt(300))
        assertEquals(1_300L, opened.copy(playing = true, speed = 1.5).positionAt(300))
        assertEquals(1_000L, opened.positionAt(300))
        assertEquals(1_000L, opened.copy(speed = 1.5).positionAt(300))
        assertEquals(0L, opened.copy(playing = true, speed = 1.5).positionAt(-1_000))
    }

    @Test
    fun appliedCommandsAdvanceRevisionExactlyOnceAndRejectedCommandsKeepIt() = runTest {
        checkAll(props(), Arb.long(0L..1_000_000L), Arb.long(-100L..20_000L)) { revision, target ->
            val state = opened.copy(revision = revision)
            when (val result = state.apply(guest.id, Command.Seek(target), 300)) {
                is Outcome.Applied -> {
                    assertTrue(target >= 0)
                    assertEquals(revision + 1, result.state.revision)
                }

                is Outcome.Rejected -> {
                    assertTrue(target < 0)
                    assertEquals(revision, state.revision)
                }
            }
        }
    }

    @Test
    fun playingPositionIsNonNegativeAndMonotonic() = runTest {
        checkAll(props(), Arb.long(0L..20_000L), Arb.long(), Arb.long()) { position, first, second ->
            val state = opened.copy(playing = true, positionMillis = position, speed = 1.5)
            val before = state.positionAt(minOf(first, second))
            val after = state.positionAt(maxOf(first, second))
            assertTrue(before >= 0)
            assertTrue(after >= before)
        }
    }

    private fun applied(state: SessionState, command: Command): SessionState =
        assertIs<Outcome.Applied>(state.apply(host.id, command, 300)).state
}
