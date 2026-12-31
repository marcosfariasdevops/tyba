package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PeerRecordsTest {
    private var now = 1_000L
    private val library: TestGraph = testGraph(clock = { now })
    private val records = PeerRecords(library.db, library.prefs, library.clock, SyncStore(library.db, library.clock))

    private suspend fun member(id: String = "p") = library.db.sync().putDevice(SyncDevice(id, "Phone", "cert", 1))
    private suspend fun peer(id: String = "p") = records.overview("me").first().single { it.device.id == id }

    @Test fun closeCancelsTheWritesJobWithoutThrowing() = runBlocking<Unit> {
        member()
        records.close()
        records.pulled("p", Message.Pull(0, listOf("queue"), handoff = true))
        records.offered("p", Message.Offer(true))
        records.idle()
        val p = peer()
        assertNull(p.details.takes)
        assertNull(p.details.relays)
    }

    @Test fun aConnectionLeavesWhatItToldAndWhenItEnded() = runBlocking<Unit> {
        member()
        records.connected("p", dialed = true, address = "10.0.0.2:47110", inboundHost = null, hello = Message.Hello("Phone", DB_VERSION, app = "0.14.2", platform = "Android 16"))
        records.counted("p", 3, 5)
        val live = peer()
        assertTrue(live.status.connected)
        assertEquals("10.0.0.2:47110", live.status.address)
        assertEquals(3L to 5L, live.details.sent to live.details.received)
        assertEquals("Android 16", live.details.platform)
        assertEquals(1_000L, live.lastSeenAtMillis)

        now = 5_000
        records.disconnected("p") { true }
        val gone = peer()
        assertEquals(false, gone.status.connected)
        assertEquals(5_000L, gone.lastSeenAtMillis)
        assertEquals(3L to 5L, gone.details.sent to gone.details.received)
        assertEquals("0.14.2", gone.details.app)
    }

    // why: Room's queries run on a dispatcher in the app, so a cancelled caller is resumed through it and gets a CancellationException back; the default Unconfined test database completes every call in place and never would
    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.IO used in a body
    private fun onDispatcher(dispatcher: CoroutineDispatcher = Dispatchers.IO): TestGraph = testGraph(db = testDatabase(dispatcher), clock = { now })

    @Test fun aConnectionCancelledWhileItEndsStillRecordsItsEnd() = runBlocking<Unit> {
        val dispatching = onDispatcher()
        val dispatchingRecords = PeerRecords(dispatching.db, dispatching.prefs, dispatching.clock, SyncStore(dispatching.db, dispatching.clock))
        dispatching.db.sync().putDevice(SyncDevice("p", "Phone", "cert", 1))
        dispatchingRecords.connected("p", dialed = true, address = "10.0.0.2:47110", inboundHost = null, hello = null)
        now = 5_000
        // why: stop() cancels the session's job, and the session reports its end from a finally
        val session = launch {
            try {
                awaitCancellation()
            } finally {
                dispatchingRecords.disconnected("p") { true }
            }
        }
        yield()
        session.cancelAndJoin()
        val gone = dispatchingRecords.overview("me").first().single { it.device.id == "p" }
        assertEquals(false, gone.status.connected)
        assertEquals(5_000L, gone.lastSeenAtMillis)
    }

    @Test fun aReconnectStartsTheCountsOverAndKeepsWhatItLearned() = runBlocking<Unit> {
        member()
        records.connected("p", true, "a:1", null, Message.Hello("Phone", DB_VERSION, app = "1"))
        records.pulled("p", Message.Pull(0, listOf("queue"), handoff = true))
        records.offered("p", Message.Offer(true))
        records.counted("p", 2, 2)
        records.idle()
        records.disconnected("p") { true }

        now = 9_000
        records.connected("p", dialed = false, address = null, inboundHost = "10.0.0.9", hello = Message.Hello("Phone", DB_VERSION, app = "2"))
        val p = peer()
        assertEquals("10.0.0.9", p.status.address)
        assertEquals(0L to 0L, p.details.sent to p.details.received)
        assertEquals("2", p.details.app)
        assertEquals(listOf("QUEUE"), p.details.takes)
        assertEquals(true, p.details.relays)
        assertEquals("a:1", library.db.sync().peer("p")?.lastAddress)
        assertEquals(9_000L, p.lastSeenAtMillis)
    }

    @Test fun aConnectionAReplacementSupersededDoesNotCloseTheNewOne() = runBlocking<Unit> {
        member()
        records.connected("p", true, "a:1", null, null)
        records.offered("p", Message.Offer(true))
        now = 4_000
        records.disconnected("p") { false }
        assertEquals(true, peer().status.connected)
        assertEquals(1_000L, peer().lastSeenAtMillis)
        assertTrue(peer().relays)
    }

    // why: another thread can take the new connection this far between two lines of the cleanup; the test database completes every call in place, so here it is up when the old one has just left
    @Test fun aPeerThatReconnectsAsItsOldConnectionLeavesKeepsItsNewState() = runBlocking<Unit> {
        member()
        records.connected("p", true, "a:1", null, null)
        records.counted("p", 3, 5)
        now = 4_000
        records.disconnected("p") {
            launch(start = CoroutineStart.UNDISPATCHED) {
                records.connected("p", dialed = false, address = null, inboundHost = "10.0.0.9", hello = null)
                records.counted("p", 1, 0)
                records.heard("p", playback(atMillis = 2, playing = true))
                records.offered("p", Message.Offer(true))
            }
            true
        }
        records.idle()
        assertEquals(PeerStatus(true, "10.0.0.9"), records.status.value["p"])
        assertEquals(true, records.remote.value["p"]?.playing)
        val p = peer()
        assertTrue(p.relays)
        assertEquals(1L to 0L, p.details.sent to p.details.received)
        val stored = library.prefs.prefValue(PeerDetailsPref)["p"]
        assertEquals(0L to 0L, stored?.sent to stored?.received)
    }

    /** Runs [block] in the same call that marks "p" as connected from [host]. */
    private fun CoroutineScope.whenConnectedFrom(host: String, records: PeerRecords, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined, block: () -> Unit): Job = launch(dispatcher) {
        records.status.first { it["p"]?.address == host }
        block()
    }

    @Test fun aPeerThatReconnectsWhileItsOldConnectionIsRecordedKeepsItsNewState() = runBlocking<Unit> {
        member()
        var atClock: (() -> Unit)? = null
        val clock = {
            atClock.also { atClock = null }?.invoke()
            now
        }
        val hooked = PeerRecords(library.db, library.prefs, clock, SyncStore(library.db, library.clock))
        hooked.connected("p", true, "a:1", null, null)
        hooked.heard("p", playback(atMillis = 1, playing = true))
        var ended = false
        var heardBeforeTheEnd = false
        val listening = whenConnectedFrom("10.0.0.9", hooked) {
            hooked.heard("p", playback(atMillis = 2, playing = true))
            heardBeforeTheEnd = !ended
        }
        // why: the clock is read while the old connection's first write holds the lock, so the new one waits for it there and goes on once the old one waits for its second write
        atClock = { launch(start = CoroutineStart.UNDISPATCHED) { hooked.connected("p", dialed = false, address = null, inboundHost = "10.0.0.9", hello = null) } }
        hooked.disconnected("p") { true }
        ended = true
        listening.join()
        assertTrue(heardBeforeTheEnd, "the old connection's cleanup was over before the peer reconnected")
        assertEquals(PeerStatus(true, "10.0.0.9"), hooked.status.value["p"])
        assertEquals(2L to true, hooked.remote.value["p"]?.let { it.atMillis to it.playing })
    }

    // why: a member that dials this device while this device's own dial round ends without an answer is connected all the same (#2125)
    @Test fun aDialRoundThatFailsLeavesAConnectionThePeerOpenedMeanwhile() = runBlocking<Unit> {
        member()
        records.connected("p", dialed = false, address = null, inboundHost = "10.0.0.9", hello = null)
        records.caughtUp("p")
        records.unreachable("p")
        assertEquals(PeerStatus(true, "10.0.0.9", caughtUp = true), records.status.value["p"])

        records.disconnected("p") { true }
        records.unreachable("p")
        assertEquals(PeerStatus(false, "10.0.0.9", caughtUp = true, unreachable = true), records.status.value["p"])
    }

    @Test fun forgettingAPeerClearsEverythingStoredAndLive() = runBlocking<Unit> {
        member()
        records.connected("p", true, "a:1", null, Message.Hello("Phone", DB_VERSION, app = "1"))
        records.offered("p", Message.Offer(true))
        records.tunnelOpened("p")
        records.heard("p", playback(atMillis = 5, playing = true))
        records.sentUpTo("p", 4, setOf("queue"))
        records.idle()
        library.db.sync().putPeer(SyncPeer("p", cursor = 7, lastSeenAtMillis = 2))

        records.forget("p")
        library.db.sync().deleteDevice("p")
        assertNull(library.db.sync().peer("p"))
        assertTrue(library.prefs.prefValue(LastSeenPref).isEmpty())
        assertTrue(library.prefs.prefValue(PeerDetailsPref).isEmpty())
        assertTrue(records.status.value.isEmpty() && records.offers.value.isEmpty() && records.tunnels.value.isEmpty() && records.remote.value.isEmpty())
        assertNull(records.heard("p", playback(atMillis = 6, playing = true)))
        // why: the closing connection reports after the peer is forgotten, and must not bring it back
        records.disconnected("p") { false }
        assertTrue(records.status.value.isEmpty())
        assertTrue(records.overview("me").first().isEmpty())
    }

    @Test fun aPlaybackIsKeptAsItArrived() = runBlocking<Unit> {
        records.heard("p", playback(atMillis = 123, playing = false))
        assertEquals(123L, records.remote.value["p"]?.atMillis)
    }

    @Test fun aReconnectComparesWithWhatThePeerToldBeforeIt() = runBlocking<Unit> {
        member()
        records.connected("p", true, "a:1", null, null)
        assertNull(records.heard("p", playback(atMillis = 1, playing = true)))
        records.disconnected("p") { true }
        assertEquals(false, records.remote.value["p"]?.playing)
        records.connected("p", true, "a:1", null, null)
        assertEquals(true, records.heard("p", playback(atMillis = 2, playing = true))?.playing)
    }

    /** What a peer told, and whether an item it plays next was surely started by someone, and not by the end of the one before it. */
    @Test fun onlyAPeerKnownToPlayNothingRests() = runBlocking<Unit> {
        val playing = playback(atMillis = 1, playing = true)
        val paused = playback(atMillis = 1, playing = false)
        val ended = paused.copy(item = paused.item.copy(durationSeconds = 100), positionMillis = 99_500)
        val rows = listOf(
            emptyList<RemotePlayback?>() to false,
            listOf(null) to true,
            listOf(playing) to false,
            // the next item loads, or the player was closed
            listOf(playing, null) to false,
            listOf(playing, null, null) to false,
            listOf(paused) to true,
            listOf(paused, null) to true,
            listOf(paused.copy(item = ended.item, positionMillis = 50_000)) to true,
            listOf(ended) to false,
            listOf(ended, null) to false,
        )
        for ((n, row) in rows.withIndex()) {
            row.first.forEach { records.heard("p$n", it) }
            assertEquals(row.second, records.rests("p$n"), "row $n")
        }
        records.forget("p5")
        assertFalse(records.rests("p5"))
    }

    @Test fun aNonMemberIsNotRecorded() = runBlocking<Unit> {
        records.mismatched("stranger", Message.Hello("X", DB_VERSION + 1, app = "9"), PeerProblem.UPDATE_THIS, "a:1")
        assertTrue(library.prefs.prefValue(LastSeenPref).isEmpty())
        assertTrue(library.prefs.prefValue(PeerDetailsPref).isEmpty())
    }

    @Test fun aHelloWithoutTheNewerFieldsKeepsThemUnknown() = runBlocking<Unit> {
        member()
        records.connected("p", true, "a:1", null, Message.Hello("Phone", DB_VERSION))
        val p = peer()
        assertNull(p.details.app)
        assertNull(p.details.platform)
        assertEquals(SYNC_PROTOCOL, p.details.protocol)
        assertNull(p.details.takes)
        assertNull(p.details.syncs)
        records.pulled("p", Message.Pull(0, listOf("queue")))
        records.idle()
        assertNull(peer().details.handoff)
        assertEquals(setOf(SyncType.QUEUE), peer().details.syncs)
    }

    @Test fun aLongHelloIsCut() = runBlocking<Unit> {
        member()
        records.connected("p", true, "a:1", null, Message.Hello("Phone", DB_VERSION, platform = "x".repeat(500)))
        assertEquals(MAX_PEER_TEXT, peer().details.platform?.length)
    }

    @Test fun aVersionMismatchShowsTheProblemAndCountsAsSeen() = runBlocking<Unit> {
        member()
        records.mismatched("p", Message.Hello("Phone", DB_VERSION + 1, app = "9"), PeerProblem.UPDATE_THIS, "a:1")
        val p = peer()
        assertEquals(PeerProblem.UPDATE_THIS, p.status.problem)
        assertEquals(PeerState.PROBLEM, p.state)
        assertEquals("9", p.details.app)
        assertEquals(1_000L, p.lastSeenAtMillis)
    }

    @Test fun lastSeenIsTheLatestOfConnectionAnswerAndBatch() = runBlocking<Unit> {
        member()
        assertNull(peer().lastSeenAtMillis)
        library.prefs.set(LastSeenPref, mapOf("p" to 300L))
        assertEquals(300L, peer().lastSeenAtMillis)
        library.prefs.set(PeerDetailsPref, mapOf("p" to PeerDetails(connectedAtMillis = 200)))
        assertEquals(300L, peer().lastSeenAtMillis)
        library.db.sync().putPeer(SyncPeer("p", lastSeenAtMillis = 900))
        assertEquals(900L, peer().lastSeenAtMillis)
        assertEquals(900L, peer().lastSyncAtMillis)
        library.prefs.set(PeerDetailsPref, mapOf("p" to PeerDetails(connectedAtMillis = 1_200)))
        assertEquals(1_200L, peer().lastSeenAtMillis)
        assertEquals(900L, peer().lastSyncAtMillis)
    }

    @Test fun oldStoredDataStillReads() = runBlocking<Unit> {
        member()
        library.db.settings().put(io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting("device.sync.seen", """{"p":777}"""))
        library.db.settings().put(io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting("device.sync.details", """{"p":{"app":"0.1","connectedAtMillis":5,"unknown":1}}"""))
        val p = peer()
        assertEquals(777L, p.lastSeenAtMillis)
        assertEquals("0.1", p.details.app)
    }

    @Test fun tunnelsAndPlaybackFollowTheirConnection() = runBlocking<Unit> {
        member()
        records.tunnelOpened("p")
        records.tunnelOpened("p")
        assertEquals(2, peer().tunnels)
        records.tunnelClosed("p")
        records.tunnelClosed("p")
        assertTrue(records.tunnels.value.isEmpty())
    }

    @Test fun theStateTable() {
        fun p(status: PeerStatus, lastSeen: Long? = null, toSend: Long? = null) = PeerOverview(SyncDevice("d", "Phone", "pk", 0), status, lastSeen, null, toSend)
        val table = listOf(
            p(PeerStatus(true, toReceive = 5, problem = PeerProblem.UPDATE_PEER)) to PeerState.PROBLEM,
            p(PeerStatus(false, problem = PeerProblem.NOT_PAIRED_THERE), lastSeen = 3) to PeerState.PROBLEM,
            p(PeerStatus(true, toReceive = 3)) to PeerState.SYNCING,
            p(PeerStatus(true), toSend = 2) to PeerState.SYNCING,
            p(PeerStatus(true, caughtUp = true), toSend = 0) to PeerState.CONNECTED,
            p(PeerStatus(true), toSend = null) to PeerState.CONNECTED,
            p(PeerStatus(false), lastSeen = 1) to PeerState.LAST_SEEN,
            p(PeerStatus(false, unreachable = true), lastSeen = 1) to PeerState.LAST_SEEN,
            p(PeerStatus(false, unreachable = true)) to PeerState.UNREACHABLE,
            p(PeerStatus(false)) to PeerState.NEVER_SEEN,
        )
        table.forEach { (peer, state) -> assertEquals(state, peer.state, "$peer") }
        val busy = table[2].first
        assertEquals(PeerState.PAUSED, SyncOverview(true, listOf(busy), emptyList(), 0).stateOf(busy))
        assertEquals(PeerState.SYNCING, SyncOverview(false, listOf(busy), emptyList(), 0).stateOf(busy))
        assertEquals(PeerState.PAUSED, SyncOverview(true, listOf(table[0].first), emptyList(), 0).stateOf(table[0].first))
    }
}

private fun playback(atMillis: Long, playing: Boolean) = RemotePlayback("p", "Phone", WireItem("yt", "v", io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType.VIDEO, "V", "u"), 1_000, playing, atMillis)
