package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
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
    fun membershipIsRequiredAndTheHostOnlyPresetRestrictsGuests() {
        val hostCommands = listOf(Command.Open(watchItem), Command.SetHostOnly(true))
        (controls + hostCommands).forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.NOT_PARTICIPANT), opened.apply("unknown", command, 300))
        }
        val locked = opened.copy(hostOnly = true)
        assertEquals(Outcome.Rejected(RejectReason.HOST_ONLY), locked.apply(guest.id, Command.Open(watchItem), 300))
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), locked.apply(guest.id, Command.SetHostOnly(true), 300))
        assertEquals(opened.copy(hostOnly = true, revision = 8), applied(opened, Command.SetHostOnly(true)))
    }

    @Test
    fun controlsRequirePermissionAndAnOpenItem() {
        controls.forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.HOST_ONLY), opened.copy(hostOnly = true).apply(guest.id, command, 300))
            assertEquals(Outcome.Rejected(RejectReason.NO_ITEM), empty.apply(host.id, command, 300))
        }
        val locked = opened.copy(hostOnly = true)
        // why: the buffering guest holds the play at the anchored position
        assertEquals(locked.copy(playing = true, stalled = true, atMillis = 300, revision = 8), applied(locked, Command.Play))
    }

    @Test
    fun guestPermissionsForPlaybackAndItemChangesAreIndependent() {
        val item = watchItem.copy(itemId = "next")
        val playback = GuestPermissions(playback = true)
        val changeItem = GuestPermissions(changeItem = true)
        val locked = applied(opened, Command.SetHostOnly(true))
        val canPlay = applied(locked, Command.SetGuestPermissions(guest.id, playback))
        assertIs<Outcome.Applied>(canPlay.apply(guest.id, Command.Seek(450), 300))
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), canPlay.apply(guest.id, Command.Open(item), 300))

        val canOpen = applied(canPlay, Command.SetGuestPermissions(guest.id, changeItem))
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), canOpen.apply(guest.id, Command.Seek(450), 300))
        assertEquals(item, assertIs<Outcome.Applied>(canOpen.apply(guest.id, Command.Open(item), 300)).state.item)
        assertEquals(
            Outcome.Rejected(RejectReason.NOT_HOST),
            canOpen.apply(guest.id, Command.SetGuestPermissions(host.id, playback), 300),
        )
        val reset = applied(canOpen, Command.SetHostOnly(true))
        assertEquals(Outcome.Rejected(RejectReason.HOST_ONLY), reset.apply(guest.id, Command.Open(item), 300))
    }

    @Test
    fun aGuestNeedsItemChangePermissionToTurnIntoAnotherChapter() {
        val series = EntryRef("series", "Series")
        val first = watchItem.copy(itemId = "chapter-1", entry = series)
        val second = first.copy(itemId = "chapter-2")
        val reading = opened.copy(item = first)
        val next = Command.Page(ReaderPosition(0, 0), second)
        val readInPlace = Command.Page(ReaderPosition(0, 10), first)
        assertIs<Outcome.Applied>(reading.apply(guest.id, readInPlace, 300))
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), reading.apply(guest.id, next, 300))
        val canChangeItem = applied(reading, Command.SetGuestPermissions(guest.id, GuestPermissions(changeItem = true)))
        assertEquals(second, assertIs<Outcome.Applied>(canChangeItem.apply(guest.id, next, 300)).state.item)
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), canChangeItem.apply(guest.id, readInPlace, 300))
    }

    @Test
    fun aGuestCannotChangePermissionsOrTransferTheHost() {
        val other = WatchPeer("other", "Other")
        val withOther = opened.joined(other, 300)
        val commands = listOf(
            Command.SetGuestPermissions(guest.id, GuestPermissions(playback = true, changeItem = true)),
            Command.SetGuestPermissions(other.id, GuestPermissions(playback = true)),
            Command.TransferHost(guest.id),
            Command.TransferHost(other.id),
        )
        commands.forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), withOther.apply(guest.id, command, 300), command.toString())
        }
    }

    @Test
    fun transferringHostKeepsPlaybackAndGuestPermissionsAndMovesAuthority() {
        val other = WatchPeer("other", "Other")
        val withOther = opened.joined(other, 300)
        val configured = applied(withOther, Command.SetGuestPermissions(other.id, GuestPermissions(addToQueue = true)))
        val transferred = applied(configured, Command.TransferHost(guest.id))

        assertEquals(guest.id, transferred.hostId)
        assertEquals(host.id, transferred.creatorId)
        assertEquals(configured.positionMillis, transferred.positionMillis)
        assertEquals(configured.participants, transferred.participants)
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), transferred.apply(host.id, Command.SetHostOnly(true), 300))
        assertIs<Outcome.Applied>(transferred.apply(guest.id, Command.SetHostOnly(true), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), transferred.apply(guest.id, Command.TransferHost("unknown"), 300))

        val departed = transferred.left(guest.id, 400)
        assertEquals(host.id, departed.hostId)
        assertEquals(listOf(host.id, other.id), departed.participants.map { it.id })
        assertEquals(transferred, transferred.left(host.id, 400))
    }

    @Test
    fun aHostCanGrantOnlyPlaybackOrDeclineAControlRequest() {
        val locked = applied(opened, Command.SetHostOnly(true))
        assertTrue(locked.isHostOnlyPreset)
        val grantedQueue = applied(locked, Command.SetGuestPermissions(guest.id, GuestPermissions(addToQueue = true)))
        assertFalse(grantedQueue.isHostOnlyPreset)
        val requested = assertIs<Outcome.Applied>(grantedQueue.apply(guest.id, Command.RequestControl, 300)).state
        assertEquals(setOf(guest.id), requested.controlRequests)
        assertEquals(Outcome.Rejected(RejectReason.INVALID), requested.apply(guest.id, Command.RequestControl, 300))

        val grant = Command.ResolveControlRequest(guest.id, ControlRequestResolution.GRANT_PLAYBACK)
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), requested.apply(guest.id, grant, 300))
        val approved = applied(requested, grant)
        assertEquals(emptySet(), approved.controlRequests)
        assertEquals(host.id, approved.hostId)
        assertEquals(GuestPermissions(playback = true, addToQueue = true), approved.guestPermissions(guest.id))
        assertFalse(approved.canChangeItem(guest.id))
        assertTrue(approved.canChangeItem(host.id))
        assertFalse(approved.canChangeItem("unknown"))
        assertIs<Outcome.Applied>(approved.apply(guest.id, Command.Seek(500), 300))
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), approved.apply(guest.id, Command.Open(watchItem), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), approved.apply(host.id, grant, 300))

        val declined = applied(requested, Command.ResolveControlRequest(guest.id, ControlRequestResolution.DENY))
        assertEquals(emptySet(), declined.controlRequests)
        assertEquals(requested.participants, declined.participants)
    }

    @Test
    fun aRequestEndsWhenItsGuestLeavesOrBecomesHost() {
        val requested = assertIs<Outcome.Applied>(opened.apply(guest.id, Command.RequestControl, 300)).state
        val transfer = Command.ResolveControlRequest(guest.id, ControlRequestResolution.TRANSFER_HOST)
        val approved = applied(requested, transfer)
        assertEquals(guest.id, approved.hostId)
        assertEquals(emptySet(), approved.controlRequests)
        assertEquals(approved.controlRequests, applied(requested, Command.TransferHost(guest.id)).controlRequests)
        assertEquals(Outcome.Rejected(RejectReason.INVALID), approved.apply(guest.id, Command.RequestControl, 300))

        val departed = requested.left(guest.id, 400)
        assertEquals(emptySet(), departed.controlRequests)
        assertEquals(Outcome.Rejected(RejectReason.INVALID), departed.apply(host.id, transfer, 400))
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
                queue = previous.queue + SessionQueueEntry(id = 1, item = item, addedBy = host.id),
                currentQueueId = 1,
                nextQueueId = 2,
            ),
            next,
        )
        assertEquals(next.participants, next.waitingFor)
    }

    @Test
    fun playbackControlsRebaseAndIncrementEvenWhenAlreadyPlayingOrPaused() {
        val playing = opened.copy(playing = true, participants = listOf(host, guest.copy(readiness = Readiness.Ready)))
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
        val failed = joined.report(guest.id, Readiness.Failed(LoadFailure.REGION_BLOCKED), now = 400)
        assertEquals(9L, failed.revision)
        assertEquals(
            listOf(host, guest.copy(readiness = Readiness.Failed(LoadFailure.REGION_BLOCKED)), joined.participants.last()),
            failed.participants,
        )
        assertEquals(listOf(joined.participants.last()), failed.waitingFor)
        assertEquals(failed, failed.report(guest.id, Readiness.Failed(LoadFailure.REGION_BLOCKED), now = 400))
        assertEquals(failed, failed.report("unknown", Readiness.Ready, now = 400))
        assertEquals(listOf(guest, joined.participants.last()), joined.waitingFor)
        val replacement = failed.joined(peer.copy(name = "Renamed"), now = 500)
        assertEquals(
            failed.copy(revision = 10, participants = failed.participants.dropLast(1) + Participant(peer.id, "Renamed", Readiness.Loading)),
            replacement,
        )
        assertEquals(replacement.copy(revision = 11, participants = replacement.participants.dropLast(1)), replacement.left(peer.id, now = 500))
        assertEquals(replacement, replacement.left(host.id, now = 500))
        assertEquals(replacement, replacement.left("unknown", now = 500))
        assertEquals(replacement, replacement.report("unknown", Readiness.Ready, now = 500))
    }

    @Test
    fun playbackHoldsWhileSomeoneIsNotReadyAndResumesAfterTheSharedCountdown() {
        val playing = opened.copy(playing = true, participants = listOf(host, guest.copy(readiness = Readiness.Ready)))
        val held = playing.report(guest.id, Readiness.Buffering, now = 300)
        assertTrue(held.stalled)
        assertNull(held.countdownEndsAtMillis)
        assertEquals(1_200L, held.positionAt(300))
        assertEquals(1_200L, held.positionAt(5_000))
        val resumed = held.report(guest.id, Readiness.Ready, now = 5_000)
        assertFalse(resumed.stalled)
        assertEquals(8_000L, resumed.atMillis)
        assertEquals(8_000L, resumed.countdownEndsAtMillis)
        assertEquals(1_200L, resumed.positionAt(5_000))
        assertEquals(1_200L, resumed.positionAt(5_100))
        assertEquals(1_200L, resumed.positionAt(7_999))
        assertEquals(1_200L, resumed.positionAt(8_000))
        assertEquals(1_201L, resumed.positionAt(8_001))
        assertFalse(playing.report(guest.id, Readiness.Failed(LoadFailure.NOT_FOUND), now = 300).stalled)
        val lateJoiner = playing.joined(WatchPeer("late", "Late"), now = 300)
        assertTrue(lateJoiner.stalled)
        assertFalse(lateJoiner.left("late", now = 400).stalled)
        val loading = opened.copy(participants = listOf(host, guest.copy(readiness = Readiness.Loading)))
        val started = applied(loading, Command.Play)
        assertTrue(started.playing)
        assertTrue(started.stalled)
        assertEquals(1_000L, started.positionAt(9_000))
    }

    @Test
    fun startingAndResumingCountDownThreeTwoOneOnTheSharedClock() {
        val ready = opened.copy(participants = listOf(host, guest.copy(readiness = Readiness.Ready)))
        val countdown = applied(ready, Command.Play)
        assertTrue(countdown.playing)
        assertFalse(countdown.stalled)
        assertEquals(3_300L, countdown.countdownEndsAtMillis)
        assertEquals(3_300L, countdown.atMillis)
        assertEquals(3, countdown.countdownNumber(300))
        assertEquals(3, countdown.countdownNumber(301))
        assertEquals(2, countdown.countdownNumber(1_300))
        assertEquals(1, countdown.countdownNumber(2_300))
        assertNull(countdown.countdownNumber(3_300))
        assertEquals(1_000L, countdown.positionAt(300))
        assertEquals(1_000L, countdown.positionAt(3_299))
        assertEquals(1_000L, countdown.positionAt(3_300))
        assertEquals(1_001L, countdown.positionAt(3_301))
        assertTrue(countdown.isPlayingAt(3_300))
        assertFalse(countdown.isPlayingAt(3_299))

        val paused = assertIs<Outcome.Applied>(countdown.apply(guest.id, Command.Pause, 1_300)).state
        assertFalse(paused.playing)
        assertNull(paused.countdownEndsAtMillis)
        assertEquals(1_000L, paused.positionAt(5_000))

        val resumed = assertIs<Outcome.Applied>(paused.copy(participants = paused.participants.map { it.copy(guestPermissions = GuestPermissions(playback = true)) }).apply(guest.id, Command.Play, 5_000)).state
        assertEquals(8_000L, resumed.countdownEndsAtMillis)
        assertEquals(1_000L, resumed.positionAt(7_999))
        assertEquals(1_000L, resumed.positionAt(8_000))
        assertEquals(1_001L, resumed.positionAt(8_001))
    }

    @Test
    fun hostCanStartWithoutWaitingAndLateParticipantsCatchUp() {
        val waiting = opened.copy(
            positionMillis = 1_000,
            atMillis = 100,
            playing = true,
            participants = listOf(host, guest.copy(readiness = Readiness.Buffering)),
        )
        val held = applied(waiting, Command.Play)
        assertTrue(held.stalled)
        assertNull(held.countdownEndsAtMillis)

        val started = applied(held, Command.StartNow)
        assertTrue(started.playing)
        assertFalse(started.stalled)
        assertEquals(setOf(guest.id), started.bypassed)
        assertEquals(3_300L, started.countdownEndsAtMillis)
        assertEquals(listOf(guest.id), started.waitingFor.map { it.id })
        assertTrue(started.holdingFor.isEmpty())
        assertEquals(1_200L, started.positionAt(3_299))
        assertEquals(1_200L, started.positionAt(3_300))
        assertEquals(1_300L, started.positionAt(3_400))

        val caughtUp = started.report(guest.id, Readiness.Ready, now = 3_500)
        assertFalse(caughtUp.stalled)
        assertEquals(emptySet(), caughtUp.bypassed)
        assertEquals(1_400L, caughtUp.positionAt(3_500))
        assertEquals(1_401L, caughtUp.positionAt(3_501))
    }

    @Test
    fun guestPauseMarksOnlyThatGuestNotReadyWhenTheHostEnabledIt() {
        val readyGuest = guest.copy(readiness = Readiness.Ready, guestPermissions = GuestPermissions(playback = true))
        val playing = opened.copy(playing = true, participants = listOf(host, readyGuest))
        val mode = applied(playing, Command.SetPauseMakesGuestNotReady(true))
        assertTrue(mode.pauseMakesGuestNotReady)

        val paused = assertIs<Outcome.Applied>(mode.apply(guest.id, Command.Pause, 300)).state
        assertTrue(paused.playing)
        assertTrue(paused.stalled)
        assertEquals(Readiness.Paused, paused.participants.first { it.id == guest.id }.readiness)
        assertEquals(1_200L, paused.positionAt(300))
        assertEquals(listOf(guest.id), paused.holdingFor.map { it.id })

        val hostGoesOn = applied(paused, Command.StartNow)
        assertTrue(hostGoesOn.playing)
        assertFalse(hostGoesOn.stalled)
        assertEquals(Readiness.Paused, hostGoesOn.participants.first { it.id == guest.id }.readiness)
        assertEquals(setOf(guest.id), hostGoesOn.bypassed)
        val repeatedPause = assertIs<Outcome.Applied>(hostGoesOn.apply(guest.id, Command.Pause, 300)).state
        assertEquals(hostGoesOn.copy(revision = hostGoesOn.revision + 1), repeatedPause)
        assertEquals(setOf(guest.id), repeatedPause.bypassed)
        assertEquals(hostGoesOn.countdownEndsAtMillis, repeatedPause.countdownEndsAtMillis)

        val resumed = assertIs<Outcome.Applied>(hostGoesOn.apply(guest.id, Command.Play, 3_400)).state
        assertEquals(Readiness.Ready, resumed.participants.first { it.id == guest.id }.readiness)
        assertFalse(resumed.stalled)
        assertEquals(emptySet(), resumed.bypassed)
        assertEquals(1_300L, resumed.positionAt(3_400))

        val resumedByGuest = assertIs<Outcome.Applied>(paused.apply(guest.id, Command.Play, 1_300)).state
        assertFalse(resumedByGuest.stalled)
        assertEquals(4_300L, resumedByGuest.countdownEndsAtMillis)
        assertEquals(1_200L, resumedByGuest.positionAt(4_299))
        assertEquals(1_201L, resumedByGuest.positionAt(4_301))

        val modeOff = applied(mode, Command.SetPauseMakesGuestNotReady(false))
        val groupPaused = assertIs<Outcome.Applied>(modeOff.apply(guest.id, Command.Pause, 300)).state
        assertFalse(groupPaused.playing)
        assertFalse(groupPaused.stalled)
        assertEquals(Readiness.Ready, groupPaused.participants.first { it.id == guest.id }.readiness)
    }

    @Test
    fun aPausedGuestWithoutPlaybackPermissionMarksOnlyThemselvesReadyWhenTheGroupIsPaused() {
        val readyGuest = guest.copy(readiness = Readiness.Ready, guestPermissions = GuestPermissions(playback = true))
        val playing = opened.copy(playing = true, participants = listOf(host, readyGuest))
        val mode = applied(playing, Command.SetPauseMakesGuestNotReady(true))
        val guestPaused = assertIs<Outcome.Applied>(mode.apply(guest.id, Command.Pause, 300)).state
        val noPermission = guestPaused.copy(
            playing = false,
            stalled = false,
            participants = guestPaused.participants.map {
                if (it.id == guest.id) it.copy(guestPermissions = GuestPermissions(playback = false)) else it
            },
        )
        val selfOnly = assertIs<Outcome.Applied>(noPermission.apply(guest.id, Command.Play, 400)).state
        assertFalse(selfOnly.playing)
        assertEquals(Readiness.Ready, selfOnly.participants.first { it.id == guest.id }.readiness)
        val withPermission = noPermission.copy(participants = noPermission.participants.map { if (it.id == guest.id) it.copy(guestPermissions = GuestPermissions(playback = true)) else it })
        val group = assertIs<Outcome.Applied>(withPermission.apply(guest.id, Command.Play, 400)).state
        assertTrue(group.playing)
        assertFalse(group.stalled)
        assertEquals(3_400L, group.countdownEndsAtMillis)
    }

    @Test
    fun aPausedCreatorWhoReturnsAsHostIsNoLongerPaused() {
        val readyGuest = guest.copy(readiness = Readiness.Ready, guestPermissions = GuestPermissions(playback = true))
        val transferred = applied(opened.copy(participants = listOf(host, readyGuest)), Command.TransferHost(guest.id))
        val mode = assertIs<Outcome.Applied>(transferred.apply(guest.id, Command.SetPauseMakesGuestNotReady(true), 300)).state
        val creatorPaused = assertIs<Outcome.Applied>(mode.apply(host.id, Command.Pause, 300)).state
        assertEquals(Readiness.Paused, creatorPaused.participants.first { it.id == host.id }.readiness)
        val returned = creatorPaused.left(guest.id, 400)
        assertEquals(host.id, returned.hostId)
        assertEquals(Readiness.Loading, returned.participants.first { it.id == host.id }.readiness)
    }

    @Test
    fun startNowAndPauseModeAreHostOnlyAndStartNowNeedsAnItem() {
        val ready = opened.copy(participants = listOf(host, guest.copy(readiness = Readiness.Ready).copy(guestPermissions = GuestPermissions(playback = true))))
        listOf(Command.StartNow, Command.SetPauseMakesGuestNotReady(true)).forEach { command ->
            assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), ready.apply(guest.id, command, 300), command.toString())
        }
        assertEquals(Outcome.Rejected(RejectReason.NO_ITEM), empty.apply(host.id, Command.StartNow, 300))
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), empty.apply(guest.id, Command.StartNow, 300))
    }

    @Test
    fun aPageTurnMovesEveryoneToAnotherChapterOfTheSameWorkOnly() {
        val series = EntryRef("series", "Series")
        val first = watchItem.copy(itemId = "chapter-1", entry = series)
        val second = watchItem.copy(itemId = "chapter-2", entry = series)
        val reading = applied(
            opened.copy(item = first, reader = ReaderPosition(0, 30)),
            Command.SetGuestPermissions(guest.id, GuestPermissions(playback = true, changeItem = true)),
        )
        val turned = assertIs<Outcome.Applied>(reading.apply(guest.id, Command.Page(ReaderPosition(0, 0), second), 300)).state
        assertEquals(second, turned.item)
        assertEquals(ReaderPosition(0, 0), turned.reader)
        assertTrue(turned.participants.all { it.readiness == Readiness.Loading })
        val otherWork = watchItem.copy(itemId = "other", entry = EntryRef("elsewhere", "Elsewhere"))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), reading.apply(guest.id, Command.Page(ReaderPosition(0, 0), otherWork), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), reading.apply(host.id, Command.Page(ReaderPosition(0, 0), watchItem.copy(itemId = "loose")), 300))
        val locked = applied(reading, Command.SetHostOnly(true))
        assertEquals(Outcome.Rejected(RejectReason.HOST_ONLY), locked.apply(guest.id, Command.Page(ReaderPosition(0, 0), second), 300))
        val samePage = assertIs<Outcome.Applied>(reading.apply(guest.id, Command.Page(ReaderPosition(0, 31), first), 300)).state
        assertEquals(reading.participants, samePage.participants)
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

    @Test
    fun liveDistanceStaysPutWhilePlayingAndGrowsWhilePausedOrCountingDown() {
        val liveItem = watchItem.copy(type = ContentType.LIVE)
        val ready = opened.copy(playing = true, item = liveItem, atMillis = 100, positionMillis = 0, participants = listOf(host, guest.copy(readiness = Readiness.Ready)))
        val live = assertIs<Outcome.Applied>(ready.apply(host.id, Command.SetLive(1_500, 30_000), 300)).state
        assertTrue(live.live)
        assertEquals(1_500L, live.liveEdgeDistanceMillis)
        assertEquals(30_000L, live.liveWindowMillis)
        assertEquals(1_500L, live.liveDistanceAt(300))
        assertEquals(1_500L, live.liveDistanceAt(1_300))

        val paused = assertIs<Outcome.Applied>(live.apply(host.id, Command.Pause, 1_300)).state
        assertFalse(paused.playing)
        assertEquals(1_500L, paused.liveDistanceAt(1_300))
        assertEquals(2_500L, paused.liveDistanceAt(2_300))

        val resumed = assertIs<Outcome.Applied>(paused.apply(host.id, Command.Play, 2_300)).state
        assertTrue(resumed.playing)
        assertFalse(resumed.stalled)
        assertEquals(1_500L + 1_000 + WATCH_COUNTDOWN_MILLIS, resumed.liveEdgeDistanceMillis)
        assertEquals(1_500L + 1_000, resumed.liveDistanceAt(2_300))
        assertEquals(1_500L + 2_000, resumed.liveDistanceAt(3_300))
        assertEquals(1_500L + 1_000 + WATCH_COUNTDOWN_MILLIS, resumed.liveDistanceAt(5_300))
        assertEquals(1_500L + 1_000 + WATCH_COUNTDOWN_MILLIS, resumed.liveDistanceAt(6_300))
    }

    @Test
    fun seekLiveMovesEveryoneByEdgeDistanceAndClampsToTheHostWindow() {
        val liveItem = watchItem.copy(type = ContentType.LIVE)
        val playing = opened.copy(playing = true, item = liveItem, atMillis = 100, positionMillis = 0, participants = listOf(host, guest.copy(readiness = Readiness.Ready)))
        val live = assertIs<Outcome.Applied>(playing.apply(host.id, Command.SetLive(1_500, 30_000), 300)).state
        val permitted = live.copy(participants = listOf(host, guest.copy(readiness = Readiness.Ready, guestPermissions = GuestPermissions(playback = true))))
        val atLive = assertIs<Outcome.Applied>(permitted.apply(guest.id, Command.SeekLive(0), 1_300)).state
        assertEquals(0L, atLive.liveEdgeDistanceMillis)
        assertEquals(0L, atLive.liveDistanceAt(1_300))
        assertEquals(0L, atLive.liveDistanceAt(2_300))

        val clamped = assertIs<Outcome.Applied>(atLive.apply(host.id, Command.SeekLive(40_000), 1_300)).state
        assertEquals(30_000L, clamped.liveEdgeDistanceMillis)
        assertEquals(30_000L, clamped.liveDistanceAt(1_300))

        val paused = assertIs<Outcome.Applied>(atLive.apply(host.id, Command.Pause, 1_300)).state
        val seekPaused = assertIs<Outcome.Applied>(paused.apply(host.id, Command.SeekLive(4_000), 1_300)).state
        assertEquals(4_000L, seekPaused.liveDistanceAt(1_300))
        assertEquals(5_000L, seekPaused.liveDistanceAt(2_300))

        val countdown = assertIs<Outcome.Applied>(paused.apply(host.id, Command.Play, 1_300)).state
        val seekCounting = assertIs<Outcome.Applied>(countdown.apply(host.id, Command.SeekLive(2_000), 1_400)).state
        assertEquals(2_000L, seekCounting.liveDistanceAt(1_400))
        val end = seekCounting.countdownEndsAtMillis ?: error("countdown end")
        assertEquals(2_000L + (end - 1_400), seekCounting.liveDistanceAt(end))
    }

    @Test
    fun openAndChapterTurnClearLiveStateAndReachFlags() {
        val liveItem = watchItem.copy(type = ContentType.LIVE)
        val live = opened.copy(
            item = liveItem,
            live = true,
            liveEdgeDistanceMillis = 1_500,
            liveWindowMillis = 30_000,
            participants = listOf(host, guest.copy(readiness = Readiness.Ready, liveLimited = true)),
        )
        val openedBook = applied(live, Command.Open(watchItem.copy(itemId = "book", type = ContentType.BOOK)))
        assertFalse(openedBook.live)
        assertEquals(0L, openedBook.liveEdgeDistanceMillis)
        assertNull(openedBook.liveWindowMillis)
        assertTrue(openedBook.participants.none { it.liveLimited })

        val series = EntryRef("series", "Series")
        val first = watchItem.copy(itemId = "chapter-1", entry = series, type = ContentType.COMIC)
        val second = watchItem.copy(itemId = "chapter-2", entry = series, type = ContentType.COMIC)
        val reading = live.copy(item = first)
        val turned = applied(reading, Command.Page(ReaderPosition(0, 0), second))
        assertEquals(second, turned.item)
        assertFalse(turned.live)
        assertEquals(0L, turned.liveEdgeDistanceMillis)
        assertNull(turned.liveWindowMillis)
        assertTrue(turned.participants.none { it.liveLimited })
    }

    @Test
    fun liveCommandsCheckRolePermissionsAndValues() {
        val liveItem = watchItem.copy(type = ContentType.LIVE)
        val live = opened.copy(item = liveItem, live = true, playing = true, liveWindowMillis = 30_000)
        val locked = live.copy(hostOnly = true)
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), live.apply(guest.id, Command.SetLive(0, 10_000), 300))
        assertEquals(Outcome.Rejected(RejectReason.NO_ITEM), empty.apply(host.id, Command.SetLive(0, 10_000), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), live.apply(host.id, Command.SetLive(-1, 10_000), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), live.apply(host.id, Command.SetLive(0, -1), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), live.apply(host.id, Command.SeekLive(-1), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), opened.apply(host.id, Command.SeekLive(0), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), live.apply(host.id, Command.Seek(500), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), live.apply(host.id, Command.Speed(1.5), 300))
        assertEquals(Outcome.Rejected(RejectReason.HOST_ONLY), locked.apply(guest.id, Command.SeekLive(0), 300))
        val noPlayback = live.copy(participants = listOf(host, guest.copy(guestPermissions = GuestPermissions(playback = false))))
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), noPlayback.apply(guest.id, Command.SeekLive(0), 300))

        val limited = live.withLiveReach(guest.id, false)
        assertTrue(limited.participants.first { it.id == guest.id }.liveLimited)
        assertEquals(live.revision + 1, limited.revision)
        assertEquals(limited, limited.withLiveReach(guest.id, false))
        assertFalse(limited.withLiveReach(guest.id, true).participants.first { it.id == guest.id }.liveLimited)
    }

    @Test
    fun sharedQueueAddsDirectlyWithPermissionAndResolvesSuggestions() {
        val ready = opened.copy(participants = listOf(host, guest.copy(readiness = Readiness.Ready)))
        val next = watchItem.copy(itemId = "next")
        val suggestedItem = watchItem.copy(itemId = "suggested")
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), ready.apply(guest.id, Command.AddToQueue(next), 300))
        val hostAdded = applied(ready, Command.AddToQueue(next))
        assertEquals(listOf(next), hostAdded.queue.map { it.item })
        assertEquals(listOf(host.id), hostAdded.queue.map { it.addedBy })
        assertEquals(2L, hostAdded.nextQueueId)
        assertEquals(Outcome.Rejected(RejectReason.INVALID), hostAdded.apply(host.id, Command.AddToQueue(next), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), hostAdded.apply(host.id, Command.AddToQueue(watchItem.copy(type = ContentType.PODCAST)), 300))

        val suggested = assertIs<Outcome.Applied>(ready.apply(guest.id, Command.SuggestToQueue(suggestedItem), 300)).state
        assertEquals(listOf(suggestedItem), suggested.suggestions.map { it.item })
        assertEquals(listOf(guest.id), suggested.suggestions.map { it.suggestedBy })
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), suggested.apply(guest.id, Command.ResolveSuggestion(1, accept = true), 300))
        val accepted = applied(suggested, Command.ResolveSuggestion(1, accept = true))
        assertEquals(emptyList(), accepted.suggestions)
        assertEquals(listOf(SessionQueueEntry(1, suggestedItem, guest.id)), accepted.queue)
        val rejected = applied(suggested, Command.ResolveSuggestion(1, accept = false))
        assertEquals(emptyList(), rejected.suggestions)
        assertEquals(emptyList(), rejected.queue)
        assertEquals(Outcome.Rejected(RejectReason.INVALID), accepted.apply(host.id, Command.ResolveSuggestion(1, accept = true), 300))

        val granted = applied(ready, Command.SetGuestPermissions(guest.id, GuestPermissions(addToQueue = true)))
        val guestAdded = assertIs<Outcome.Applied>(granted.apply(guest.id, Command.AddToQueue(next), 300)).state
        assertEquals(listOf(guest.id), guestAdded.queue.map { it.addedBy })
    }

    @Test
    fun hostReordersRemovesAndSetsRepeatAndAutoplay() {
        val item = watchItem
        val queue = listOf(
            SessionQueueEntry(1, item.copy(itemId = "one"), host.id),
            SessionQueueEntry(2, item.copy(itemId = "two"), host.id),
            SessionQueueEntry(3, item.copy(itemId = "three"), host.id),
        )
        val base = opened.copy(queue = queue, currentQueueId = 2, nextQueueId = 4, participants = listOf(host, guest))
        val reordered = applied(base, Command.SetQueueOrder(listOf(3, 1, 2)))
        assertEquals(listOf(3L, 1L, 2L), reordered.queue.map { it.id })
        assertEquals(2L, reordered.currentQueueId)
        assertEquals(listOf(1L, 3L, 2L), queue.movedQueueOrder(3, -1))
        assertEquals(listOf(2L, 1L, 3L), queue.movedQueueOrder(1, 1))
        assertNull(queue.movedQueueOrder(3, 1))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), base.apply(host.id, Command.SetQueueOrder(listOf(1, 2)), 300))
        assertEquals(Outcome.Rejected(RejectReason.INVALID), base.apply(host.id, Command.SetQueueOrder(listOf(1, 2, 2)), 300))
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), base.apply(guest.id, Command.SetQueueOrder(listOf(2, 1, 3)), 300))

        assertEquals(Outcome.Rejected(RejectReason.INVALID), base.apply(host.id, Command.RemoveQueueEntry(2), 300))
        val removed = applied(base, Command.RemoveQueueEntry(1))
        assertEquals(listOf(2L, 3L), removed.queue.map { it.id })
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), base.apply(guest.id, Command.RemoveQueueEntry(1), 300))

        val repeated = applied(base, Command.SetRepeat(SessionRepeat.QUEUE))
        assertEquals(SessionRepeat.QUEUE, repeated.repeat)
        assertFalse(applied(base, Command.SetAutoplay(false)).autoplay)
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), base.apply(guest.id, Command.SetRepeat(SessionRepeat.ITEM), 300))
        assertEquals(Outcome.Rejected(RejectReason.NOT_HOST), base.apply(guest.id, Command.SetAutoplay(false), 300))
    }

    @Test
    fun playingAQueueEntryOpensMixedMediaAndAutoplayWaitsForReadiness() {
        val comic = watchItem.copy(itemId = "comic", type = ContentType.COMIC)
        val book = watchItem.copy(itemId = "book", type = ContentType.BOOK)
        val queue = listOf(SessionQueueEntry(1, comic, host.id), SessionQueueEntry(2, book, host.id))
        val base = opened.copy(queue = queue, currentQueueId = 1, nextQueueId = 3, participants = listOf(host, guest.copy(readiness = Readiness.Ready)))
        val played = applied(base, Command.PlayEntry(2, autoplay = true))
        assertEquals(book, played.item)
        assertEquals(2L, played.currentQueueId)
        assertTrue(played.playing)
        assertTrue(played.stalled)
        assertNull(played.reader)
        assertEquals(0L, played.positionMillis)
        assertEquals(Readiness.Loading, played.participants.first { it.id == guest.id }.readiness)
        assertFalse(applied(base, Command.PlayEntry(2, autoplay = false)).playing)
        assertEquals(Outcome.Rejected(RejectReason.INVALID), base.apply(host.id, Command.PlayEntry(9), 300))
        assertEquals(Outcome.Rejected(RejectReason.PERMISSION_DENIED), base.apply(guest.id, Command.PlayEntry(2), 300))
        val canChange = applied(base, Command.SetGuestPermissions(guest.id, GuestPermissions(changeItem = true)))
        assertEquals(book, assertIs<Outcome.Applied>(canChange.apply(guest.id, Command.PlayEntry(2), 300)).state.item)
        val auto = assertIs<Outcome.Applied>(base.apply(host.id, Command.Open(book, autoplay = true), 300)).state
        assertEquals(listOf(1L, 2L), auto.queue.map { it.id })
        assertEquals(2L, auto.currentQueueId)
        assertTrue(auto.playing)
        assertTrue(auto.stalled)
    }

    @Test
    fun probeAvailabilityBelongsToQueueEntriesAndSuggestions() {
        val state = opened.copy(
            queue = listOf(SessionQueueEntry(1, watchItem, host.id)),
            suggestions = listOf(QueueSuggestion(2, watchItem.copy(itemId = "next"), guest.id)),
        )
        val failed = state.withAvailability(guest.id, 1, LoadFailure.NOT_FOUND)
        assertEquals(LoadFailure.NOT_FOUND, failed.queue.single().availability[guest.id])
        assertEquals(state.revision + 1, failed.revision)
        assertEquals(failed, failed.withAvailability(guest.id, 1, LoadFailure.NOT_FOUND))
        val loadable = failed.withAvailability(guest.id, 1, null)
        assertTrue(loadable.queue.single().availability.containsKey(guest.id))
        assertNull(loadable.queue.single().availability[guest.id])
        val suggested = loadable.withAvailability(host.id, 2, null)
        assertEquals(mapOf(host.id to null), suggested.suggestions.single().availability)
        assertEquals(suggested, suggested.withAvailability("unknown", 1, LoadFailure.OTHER))
        assertEquals(suggested, suggested.withAvailability(host.id, 99, LoadFailure.OTHER))
    }

    private fun applied(state: SessionState, command: Command): SessionState = assertIs<Outcome.Applied>(state.apply(host.id, command, 300)).state
}
