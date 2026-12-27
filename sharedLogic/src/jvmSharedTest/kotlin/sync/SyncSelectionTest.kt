package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Switches(members: List<String> = listOf("peer")) {
    val now = AtomicLong(1_000_000)
    val library: TestGraph = testGraph(clock = { now.get() })
    val store = SyncStore(library.db)
    val selection = SyncSelection(library.prefs, library.clock, store) { members }
    suspend fun of(peer: String = "peer") = selection.exchange(peer).selection
}

private const val DAY = 24L * 60 * 60 * 1000

/** Switches whose store syncs as `me`. */
private suspend fun started() = Switches().also { it.store.start("me") }

private suspend fun Switches.playlistEntry(id: Long) = checkNotNull(store.logged("playlists", "[$id]"))

/** Turns [type] off, lets [offFor] pass, and turns it back on. */
private suspend fun Switches.offFor(offFor: Long, type: SyncType = SyncType.PLAYLISTS, whileOff: suspend () -> Unit = {}) {
    selection.setSyncs(type, false)
    whileOff()
    now.addAndGet(offFor)
    selection.setSyncs(type, true)
}

private val everything = Selection.ALL.tables

class SyncSelectionTest {
    @Test fun aPeerThatTakesNoTablesLeavesTheRepullOwed() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.FEED, false)
        sw.selection.setSyncs(SyncType.FEED, true)
        val exchange = sw.selection.exchange("peer")
        exchange.caughtUp(emptySet())
        assertEquals(setOf(SyncType.FEED), sw.of().refetchTypes)
        exchange.caughtUp(SyncType.FEED.tables.drop(1).toSet())
        assertEquals(setOf(SyncType.FEED), sw.of().refetchTypes)
        exchange.caughtUp(everything)
        assertTrue(sw.of().refetchTypes.isEmpty())
    }

    @Test fun onlyTheTypesThePeerTookAreCleared() = runTest {
        val sw = Switches()
        for (t in listOf(SyncType.FEED, SyncType.QUEUE)) {
            sw.selection.setSyncs(t, false)
            sw.selection.setSyncs(t, true)
        }
        sw.selection.exchange("peer").caughtUp(SyncType.QUEUE.tables.toSet())
        assertEquals(setOf(SyncType.FEED), sw.of().refetchTypes)
    }

    @Test fun aSwitchThatFailsHoldsNoSessionBack() = runTest {
        val sw = Switches()
        val failing = SyncSelection(sw.library.prefs, sw.library.clock, sw.store) { throw IllegalStateException("no members") }
        failing.setSyncs(SyncType.HISTORY, false)
        assertFailsWith<IllegalStateException> { failing.setSyncs(SyncType.HISTORY, true) }
        assertTrue(sw.store.returning.value.isEmpty())
        assertTrue(SyncType.HISTORY.tables.none { it in sw.of().tables })
    }

    @Test fun aSwitchBegunIsFinishedThoughItsCallerLeavesAndTheNextOneWaits() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.HISTORY, false)
        val asked = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<List<String>>()
        val slow = SyncSelection(sw.library.prefs, sw.library.clock, sw.store) {
            asked.complete(Unit)
            answer.await()
        }
        val on = launch { slow.setSyncs(SyncType.HISTORY, true) }
        asked.await()
        on.cancel()
        val off = launch { slow.setSyncs(SyncType.QUEUE, false) }
        runCurrent()
        assertTrue(SyncType.QUEUE.tables.all { it in sw.of().tables })
        answer.complete(listOf("peer"))
        on.join()
        off.join()
        assertTrue(SyncType.HISTORY.tables.all { it in sw.of().tables })
        assertEquals(SyncType.HISTORY.tables.toSet(), sw.store.returning.value)
        assertTrue(SyncType.QUEUE.tables.none { it in sw.of().tables })
    }

    @Test fun everythingTravelsByDefault() = runTest {
        val s = Switches().of()
        assertEquals(Selection.ALL.tables, s.tables)
        assertTrue(s.handoff)
        assertTrue(s.refetchTypes.isEmpty())
    }

    @Test fun aTypeOffIsNeitherSentNorPulled() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.HISTORY, false)
        val s = sw.of()
        assertTrue(SyncType.HISTORY.tables.none { it in s.tables })
        assertTrue(Tables.alwaysSynced.all { it in s.tables })
        assertTrue(s.refetch.isEmpty())
    }

    @Test fun aTypeTurnedBackOnIsPulledInFullFromEveryMember() = runTest {
        val sw = Switches(listOf("a", "b"))
        sw.selection.setSyncs(SyncType.HISTORY, false)
        sw.selection.setSyncs(SyncType.HISTORY, true)
        for (peer in listOf("a", "b")) {
            val s = sw.of(peer)
            assertEquals(setOf(SyncType.HISTORY), s.refetchTypes)
            assertEquals(SyncType.HISTORY.tables.toSet(), s.refetch)
        }
        assertTrue(sw.of("stranger").refetch.isEmpty())
    }

    @Test fun turningOnATypeThatIsOnPullsNothingAgain() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.HISTORY, true)
        assertTrue(sw.of().refetchTypes.isEmpty())
    }

    @Test fun aPeerThatCaughtUpIsClearedAndTheOthersStillOwe() = runTest {
        val sw = Switches(listOf("a", "b"))
        sw.selection.setSyncs(SyncType.FEED, false)
        sw.selection.setSyncs(SyncType.FEED, true)
        val exchange = sw.selection.exchange("a")
        exchange.caughtUp(everything)
        assertTrue(sw.of("a").refetchTypes.isEmpty())
        assertEquals(setOf(SyncType.FEED), sw.of("b").refetchTypes)
    }

    @Test fun aTypeTurnedOnAgainDuringAnExchangeIsStillOwedAfterASecondCatchUp() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.QUEUE, false)
        sw.selection.setSyncs(SyncType.QUEUE, true)
        val exchange = sw.selection.exchange("peer")
        exchange.caughtUp(everything)
        sw.selection.setSyncs(SyncType.QUEUE, false)
        sw.selection.setSyncs(SyncType.QUEUE, true)
        exchange.caughtUp(everything)
        assertEquals(setOf(SyncType.QUEUE), sw.of().refetchTypes)
    }

    @Test fun aTypeOwedButOffAgainIsNotPulled() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.HISTORY, false)
        sw.selection.setSyncs(SyncType.HISTORY, true)
        sw.selection.setSyncs(SyncType.HISTORY, false)
        assertTrue(sw.of().refetch.isEmpty())
    }

    @Test fun pausedSendsNothing() = runTest {
        val sw = Switches()
        sw.library.prefs.set(SyncPausedPref, true)
        assertEquals(Selection.PAUSED, sw.of())
        sw.library.prefs.set(SyncPausedPref, false)
        assertEquals(Selection.ALL.tables, sw.of().tables)
    }

    @Test fun aPeerThatLeftOwesNothing() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.HISTORY, false)
        sw.selection.setSyncs(SyncType.HISTORY, true)
        sw.selection.forget("peer")
        assertTrue(sw.of().refetchTypes.isEmpty())
    }

    private suspend fun Switches.owingHistoryWithProgress(vararg peers: String) {
        selection.setSyncs(SyncType.HISTORY, false)
        selection.setSyncs(SyncType.HISTORY, true)
        for (p in peers) for (t in SyncType.HISTORY.tables) selection.exchange(p).progressed(t, 7)
    }

    @Test fun theFullPullProgressOfATableIsStoredAndOnlyGoesForward() = runTest {
        val sw = Switches()
        sw.owingHistoryWithProgress("peer")
        val table = SyncType.HISTORY.tables.first()
        sw.selection.exchange("peer").progressed(table, 3)
        assertEquals(7L, sw.of().fullFrom[table])
        sw.selection.exchange("peer").progressed(table, 9)
        assertEquals(9L, sw.of().fullFrom[table])
        assertEquals(SyncType.HISTORY.tables.toSet(), sw.of().fullFrom.keys)
    }

    @Test fun theFullPullProgressIsClearedWhenTheTypeCaughtUp() = runTest {
        val sw = Switches()
        sw.owingHistoryWithProgress("peer")
        sw.selection.exchange("peer").caughtUp(everything)
        assertTrue(sw.of().fullFrom.isEmpty())
        assertTrue(sw.library.prefs.prefValue(RefetchFromPref).isEmpty())
    }

    @Test fun theProgressOfATypeThePeerDidNotTakeStays() = runTest {
        val sw = Switches()
        sw.owingHistoryWithProgress("peer")
        sw.selection.exchange("peer").caughtUp(emptySet())
        assertEquals(SyncType.HISTORY.tables.toSet(), sw.of().fullFrom.keys)
    }

    @Test fun theFullPullProgressIsClearedWhenThePeerIsForgotten() = runTest {
        val sw = Switches(listOf("a", "b"))
        sw.owingHistoryWithProgress("a", "b")
        sw.selection.forget("a")
        assertEquals(emptyMap(), sw.library.prefs.prefValue(RefetchFromPref)["a"].orEmpty())
        assertEquals(SyncType.HISTORY.tables.toSet(), sw.of("b").fullFrom.keys)
    }

    @Test fun turningATypeBackOnStartsItsFullPullFromZeroForEveryPeer() = runTest {
        val sw = Switches(listOf("a", "b"))
        sw.owingHistoryWithProgress("a", "b")
        sw.selection.setSyncs(SyncType.HISTORY, false)
        sw.selection.setSyncs(SyncType.HISTORY, true)
        for (p in listOf("a", "b")) assertTrue(sw.of(p).fullFrom.isEmpty())
        assertTrue(sw.library.prefs.prefValue(RefetchFromPref).isEmpty())
    }

    @Test fun theProgressOfAnotherTypeSurvivesATypeTurnedBackOn() = runTest {
        val sw = Switches()
        sw.selection.setSyncs(SyncType.FEED, false)
        sw.selection.setSyncs(SyncType.FEED, true)
        sw.selection.setSyncs(SyncType.QUEUE, false)
        sw.selection.setSyncs(SyncType.QUEUE, true)
        for (t in SyncType.FEED.tables) sw.selection.exchange("peer").progressed(t, 5)
        sw.selection.setSyncs(SyncType.QUEUE, false)
        sw.selection.setSyncs(SyncType.QUEUE, true)
        assertEquals(SyncType.FEED.tables.toSet(), sw.of().fullFrom.keys)
    }

    @Test fun handoffRunsOnlyWithSyncOnUnpausedAndItsTypeOn() = runTest {
        val sw = Switches()
        val handoff = sw.selection.handoff
        assertFalse(handoff.first())
        sw.library.prefs.set(SyncOnPref, true)
        assertTrue(handoff.first())
        sw.library.prefs.set(SyncPausedPref, true)
        assertFalse(handoff.first())
        sw.library.prefs.set(SyncPausedPref, false)
        sw.selection.setSyncs(SyncType.HANDOFF, false)
        assertFalse(handoff.first())
        assertFalse(sw.of().handoff)
        sw.selection.setSyncs(SyncType.HANDOFF, true)
        assertTrue(handoff.first())
    }

    @Test fun aTypeOffLongerThanTheTombstoneLifetimeDistrustsItsCopy() = runTest {
        val sw = started()
        val id = sw.library.playlistRepository.createPlaylist("Mine")
        assertTrue(sw.playlistEntry(id).ts > 0)
        sw.offFor(TOMBSTONE_MAX_AGE_MILLIS + DAY)
        assertEquals(0, sw.playlistEntry(id).ts)
        assertTrue(sw.store.after(0, "peer", limit = 1_000).none { it.table == "playlists" })
        assertEquals(setOf(SyncType.PLAYLISTS), sw.of().refetchTypes)
    }

    @Test fun aTypeOffForAShortWhileKeepsItsCopy() = runTest {
        val sw = started()
        val id = sw.library.playlistRepository.createPlaylist("Mine")
        val before = sw.playlistEntry(id)
        sw.offFor(DAY)
        val after = sw.playlistEntry(id)
        assertEquals(before.ts, after.ts)
        assertTrue(after.seq > before.seq)
    }

    @Test fun aTypeOffWithNoRecordedTimeCountsAsLongOff() = runTest {
        val sw = started()
        val id = sw.library.playlistRepository.createPlaylist("Mine")
        sw.library.prefs.set(SyncType.PLAYLISTS.onPref, false)
        sw.selection.setSyncs(SyncType.PLAYLISTS, true)
        assertEquals(0, sw.playlistEntry(id).ts)
    }

    @Test fun aLocalTombstoneStillGoesOutAfterALongOff() = runTest {
        val sw = started()
        val id = sw.library.playlistRepository.createPlaylist("Mine")
        var deletedAt = 0L
        sw.offFor(TOMBSTONE_MAX_AGE_MILLIS + DAY) {
            sw.library.playlistRepository.deletePlaylist(id)
            deletedAt = sw.playlistEntry(id).seq
        }
        val tombstone = sw.playlistEntry(id)
        assertTrue(tombstone.deleted)
        assertTrue(tombstone.seq > deletedAt)
        assertTrue(sw.store.after(0, "peer", limit = 1_000).any { it.table == "playlists" && it.pk == "[$id]" && it.deleted })
    }

    @Test fun theFullPullDropsOnlyWhatThePeerWroteAndDidNotSend() = runTest {
        val sw = started()
        val peer = testGraph()
        val peerStore = SyncStore(peer.db).also { it.start("peer") }
        val p1 = peer.playlistRepository.createPlaylist("P1")
        val p2 = peer.playlistRepository.createPlaylist("P2")
        val sent = peerStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" }
        sw.store.apply(sent)
        assertEquals("peer", sw.playlistEntry(p2).device)
        val p3 = sw.library.playlistRepository.createPlaylist("P3")
        sw.offFor(TOMBSTONE_MAX_AGE_MILLIS + DAY)

        val again = sent.single { it.pk == "[$p1]" }.let { it.copy(ts = it.ts + 1) }
        sw.store.apply(listOf(again))
        sw.selection.exchange("peer").caughtUp(everything)

        assertEquals("P1", sw.library.db.playlists().get(p1)?.name)
        assertTrue(sw.playlistEntry(p1).ts > 0)
        assertNull(sw.library.db.playlists().get(p2))
        assertNull(sw.store.logged("playlists", "[$p2]"))
        assertTrue(sw.store.after(0, "x", limit = 1_000).none { it.pk == "[$p2]" })
        // why: no proof the peer deleted a row this device wrote, so it stays here, unsent, until the user reviews it (docs/library.md)
        assertEquals("P3", sw.library.db.playlists().get(p3)?.name)
        assertEquals(REVIEW_TS, sw.playlistEntry(p3).ts)
        assertTrue(sw.store.after(0, "peer", limit = 1_000).none { it.table == "playlists" && it.pk == "[$p3]" })
    }

    @Test fun aFreshEmptyPeersFullPullDeletesNothingAndLeavesTheRowsForReview() = runTest {
        val sw = started()
        val mine = sw.library.playlistRepository.createPlaylist("Mine")
        sw.offFor(TOMBSTONE_MAX_AGE_MILLIS + DAY)
        assertEquals(0, sw.playlistEntry(mine).ts)

        sw.selection.exchange("peer").caughtUp(everything)

        assertEquals("Mine", sw.library.db.playlists().get(mine)?.name)
        val after = sw.playlistEntry(mine)
        assertEquals("me", after.device)
        assertEquals(REVIEW_TS, after.ts)
        assertTrue(sw.store.after(0, "peer", limit = 1_000).none { it.table == "playlists" && it.pk == "[$mine]" })
    }

    @Test fun aThirdDevicesRowIsKeptForReview() = runTest {
        val sw = started()
        val third = testGraph()
        val thirdStore = SyncStore(third.db).also { it.start("third") }
        val p = third.playlistRepository.createPlaylist("Theirs")
        sw.store.apply(thirdStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" })
        sw.offFor(TOMBSTONE_MAX_AGE_MILLIS + DAY)

        sw.selection.exchange("peer").caughtUp(everything)

        assertEquals("Theirs", sw.library.db.playlists().get(p)?.name)
        assertEquals("third", sw.playlistEntry(p).device)
        assertEquals(REVIEW_TS, sw.playlistEntry(p).ts)
        assertTrue(sw.store.after(0, "peer", limit = 1_000).none { it.table == "playlists" && it.pk == "[$p]" })
    }

    @Test fun aLaterPeerKeepsTheRowsUnderReviewThatItSendsBack() = runTest {
        val sw = Switches(members = listOf("peer", "other")).also { it.store.start("me") }
        val other = testGraph()
        val otherStore = SyncStore(other.db).also { it.start("other") }
        val p = other.playlistRepository.createPlaylist("FromOther")
        val sent = otherStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" }
        sw.store.apply(sent)
        sw.offFor(TOMBSTONE_MAX_AGE_MILLIS + DAY)

        sw.selection.exchange("peer").caughtUp(everything)
        assertEquals(REVIEW_TS, sw.playlistEntry(p).ts)
        sw.store.apply(sent)
        sw.selection.exchange("other").caughtUp(everything)

        // why: the other peer's full pull carries its row, which wins over the entry under review, so the row is trusted again
        assertEquals("FromOther", sw.library.db.playlists().get(p)?.name)
        assertEquals("other", sw.playlistEntry(p).device)
        assertTrue(sw.playlistEntry(p).ts > 0)
        assertTrue(sw.of("other").refetchTypes.isEmpty())
    }

    @Test fun anOwnRowThePeerSendsBackStays() = runTest {
        val sw = started()
        val p4 = sw.library.playlistRepository.createPlaylist("P4")
        val own = sw.playlistEntry(p4)
        sw.offFor(TOMBSTONE_MAX_AGE_MILLIS + DAY)
        assertEquals(0, sw.playlistEntry(p4).ts)

        sw.store.apply(listOf(own.toChange().copy(ts = own.ts + 1)))
        sw.selection.exchange("peer").caughtUp(everything)

        assertEquals("P4", sw.library.db.playlists().get(p4)?.name)
        assertEquals("me", sw.playlistEntry(p4).device)
        assertTrue(sw.playlistEntry(p4).ts > 0)
    }
}
