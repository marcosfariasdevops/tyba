package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class Switches(members: List<String> = listOf("peer")) {
    val library: Library = testLibrary()
    val selection = SyncSelection(library, SyncStore(library.db)) { members }
    suspend fun of(peer: String = "peer") = selection.exchange(peer).selection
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
        sw.library.set(SyncPausedPref, true)
        assertEquals(Selection.PAUSED, sw.of())
        sw.library.set(SyncPausedPref, false)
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
        assertTrue(sw.library.prefValue(RefetchFromPref).isEmpty())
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
        assertEquals(emptyMap(), sw.library.prefValue(RefetchFromPref)["a"].orEmpty())
        assertEquals(SyncType.HISTORY.tables.toSet(), sw.of("b").fullFrom.keys)
    }

    @Test fun turningATypeBackOnStartsItsFullPullFromZeroForEveryPeer() = runTest {
        val sw = Switches(listOf("a", "b"))
        sw.owingHistoryWithProgress("a", "b")
        sw.selection.setSyncs(SyncType.HISTORY, false)
        sw.selection.setSyncs(SyncType.HISTORY, true)
        for (p in listOf("a", "b")) assertTrue(sw.of(p).fullFrom.isEmpty())
        assertTrue(sw.library.prefValue(RefetchFromPref).isEmpty())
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
        sw.library.set(SyncOnPref, true)
        assertTrue(handoff.first())
        sw.library.set(SyncPausedPref, true)
        assertFalse(handoff.first())
        sw.library.set(SyncPausedPref, false)
        sw.selection.setSyncs(SyncType.HANDOFF, false)
        assertFalse(handoff.first())
        assertFalse(sw.of().handoff)
        sw.selection.setSyncs(SyncType.HANDOFF, true)
        assertTrue(handoff.first())
    }
}
