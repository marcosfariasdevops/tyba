package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.execSQL
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.SavepointCounter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolderMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SmartExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SMALL_PAGE = 3
private const val HOUR = 3_600_000L
private const val WEEK = 7 * 24 * HOUR

private class Side(
    val id: String,
    val peer: String,
    val idle: MutableStateFlow<Boolean> = MutableStateFlow(false),
    val pingEveryMillis: Long = PING_EVERY_MILLIS,
    val idleFlushEveryMillis: Long = IDLE_FLUSH_EVERY_MILLIS,
    // why: SQLite stamps changes with the real time and the store rejects a change a day ahead of its clock, so the test clock starts at the real time, once, and only moves by hand
    val now: AtomicLong = AtomicLong(System.currentTimeMillis()),
    db: TybaDatabase = testDatabase(),
) {
    val library: TestGraph = testGraph(db = db, clock = { now.get() })
    val store = SyncStore(library.db, clock = { now.get() })
    val clockAhead = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
    val playback = MutableStateFlow<RemotePlayback?>(null)
    val caughtUp = Channel<Unit>(Channel.UNLIMITED)
    val fullPages = java.util.concurrent.CopyOnWriteArrayList<Pair<String, Long>>()
    val remote = Channel<RemotePlayback?>(Channel.UNLIMITED)

    /** The tables told to each run of the work after a batch, and how often this side was caught up by then. */
    val applied = java.util.concurrent.CopyOnWriteArrayList<Pair<Set<String>, Int>>()
    private val catchUps = AtomicInteger()
    var workAfterBatch: suspend (Set<String>) -> Unit = {}
    var selection = Selection.ALL

    fun CoroutineScope.run(channel: MessageChannel): Deferred<String?> = async {
        while (caughtUp.tryReceive().isSuccess) continue
        SyncSession(store, library.db.sync(), library.clock, playback, pageSize = SMALL_PAGE, pingEveryMillis = pingEveryMillis, idle = idle, idleFlushEveryMillis = idleFlushEveryMillis, onApplied = {
            applied += it to catchUps.get()
            workAfterBatch(it)
        })
            .run(
                channel,
                peer,
                selection,
                onCaughtUp = {
                    catchUps.incrementAndGet()
                    caughtUp.trySend(Unit)
                },
                onRemote = { remote.trySend(it) },
                onClockAhead = { clockAhead += it },
                onFullPage = { table, seq -> fullPages += table to seq },
            )
    }

    suspend fun awaitCaughtUp() = withTimeout(5_000) { caughtUp.receive() }
    suspend fun cursor() = checkNotNull(library.db.sync().peer(peer)).cursor
    suspend fun subscriptions() = library.db.subscriptions().list().map { it.creatorId }.sorted()
    suspend fun add(id: String) = add(listOf(id))
    suspend fun add(first: String, second: String) = add(listOf(first, second))
    suspend fun add(ids: Iterable<String>) = ids.forEach { library.db.subscriptions().upsert(Subscription("yt", it, it)) }
    suspend fun watch(id: String, at: Long = 1_000) = library.db.history().upsert(HistoryEntry("yt", id, ContentType.VIDEO, id, "u", lastWatchedAtMillis = at))
    suspend fun watched() = library.db.history().list().map { it.itemId }.sorted()
}

private val HISTORY = SyncType.HISTORY.tables.toSet()

private fun without(vararg types: SyncType) = Selection(Selection.ALL.tables - types.flatMap { it.tables }.toSet(), handoff = SyncType.HANDOFF !in types)

private suspend fun pair(a: Side = Side("a", peer = "b"), b: Side = Side("b", peer = "a")): Pair<Side, Side> {
    for (s in listOf(a, b)) {
        s.store.start(s.id)
        s.library.db.sync().putPeer(SyncPeer(s.peer))
    }
    return a to b
}

private fun CoroutineScope.connect(a: Side, b: Side, pipe: Pipe = Pipe()): Pair<Deferred<String?>, Deferred<String?>> = with(a) { run(pipe.a) } to with(b) { run(pipe.b) }

private fun List<Message>.pages() = filterIsInstance<Message.Changes>()

private fun ids(n: Int) = List(n) { "s$it" }

private fun video(id: String) = PlayItem("yt", id, ContentType.VIDEO, "Title $id", "https://x/$id")

/** Makes [side]'s logged rows of [tables] look as they were before database 37 added `thumbnails` (and before `episode`), triggers left as they are. */
private suspend fun stripLog(side: Side, vararg tables: String) = side.library.db.useWriterConnection {
    it.execSQL("UPDATE sync_log SET row = json_remove(row, '$.thumbnails', '$.episode') WHERE tbl IN (${tables.joinToString { t -> "'$t'" }})")
}

private suspend fun Side.userPlaylists() = library.db.playlists().list().filter { it.builtin == null && it.remoteSource == null }

private suspend fun Side.entries(name: String) = library.db.playlists().entries(userPlaylists().single { it.name == name }.id).map { it.itemId }

/** Completes once the relay sees a frame [from] A or B matching [match]; install it before the session starts. */
private fun Pipe.seenFromA(match: (Message) -> Boolean): CompletableDeferred<Unit> {
    val seen = CompletableDeferred<Unit>()
    val before = relayFromA
    relayFromA = { m ->
        if (match(m)) seen.complete(Unit)
        before(m)
    }
    return seen
}

private fun Pipe.seenFromB(match: (Message) -> Boolean): CompletableDeferred<Unit> {
    val seen = CompletableDeferred<Unit>()
    val before = relayFromB
    relayFromB = { m ->
        if (match(m)) seen.complete(Unit)
        before(m)
    }
    return seen
}

private const val FEED_ROWS = 8 * SMALL_PAGE

/** [side] follows a channel, gets [FEED_ROWS] feed rows of it and then renames it, so the log has the subscription behind all of its rows. */
private suspend fun followThenRename(side: Side) {
    side.library.db.subscriptions().upsert(Subscription("yt", "c", "Old"))
    side.library.db.feed().upsertAll(List(FEED_ROWS) { FeedItem("yt", "v$it", "c", "C", ContentType.VIDEO, "V$it", "u$it", fetchedAtMillis = 5) })
    side.library.db.subscriptions().upsert(Subscription("yt", "c", "New"))
    val log = side.store.after(0, side.peer, limit = 1_000).map { it.table }
    assertTrue(log.indexOf("subscriptions") > log.lastIndexOf("feed_items"))
}

/** What a version that did not send parents ahead of their rows sends for its whole log. */
private suspend fun Side.pagesOfAnOlderVersion(): List<Message.Changes> {
    val pages = store.after(0, peer, limit = 1_000).chunked(SMALL_PAGE)
    return pages.mapIndexed { i, page -> Message.Changes(page, more = i < pages.lastIndex, upTo = page.last().seq) }
}

private suspend fun Side.feedRows() = library.db.feed().list().map { it.itemId }.toSet()

private val ALL_ROWS = List(FEED_ROWS) { "v$it" }.toSet()

class SyncSessionTest {
    @Test fun bothSidesTellTheirPace() = runTest {
        val (a, b) = pair()
        val pipe = Pipe()
        val fromA = pipe.seenFromA { it == Message.Pace(PING_EVERY_MILLIS) }
        val fromB = pipe.seenFromB { it == Message.Pace(PING_EVERY_MILLIS) }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        fromA.await()
        fromB.await()
        pipe.cut()
    }

    @Test fun goingIdleSendsTheIdlePace() = runTest {
        val a = Side("a", peer = "b")
        val (_, b) = pair(a)
        val pipe = Pipe()
        val idlePace = pipe.seenFromA { it == Message.Pace(IDLE_PING_EVERY_MILLIS) }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        a.idle.value = true
        idlePace.await()
        pipe.cut()
    }

    @Test fun anIdleSideHoldsItsChangesUntilItIsActiveAgain() = runTest {
        val a = Side("a", peer = "b", idleFlushEveryMillis = 60_000)
        val (_, b) = pair(a)
        val pipe = Pipe()
        val idlePace = pipe.seenFromA { it == Message.Pace(IDLE_PING_EVERY_MILLIS) }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        a.idle.value = true
        idlePace.await()
        a.add("x")
        // why: the push loop is parked on the idle flush, which is virtual time here and never reaches 60 s
        runCurrent()
        assertEquals(emptyList(), b.subscriptions())
        a.idle.value = false
        b.awaitCaughtUp()
        assertEquals(listOf("x"), b.subscriptions())
        pipe.cut()
    }

    @Test fun anIdleSideFlushesAfterTheFlushTime() = runTest {
        val a = Side("a", peer = "b", idleFlushEveryMillis = 300)
        val (_, b) = pair(a)
        val pipe = Pipe()
        val idlePace = pipe.seenFromA { it == Message.Pace(IDLE_PING_EVERY_MILLIS) }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        a.idle.value = true
        idlePace.await()
        a.add("x")
        advanceTimeBy(200)
        assertEquals(emptyList(), b.subscriptions())
        advanceTimeBy(200)
        b.awaitCaughtUp()
        assertEquals(listOf("x"), b.subscriptions())
        assertTrue(a.idle.value)
        pipe.cut()
    }

    @Test fun aPaceSetsTheReadTimeout() = runTest {
        val (a, b) = pair()
        val pipe = Pipe()
        val timed = CompletableDeferred<Unit>()
        val inner = pipe.b
        val recording = object : MessageChannel {
            override suspend fun send(m: Message) = inner.send(m)
            override suspend fun receive() = inner.receive()
            override fun close() = inner.close()
            override fun readTimeout(millis: Int) {
                if (millis == readTimeoutFor(PING_EVERY_MILLIS)) timed.complete(Unit)
            }
        }
        with(a) { run(pipe.a) }
        with(b) { run(recording) }
        timed.await()
        pipe.cut()
    }

    @Test fun readTimeoutOutlastsTwoIdlePings() {
        assertTrue(readTimeoutFor(IDLE_PING_EVERY_MILLIS) > 2 * IDLE_PING_EVERY_MILLIS)
    }

    @Test fun aBatchTravelsInPagesAndAppliesOnceTheLastArrives() = runTest {
        val (a, b) = pair()
        a.add(ids(8))
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()

        val pages = pipe.fromA.pages()
        assertTrue(pages.size >= 3)
        assertTrue(pages.dropLast(1).all { it.more && it.changes.size == SMALL_PAGE })
        assertTrue(!pages.last().more)
        assertEquals(a.store.after(0, "b", limit = 1_000).size, pages.sumOf { it.changes.size })
        assertEquals(ids(8).sorted(), b.subscriptions())
        assertEquals(a.store.lastSeq(), b.cursor())
        pipe.cut()
    }

    @Test fun groupExclusionsTravelAndLeaveWithTheExcludedGroup() = runTest {
        val (a, b) = pair()
        val study = a.library.groups.create("Study")
        val chill = a.library.groups.create("Chill", rule = GroupRule(setOf(RuleField.NAME), "lofi"), excluded = listOf(study))
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        assertEquals(listOf(GroupExclusion(chill, study)), b.library.db.groups().listExclusions())
        first.cut()

        a.library.groups.delete(study)
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(emptyList(), b.library.db.groups().listExclusions())
        again.cut()
    }

    @Test fun aMediaLinkMadeOnOneDeviceReachesTheOtherWithItsMembersAndLeavesWithThem() = runTest {
        val (a, b) = pair()
        a.add("s0", "s1")
        val manga = NewMember(MemberKey("manga.ext", SubscriptionKind.SERIES, "m1"), "The manga", avatar = "av", url = "http://m")
        val id = a.library.mediaLinkRepository.newMediaLink(Subscription("yt", "s0", "s0").asMember(), Subscription("yt", "s1", "s1").asMember())
        a.library.mediaLinkRepository.addToMediaLink(id, manga)
        a.library.mediaLinkRepository.renameMediaLink(id, "Both")
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        val seen = b.library.mediaLinkRepository.mediaLinks().first().links.single()
        assertEquals(id, seen.id)
        assertEquals("Both", seen.name)
        assertEquals(listOf("s0", "s1", "m1"), seen.members.map { it.member.refId })
        assertEquals(listOf(true, true, false), seen.members.map { it.followed })
        first.cut()

        a.library.mediaLinkRepository.removeFromMediaLink(id, manga.key)
        a.library.mediaLinkRepository.removeFromMediaLink(id, MemberKey("yt", SubscriptionKind.CHANNEL, "s1"))
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertTrue(b.library.mediaLinkRepository.mediaLinks().first().isEmpty())
        again.cut()
    }

    @Test fun aGroupsTickedMediaLinkReachesTheOtherDeviceAndLeavesWithTheLink() = runTest {
        val (a, b) = pair()
        a.add("s0", "s1")
        val s0 = Subscription("yt", "s0", "s0")
        val s1 = Subscription("yt", "s1", "s1")
        val link = a.library.mediaLinkRepository.newMediaLink(s0.asMember(), s1.asMember())
        val group = a.library.groups.create("G")
        a.library.groups.setMediaLinks(group, setOf(link))
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        assertEquals(setOf(s0.key, s1.key), b.library.groups.grouped().first().membersOf(group).map { it.key }.toSet())
        first.cut()

        a.library.groups.setMediaLinks(group, emptySet())
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(emptyList(), b.library.groups.grouped().first().membersOf(group))
        again.cut()
    }

    @Test fun anExternalIdSetOnOneDeviceReachesTheOtherAndItsRemovalToo() = runTest {
        val (a, b) = pair()
        a.library.tracking.setExternalId("tracked|yt|s0", "mal", "42")
        a.library.tracking.setExternalId("tracked|yt|s0", "anilist", "7")
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        assertEquals(listOf("anilist:7", "mal:42"), b.library.tracking.externalIds("tracked|yt|s0").first().map { "${it.scheme}:${it.id}" })
        assertTrue(b.library.tracking.externalIds("tracked|yt|s0").first().all { it.origin == ExternalIdOrigin.USER && it.confirmed })
        first.cut()

        a.library.tracking.removeExternalId("tracked|yt|s0", "mal")
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(listOf("anilist"), b.library.tracking.externalIds("tracked|yt|s0").first().map { it.scheme })
        again.cut()
    }

    @Test fun aPeerWithNothingNewStillSaysCaughtUp() = runTest {
        val (a, b) = pair()
        val first = Pipe()
        connect(a, b, first)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        first.cut()

        val again = Pipe()
        connect(a, b, again)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        assertEquals(listOf(Message.Changes(emptyList(), more = false, upTo = b.cursor())), again.fromA.pages())
        again.cut()
    }

    @Test fun aRestartResumesFromTheStoredCursor() = runTest {
        val (a, b) = pair()
        a.add("old1", "old2")
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        first.cut()
        val cursor = b.cursor()
        assertEquals(a.store.lastSeq(), cursor)

        a.add("new")
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(listOf(cursor), again.fromB.filterIsInstance<Message.Pull>().map { it.after })
        val sent = again.fromA.pages().flatMap { it.changes }
        assertEquals(listOf("""["yt","new"]"""), sent.filter { it.table == "subscriptions" }.map { it.pk })
        assertTrue(sent.all { it.seq > cursor })
        assertEquals(listOf("new", "old1", "old2"), b.subscriptions())
        again.cut()
    }

    /** Passes everything but cuts the connection when the [n]th page of changes would go, which is not delivered. */
    private fun Pipe.cutAtPage(n: Int) {
        var pages = 0
        relayFromA = { m ->
            if (m is Message.Changes && ++pages == n) {
                cut()
                emptyList()
            } else {
                listOf(m)
            }
        }
    }

    @Test fun aDroppedConnectionResumesFromTheLastStoredPage() = runTest {
        val (a, b) = pair()
        a.add(ids(10))
        val cutting = Pipe()
        cutting.cutAtPage(3)
        val (endA, endB) = connect(a, b, cutting)
        assertNull(withTimeout(5_000) { endA.await() })
        assertNull(withTimeout(5_000) { endB.await() })
        val second = cutting.fromA.pages()[1]
        assertEquals(2 * SMALL_PAGE, b.subscriptions().size)
        assertEquals(second.upTo, b.cursor())

        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(listOf(second.upTo), again.fromB.filterIsInstance<Message.Pull>().map { it.after })
        assertTrue(again.fromA.pages().flatMap { it.changes }.all { it.seq > second.upTo })
        assertEquals(ids(10).sorted(), b.subscriptions())
        assertEquals(a.store.lastSeq(), b.cursor())
        again.cut()
    }

    @Test fun eachPageIsCommittedOnItsOwn() = runTest {
        val (a, b) = pair()
        a.add(ids(10))
        val pipe = Pipe()
        val stash = java.util.concurrent.CopyOnWriteArrayList<Message>()
        var pages = 0
        var releasing = false
        pipe.relayFromA = { m ->
            // why: frames after the held page stay behind it, so the peer sees them in order
            if (!releasing && m is Message.Changes && (++pages >= 3 || stash.isNotEmpty())) {
                stash += m
                emptyList()
            } else {
                listOf(m)
            }
        }
        connect(a, b, pipe)
        withTimeout(5_000) { b.library.db.subscriptions().observe().first { it.size == 2 * SMALL_PAGE } }
        assertEquals(2 * SMALL_PAGE, b.subscriptions().size)
        assertEquals(pipe.fromA.pages()[1].upTo, b.cursor())

        releasing = true
        stash.toList().forEach { pipe.a.send(it) }
        b.awaitCaughtUp()
        assertEquals(ids(10).sorted(), b.subscriptions())
        pipe.cut()
    }

    @Test fun thePagesOfABatchShareOneRunOfTheWorkAfterIt() = runTest {
        val (a, b) = pair()
        a.add(ids(10))
        a.watch("h")
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        assertTrue(pipe.fromA.pages().size > 3)
        val (tables, catchUps) = b.applied.single()
        assertTrue(tables.containsAll(setOf("subscriptions", "history")), tables.toString())
        assertEquals(0, catchUps)

        a.add("live")
        b.awaitCaughtUp()
        assertEquals(setOf("subscriptions"), b.applied.last().first)
        assertEquals(2, b.applied.size)
        pipe.cut()
    }

    @Test fun aBatchCutShortStillGetsTheWorkAfterIt() = runTest {
        val (a, b) = pair()
        a.add(ids(10))
        val cutting = Pipe()
        cutting.cutAtPage(3)
        val (endA, endB) = connect(a, b, cutting)
        assertNull(withTimeout(5_000) { endA.await() })
        assertNull(withTimeout(5_000) { endB.await() })
        assertEquals(listOf(setOf("subscriptions") to 0), b.applied.toList())
    }

    @Test fun aSyncStoppedInTheMiddleOfABatchStillGetsTheWorkAfterIt() = runTest {
        val (a, b) = pair()
        a.add(ids(10))
        val pipe = Pipe()
        var pages = 0
        pipe.relayFromA = { m -> if (m is Message.Changes && ++pages > 2) emptyList() else listOf(m) }
        val (_, endB) = connect(a, b, pipe)
        withTimeout(5_000) { b.library.db.subscriptions().observe().first { it.size == 2 * SMALL_PAGE } }
        assertEquals(emptyList(), b.applied.toList())
        endB.cancelAndJoin()
        assertEquals(listOf(setOf("subscriptions") to 0), b.applied.toList())
        pipe.cut()
    }

    @Test fun anEmptyBatchFinishesWhatARunThatDiedLeft() = runTest {
        val (a, b) = pair()
        val yt = Subscription("yt", "s0", "Alice")
        val pt = Subscription("pt", "s1", "Alice")
        a.library.db.subscriptions().insertIgnore(listOf(yt, pt))
        a.library.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        fun video(sub: Subscription, id: String) = FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, "Rockets explained", "https://x/$id", durationSeconds = 600, publishedAtMillis = 1_700_000_000_000L)
        a.library.feedWrites.store(listOf(video(yt, "v0"), video(pt, "v1")))
        assertEquals(2, a.library.db.matches().list().size)
        // why: a run that stored every row and died before the work after them, which this side leaves out here
        val died = Pipe()
        connect(a, b, died)
        b.awaitCaughtUp()
        died.cut()
        assertEquals(2, b.library.db.feed().observeCount().first())
        assertEquals(emptyList(), b.library.db.matches().list())

        b.workAfterBatch = b.library.copies::rematchAfterSync
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertTrue(again.fromA.pages().all { it.changes.isEmpty() })
        assertEquals(setOf("v0", "v1"), b.library.db.matches().list().map { it.itemId }.toSet())
        again.cut()
    }

    @Test fun aFullPullResumesPerTable() = runTest {
        val (a, b) = pair()
        b.selection = without(SyncType.HISTORY)
        repeat(10) { a.watch("h$it") }
        val first = Pipe()
        connect(a, b, first)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        first.cut()
        assertEquals(emptyList(), b.watched())

        b.selection = Selection.ALL.copy(refetch = HISTORY, refetchTypes = setOf(SyncType.HISTORY))
        val cutting = Pipe()
        cutting.cutAtPage(3)
        val (endA, endB) = connect(a, b, cutting)
        assertNull(withTimeout(5_000) { endA.await() })
        assertNull(withTimeout(5_000) { endB.await() })
        assertEquals(2 * SMALL_PAGE, b.watched().size)
        assertTrue(cutting.fromA.pages().take(2).all { it.fullTable == "history" })
        val progress = b.fullPages.groupBy({ it.first }, { it.second }).mapValues { (_, seqs) -> seqs.max() }
        assertEquals(setOf("history"), progress.keys)

        b.selection = Selection.ALL.copy(refetch = HISTORY, refetchTypes = setOf(SyncType.HISTORY), fullFrom = progress)
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(progress, again.fromB.filterIsInstance<Message.Pull>().single().fullFrom)
        val resumed = again.fromA.pages().first { it.fullTable == "history" }
        assertTrue(resumed.changes.all { it.seq > progress.getValue("history") })
        assertEquals(List(10) { "h$it" }.sorted(), b.watched())
        again.cut()
    }

    @Test fun aParentLoggedBehindItsRowsArrivesAheadOfThem() = runTest {
        val written = SavepointCounter("INSERT INTO \"feed_items\"")
        val (a, b) = pair(b = Side("b", peer = "a", db = written.database()))
        followThenRename(a)
        val writes = written.count {
            val pipe = Pipe()
            connect(a, b, pipe)
            b.awaitCaughtUp()
            val pages = pipe.fromA.pages()
            // why: once, and not again with each page of its rows
            assertEquals(listOf("subscriptions"), pages.first().changes.map { it.table }.filter { it != "feed_items" })
            assertEquals(2, pages.sumOf { p -> p.changes.count { it.table == "subscriptions" } })
            pipe.cut()
        }
        assertEquals(FEED_ROWS, writes.sum())
        assertEquals(ALL_ROWS, b.feedRows())
        assertEquals("New", b.library.db.subscriptions().list().single().name)
        assertEquals(a.store.lastSeq(), b.cursor())
    }

    @Test fun aConnectionDroppedBeforeTheParentsOwnTurnKeepsTheRowsStoredByThen() = runTest {
        val written = SavepointCounter("INSERT INTO \"feed_items\"")
        val (a, b) = pair(b = Side("b", peer = "a", db = written.database()))
        followThenRename(a)
        val writes = written.count {
            val cutting = Pipe()
            cutting.cutAtPage(4)
            val (endA, endB) = connect(a, b, cutting)
            assertNull(withTimeout(5_000) { endA.await() })
            assertNull(withTimeout(5_000) { endB.await() })
            val third = cutting.fromA.pages()[2]
            assertEquals(3 * SMALL_PAGE, b.feedRows().size)
            assertEquals(third.upTo, b.cursor())

            val again = Pipe()
            connect(a, b, again)
            b.awaitCaughtUp()
            assertEquals(listOf(third.upTo), again.fromB.filterIsInstance<Message.Pull>().map { it.after })
            again.cut()
        }
        assertEquals(FEED_ROWS, writes.sum())
        assertEquals(ALL_ROWS, b.feedRows())
        assertEquals(a.store.lastSeq(), b.cursor())
    }

    @Test fun aReceiverOfAnOlderVersionTakesTheParentAheadOfItsRows() = runTest {
        val (a, b) = pair()
        followThenRename(a)
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        pipe.cut()

        val old = Side("b", peer = "a")
        old.store.start("b")
        var carried = emptyList<Change>()
        for (page in pipe.fromA.pages()) {
            // why: what versions before this one do with a page: every held row again, and the cursor before the first of them
            carried = old.store.apply(carried + page.changes, last = !page.more).held
            assertEquals(emptyList(), carried)
        }
        assertEquals(ALL_ROWS, old.feedRows())
        assertEquals("New", old.library.db.subscriptions().list().single().name)
    }

    @Test fun rowsWaitingForAParentAnOlderVersionSendsLastAreWrittenTwice() = runTest {
        val written = SavepointCounter("INSERT INTO \"feed_items\"")
        val (a, b) = pair(b = Side("b", peer = "a", db = written.database()))
        followThenRename(a)
        val pages = a.pagesOfAnOlderVersion()
        val writes = written.count {
            val dropped = Pipe()
            val end = with(b) { run(dropped.b) }
            pages.dropLast(1).forEach { dropped.a.send(it) }
            dropped.cut()
            assertNull(withTimeout(5_000) { end.await() })
        }
        assertEquals(pages.dropLast(1).sumOf { p -> p.changes.count { it.table == "feed_items" } }, writes.sum())
        assertEquals(emptySet(), b.feedRows())
        // why: the waiting rows are only in memory, so the next session has to get them again
        assertTrue(b.cursor() < pages.first().changes.first { it.table == "feed_items" }.seq)

        val again = written.count {
            val pipe = Pipe()
            with(b) { run(pipe.b) }
            pages.forEach { pipe.a.send(it) }
            b.awaitCaughtUp()
            pipe.cut()
        }
        assertTrue(again.sum() <= 2 * FEED_ROWS, again.toString())
        assertEquals(ALL_ROWS, b.feedRows())
        assertEquals(pages.last().upTo, b.cursor())
    }

    @Test fun aWaitingRowIsWrittenWithThePageThatBringsItsParent() = runTest {
        val (a, b) = pair()
        followThenRename(a)
        val pages = a.pagesOfAnOlderVersion()
        val pipe = Pipe()
        with(b) { run(pipe.b) }
        // why: every page says more, so only the parent's arrival can let the rows in
        pages.forEach { pipe.a.send(it.copy(more = true)) }
        withTimeout(5_000) { b.library.db.sync().observePeers().first { peers -> peers.any { it.deviceId == "a" && it.cursor == pages.last().upTo } } }
        assertEquals(ALL_ROWS, b.feedRows())
        pipe.cut()
    }

    @Test fun aParentDeletedBeforeItArrivedTakesItsWaitingRowsAlong() = runTest {
        val (a, b) = pair()
        followThenRename(a)
        val rows = a.pagesOfAnOlderVersion().dropLast(1).map { it.copy(more = true) }
        a.library.db.subscriptions().delete("yt", "c")
        val deletions = a.store.after(0, "b", limit = 1_000)
        assertTrue(deletions.any { it.table == "subscriptions" && it.deleted })
        val pipe = Pipe()
        with(b) { run(pipe.b) }
        rows.forEach { pipe.a.send(it) }
        pipe.a.send(Message.Changes(deletions, more = false, upTo = deletions.last().seq))
        b.awaitCaughtUp()
        assertEquals(emptySet(), b.feedRows())
        assertEquals(emptyList(), b.subscriptions())
        assertEquals(a.store.lastSeq(), b.cursor())
        pipe.cut()
    }

    @Test fun rowsWhoseParentTypeIsOffAreWrittenOnceAndComeAgainWhenItIsTurnedOnInTheMiddle() = runTest {
        val written = SavepointCounter("INSERT INTO \"feed_items\"")
        val (a, b) = pair(b = Side("b", peer = "a", db = written.database()))
        b.selection = without(SyncType.SUBSCRIPTIONS)
        followThenRename(a)
        val whole = written.count {
            val cutting = Pipe()
            cutting.cutAtPage(4)
            val (endA, endB) = connect(a, b, cutting)
            assertNull(withTimeout(5_000) { endA.await() })
            assertNull(withTimeout(5_000) { endB.await() })
        }
        assertEquals(3 * SMALL_PAGE, whole.sum())
        assertTrue(b.cursor() < a.store.after(0, "b", limit = 1_000).first { it.table == "feed_items" }.seq)

        val subscriptions = SyncType.SUBSCRIPTIONS.tables.toSet()
        b.selection = Selection.ALL.copy(refetch = subscriptions, refetchTypes = setOf(SyncType.SUBSCRIPTIONS))
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        again.cut()
        assertEquals(ALL_ROWS, b.feedRows())
        assertEquals(a.store.lastSeq(), b.cursor())
    }

    @Test fun aReceiverWithoutTheParentTypeEndsWithNoRowsAndThePeerKeepsItsOwn() = runTest {
        val written = SavepointCounter("INSERT INTO \"feed_items\"")
        val (a, b) = pair(b = Side("b", peer = "a", db = written.database()))
        b.selection = without(SyncType.SUBSCRIPTIONS)
        followThenRename(a)
        val writes = written.count {
            val pipe = Pipe()
            connect(a, b, pipe)
            b.awaitCaughtUp()
            pipe.cut()
        }
        assertEquals(FEED_ROWS, writes.sum())
        assertEquals(emptySet(), b.feedRows())
        assertEquals(ALL_ROWS, a.feedRows())
        assertTrue(b.cursor() >= a.store.after(0, "b", limit = 1_000).last { it.table == "feed_items" }.seq)
    }

    /** Runs [action] on the sending side once its first page has gone out. */
    private fun Pipe.afterFirstPageFromA(action: suspend () -> Unit): MessageChannel = object : MessageChannel by a {
        var done = false
        override suspend fun send(m: Message) {
            a.send(m)
            if (m is Message.Changes && !done) {
                done = true
                action()
            }
        }
    }

    @Test fun aParentEditedAfterItWentAheadArrivesEdited() = runTest {
        val (a, b) = pair()
        followThenRename(a)
        val pipe = Pipe()
        with(a) { run(pipe.afterFirstPageFromA { library.db.subscriptions().upsert(Subscription("yt", "c", "Newest")) }) }
        with(b) { run(pipe.b) }
        b.awaitCaughtUp()
        withTimeout(5_000) { b.library.db.subscriptions().observe().first { subs -> subs.singleOrNull()?.name == "Newest" } }
        assertEquals("subscriptions", pipe.fromA.pages().first().changes.first().table)
        assertEquals(ALL_ROWS, b.feedRows())
        pipe.cut()
    }

    @Test fun aParentDeletedAfterItWentAheadTakesItsRowsAlong() = runTest {
        val (a, b) = pair()
        followThenRename(a)
        val pipe = Pipe()
        with(a) { run(pipe.afterFirstPageFromA { library.db.subscriptions().delete("yt", "c") }) }
        with(b) { run(pipe.b) }
        b.awaitCaughtUp()
        withTimeout(5_000) { b.library.db.feed().observeCount().first { it == 0 } }
        withTimeout(5_000) { b.library.db.subscriptions().observe().first { it.isEmpty() } }
        pipe.cut()
        assertEquals(emptySet(), a.feedRows())
    }

    @Test fun theProgressCountsAParentSentAheadOnce() = runTest {
        val (a, b) = pair()
        followThenRename(a)
        val counts = java.util.concurrent.CopyOnWriteArrayList<Pair<Long, Long>>()
        val pipe = Pipe()
        with(a) { run(pipe.a) }
        val receiver = async {
            SyncSession(b.store, b.library.db.sync(), b.library.clock, b.playback, pageSize = SMALL_PAGE)
                .run(pipe.b, "a", Selection.ALL, onCaughtUp = { b.caughtUp.trySend(Unit) }, onIncoming = { received, remaining -> counts += received to remaining })
        }
        b.awaitCaughtUp()
        pipe.cut()
        receiver.await()
        val total = a.store.after(0, "b", limit = 1_000).size.toLong()
        assertEquals(setOf(total), counts.map { it.first + it.second }.toSet())
    }

    private fun entry(playlist: Long, id: String, position: Int) = PlaylistEntry(playlist, "yt", id, ContentType.VIDEO, id, "u", position = position, addedAtMillis = 1)

    private suspend fun Side.itemIds() = library.db.playlists().listEntries().map { it.itemId }.toSet()

    /** Both made a playlist "Mix"; [a]'s has the greater id, so it is the one a merge deletes, and it is logged behind its items. */
    private suspend fun renamedMixOnBoth(a: Side, b: Side) {
        b.library.db.playlists().insert(Playlist(id = 1, name = "Mix"))
        b.library.db.playlists().insertEntry(entry(1, "b0", 0))
        a.library.db.playlists().insert(Playlist(id = 2, name = "Old"))
        repeat(8) { a.library.db.playlists().insertEntry(entry(2, "a$it", it)) }
        a.library.db.playlists().rename(2, "Mix")
    }

    /** Connects the two until neither has anything new for the other. */
    private suspend fun CoroutineScope.settle(a: Side, b: Side) = repeat(4) {
        val pipe = Pipe()
        connect(a, b, pipe)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        pipe.cut()
    }

    @Test fun aRenamedPlaylistIsNotMergedWithOnlySomeOfItsItemsAfterARestart() = runTest {
        val (a, b) = pair()
        renamedMixOnBoth(a, b)
        dropAtPage(2, a, b)
        b.store.start("b")
        settle(a, b)
        val all = List(8) { "a$it" }.toSet() + "b0"
        assertEquals(all, a.itemIds())
        assertEquals(all, b.itemIds())
        assertEquals(listOf("b0") + List(8) { "a$it" }, a.library.db.playlists().entries(1).map { it.itemId })
        assertEquals(listOf("b0") + List(8) { "a$it" }, b.library.db.playlists().entries(1).map { it.itemId })
    }

    @Test fun aRenamedPlaylistIsNotMergedWithOnlySomeOfItsItemsByAnotherPeersBatch() = runTest {
        val (a, b) = pair()
        renamedMixOnBoth(a, b)
        dropAtPage(2, a, b)
        b.store.apply(listOf(Change("history", """["yt","none"]""", 5, "c", deleted = true, seq = 1)))
        settle(a, b)
        val all = List(8) { "a$it" }.toSet() + "b0"
        assertEquals(all, a.itemIds())
        assertEquals(all, b.itemIds())
        assertEquals(listOf("b0") + List(8) { "a$it" }, a.library.db.playlists().entries(1).map { it.itemId })
        assertEquals(listOf("b0") + List(8) { "a$it" }, b.library.db.playlists().entries(1).map { it.itemId })
    }

    @Test fun aGroupLoggedBehindItsChannelsArrivesWithAllOfThem() = runTest {
        val (a, b) = pair()
        a.add(ids(8))
        a.library.db.groups().insert(Group(id = 2, name = "Old", position = 0))
        a.library.db.groups().addMembers(ids(8).map { GroupMember(2, "yt", it) })
        // why: each channel has two parents, the group and its subscription, and both are now logged behind it
        a.library.db.groups().update(listOf(Group(id = 2, name = "Music", position = 1)))
        ids(8).forEach { a.library.db.subscriptions().upsert(Subscription("yt", it, "new $it")) }
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        assertTrue(pipe.fromA.pages().first().changes.none { it.table == "user_groups" })
        assertEquals("Music", b.library.db.groups().list().single().name)
        assertEquals(ids(8), b.library.db.groups().membersOf(2).map { it.creatorId }.sorted())
        assertEquals(a.store.lastSeq(), b.cursor())
        pipe.cut()
    }

    /** Connects the two and drops the connection when [a]'s [page]th page would go, before any of [b]'s own changes reached [a]. */
    private suspend fun CoroutineScope.dropAtPage(page: Int, a: Side, b: Side) {
        val cutting = Pipe()
        cutting.cutAtPage(page)
        cutting.relayFromB = { m -> if (m is Message.Changes) emptyList() else listOf(m) }
        val (endA, endB) = connect(a, b, cutting)
        assertNull(withTimeout(5_000) { endA.await() })
        assertNull(withTimeout(5_000) { endB.await() })
    }

    private suspend fun Side.items() = library.db.playlists().listEntries().map { it.playlistId to it.itemId }.toSet()

    /** Both made a playlist "Mix": [b]'s has the smaller id, so it is the one that stays, and [a]'s has more items than fit a page. */
    private suspend fun mixOnBoth(a: Side, b: Side) {
        b.library.db.playlists().insert(Playlist(id = 1, name = "Mix"))
        b.library.db.playlists().insertEntry(entry(1, "b0", 0))
        a.library.db.playlists().insert(Playlist(id = 2, name = "Mix"))
        repeat(8) { a.library.db.playlists().insertEntry(entry(2, "a$it", it)) }
    }

    private val merged = (List(8) { "a$it" } + "b0").map { 1L to it }.toSet()

    /** The items of the playlist that stays, in order: its own, then the other's. */
    private val mergedOrder = listOf("b0") + List(8) { "a$it" }

    private suspend fun Side.order() = library.db.playlists().entries(1).map { it.itemId }

    @Test fun aRestartInTheMiddleOfASameNamedPlaylistKeepsItsItems() = runTest {
        val (a, b) = pair()
        mixOnBoth(a, b)
        dropAtPage(2, a, b)
        assertEquals(setOf(1L to "b0", 2L to "a0", 2L to "a1"), b.items())
        b.store.start("b")
        assertEquals(setOf(1L to "b0", 1L to "a0", 1L to "a1"), b.items())
        settle(a, b)
        assertEquals(merged, a.items())
        assertEquals(merged, b.items())
        assertEquals(mergedOrder, a.order())
        assertEquals(mergedOrder, b.order())
    }

    @Test fun anotherPeersBatchInTheMiddleOfASameNamedPlaylistKeepsItsItems() = runTest {
        val (a, b) = pair()
        mixOnBoth(a, b)
        dropAtPage(2, a, b)
        b.store.apply(listOf(Change("history", """["yt","none"]""", 5, "c", deleted = true, seq = 1)))
        assertEquals(setOf(1L to "b0", 1L to "a0", 1L to "a1"), b.items())
        settle(a, b)
        assertEquals(merged, a.items())
        assertEquals(merged, b.items())
        assertEquals(mergedOrder, a.order())
        assertEquals(mergedOrder, b.order())
    }

    @Test fun anItemTakenOutAfterTheMergeStaysOut() = runTest {
        val (a, b) = pair()
        mixOnBoth(a, b)
        dropAtPage(2, a, b)
        b.store.start("b")
        b.library.db.playlists().deleteEntry(1, "yt", "a0")
        settle(a, b)
        assertEquals(merged - (1L to "a0"), a.items())
        assertEquals(merged - (1L to "a0"), b.items())
        assertEquals(mergedOrder - "a0", a.order())
        assertEquals(mergedOrder - "a0", b.order())
    }

    @Test fun aSurvivorEditedAfterTheMergeStillTakesTheItems() = runTest {
        val (a, b) = pair()
        mixOnBoth(a, b)
        dropAtPage(2, a, b)
        b.store.start("b")
        // why: the playlist that stays is now logged behind the deletion of the other
        b.library.db.playlists().rename(1, "MIX")
        settle(a, b)
        assertEquals(merged, a.items())
        assertEquals(merged, b.items())
        assertEquals(mergedOrder, a.order())
        assertEquals(mergedOrder, b.order())
    }

    @Test fun aPlaylistDeletedAfterTheMergeLeavesNothingBehind() = runTest {
        val (a, b) = pair()
        a.library.db.playlists().insert(Playlist(id = 2, name = "Mix"))
        a.library.db.playlists().insertEntry(entry(2, "a0", 0))
        b.library.db.playlists().insert(Playlist(id = 1, name = "Mix"))
        a.store.apply(b.store.after(0, "a"), last = false)
        b.store.apply(a.store.after(0, "b"))
        b.library.db.playlists().delete(1)
        settle(a, b)
        for (side in listOf(a, b)) assertEquals(emptyList(), side.library.db.playlists().list())
    }

    @Test fun aRestartInTheMiddleOfASameNamedGroupKeepsItsChannels() = runTest {
        val (a, b) = pair()
        b.library.db.groups().insert(Group(id = 1, name = "Music", position = 0))
        a.add(ids(8))
        a.library.db.groups().insert(Group(id = 2, name = "music", position = 0))
        ids(8).forEach { a.library.db.groups().addMembers(listOf(GroupMember(2, "yt", it))) }
        a.library.db.groups().addBans(listOf(GroupBan(2, "yt", "s7")))
        dropAtPage(5, a, b)
        assertEquals(3, b.library.db.groups().membersOf(2).size)
        b.store.start("b")
        settle(a, b)
        for (side in listOf(a, b)) {
            assertEquals(listOf(1L), side.library.db.groups().list().map { it.id })
            assertEquals(ids(8), side.library.db.groups().membersOf(1).map { it.creatorId }.sorted())
            assertEquals(listOf("s7"), side.library.db.groups().bansOf(1).map { it.creatorId })
        }
    }

    @Test fun aRestartInTheMiddleOfASameNamedFolderKeepsItsPlaylists() = runTest {
        val (a, b) = pair()
        b.library.db.playlists().insertFolder(PlaylistFolder(id = 1, name = "Shows"))
        repeat(8) { a.library.db.playlists().insert(Playlist(id = 10L + it, name = "P$it")) }
        a.library.db.playlists().insertFolder(PlaylistFolder(id = 2, name = "Shows"))
        repeat(8) { a.library.db.playlists().insertFolderMembers(listOf(PlaylistFolderMember(2, 10L + it))) }
        dropAtPage(5, a, b)
        assertEquals(3, b.library.db.playlists().listFolderMembers().size)
        b.store.start("b")
        settle(a, b)
        for (side in listOf(a, b)) {
            assertEquals(listOf(1L), side.library.db.playlists().listFolders().map { it.id })
            assertEquals(List(8) { PlaylistFolderMember(1, 10L + it) }.toSet(), side.library.db.playlists().listFolderMembers().toSet())
        }
    }

    @Test fun aPlaylistDeletedOnAPeerGoesWithItsItemsWhateverPageSaysSo() = runTest {
        val (a, b) = pair()
        mixOnBoth(a, b)
        settle(a, b)
        a.library.db.playlists().delete(1)
        repeat(8) { a.watch("h$it") }
        settle(a, b)
        for (side in listOf(a, b)) {
            assertEquals(emptyList(), side.library.db.playlists().list())
            assertEquals(emptySet(), side.items())
            assertEquals(8, side.watched().size)
        }
        assertEquals(a.store.after(0, "b", limit = 1_000).last().seq, b.cursor())
    }

    @Test fun aDuplicatedPageChangesNothing() = runTest {
        val (a, b) = pair()
        a.add(ids(8))
        b.add("mine")
        val pipe = Pipe()
        pipe.relayFromA = { m -> if (m is Message.Changes) listOf(m, m) else listOf(m) }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        assertEquals((ids(8) + "mine").sorted(), b.subscriptions())
        assertEquals(a.store.after(0, "b", limit = 1_000).last().seq, b.cursor())
        pipe.cut()
    }

    @Test fun changesAndPlaybackKeepFlowWhileConnected() = runTest {
        val clock = AtomicLong(System.currentTimeMillis())
        val (a, b) = pair(Side("a", peer = "b", now = clock), Side("b", peer = "a", now = clock))
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()

        a.add("live")
        withTimeout(5_000) { while ("live" !in b.subscriptions()) b.caughtUp.receive() }
        val playing = RemotePlayback("a", "A", WireItem("yt", "v", ContentType.VIDEO, "V", "u"), 1_000, playing = true, atMillis = 1)
        a.playback.value = playing
        assertEquals(
            playing,
            withTimeout(5_000) {
                var r = b.remote.receive()
                while (r == null) r = b.remote.receive()
                r
            },
        )
        pipe.cut()
    }

    @Test fun aPlaybackArrivesDatedByItsAgeOnTheReceiversClock() = runTest {
        val real = System.currentTimeMillis()
        val bClock = AtomicLong(real)
        val aClock = AtomicLong(real + HOUR)
        val (a, b) = pair(Side("a", peer = "b", now = aClock), Side("b", peer = "a", now = bClock))
        a.playback.value = RemotePlayback("a", "A", WireItem("yt", "v", ContentType.VIDEO, "V", "u"), 60_000, playing = false, atMillis = aClock.get() - WEEK)
        val pipe = Pipe()
        connect(a, b, pipe)
        val received = withTimeout(5_000) {
            var r = b.remote.receive()
            while (r == null) r = b.remote.receive()
            r
        }
        assertEquals(bClock.get() - WEEK, received.atMillis)
        assertEquals(WEEK, pipe.fromA.filterIsInstance<Message.Now>().first { it.state != null }.ageMillis)
        pipe.cut()
    }

    @Test fun aNowWithoutAgeIsDatedOnArrival() = runTest {
        val real = System.currentTimeMillis()
        val bClock = AtomicLong(real)
        val aClock = AtomicLong(real + HOUR)
        val (a, b) = pair(Side("a", peer = "b", now = aClock), Side("b", peer = "a", now = bClock))
        a.playback.value = RemotePlayback("a", "A", WireItem("yt", "v", ContentType.VIDEO, "V", "u"), 60_000, playing = false, atMillis = aClock.get() - WEEK)
        val pipe = Pipe()
        pipe.relayFromA = { m -> listOf(if (m is Message.Now) m.copy(ageMillis = null) else m) }
        connect(a, b, pipe)
        val received = withTimeout(5_000) {
            var r = b.remote.receive()
            while (r == null) r = b.remote.receive()
            r
        }
        assertEquals(bClock.get(), received.atMillis)
        pipe.cut()
    }

    @Test fun aByeEndsTheSessionWithItsReason() = runTest {
        val (a, _) = pair()
        a.add("kept here")
        val pipe = Pipe()
        val end = with(a) { run(pipe.a) }
        pipe.b.send(Message.Bye(BYE_NOT_PAIRED))
        assertEquals(BYE_NOT_PAIRED, withTimeout(5_000) { end.await() })
        pipe.cut()
    }

    @Test fun aByeStillArrivesWhenSendingFails() = runTest {
        val (a, _) = pair()
        a.add("kept here")
        var received = false
        val ch = object : MessageChannel {
            override suspend fun send(m: Message) = throw IOException("broken pipe")
            override suspend fun receive(): Message? = if (!received) {
                received = true
                Message.Bye(BYE_NOT_PAIRED)
            } else {
                null
            }
            override fun close() {}
        }
        val result = withTimeout(5_000) { with(a) { run(ch) }.await() }
        assertEquals(BYE_NOT_PAIRED, result)
    }

    @Test fun aTypeThatIsOffIsNeitherSentNorApplied() = runTest {
        val (a, b) = pair()
        a.selection = without(SyncType.HISTORY)
        b.selection = without(SyncType.SUBSCRIPTIONS)
        a.add("sa")
        a.watch("ha")
        b.add("sb")
        b.watch("hb")
        val pipe = Pipe()
        connect(a, b, pipe)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        val sent = (pipe.fromA + pipe.fromB).filterIsInstance<Message.Changes>().flatMap { it.changes }.map { it.table }
        assertTrue(sent.none { it == "history" || it == "subscriptions" }, sent.toString())
        assertEquals(listOf("sa"), a.subscriptions())
        assertEquals(listOf("sb"), b.subscriptions())
        assertEquals(listOf("ha"), a.watched())
        assertEquals(listOf("hb"), b.watched())
        pipe.cut()
    }

    @Test fun aTableTheReceiverDoesNotTakeIsDroppedEvenWhenSent() = runTest {
        val (a, b) = pair()
        b.selection = without(SyncType.HISTORY)
        a.watch("ha")
        a.add("sa")
        val history = a.store.after(0, "b", limit = 1_000).filter { it.table in HISTORY }
        val pipe = Pipe()
        pipe.relayFromA = { m -> if (m is Message.Changes && !m.more) listOf(m.copy(changes = m.changes + history)) else listOf(m) }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        assertEquals(listOf("sa"), b.subscriptions())
        assertEquals(emptyList(), b.watched())
        pipe.cut()
    }

    @Test fun turningATypeBackOnPullsItInFullAndSendsWhatChangedMeanwhile() = runTest {
        val (a, b) = pair()
        b.selection = without(SyncType.HISTORY)
        a.watch("old")
        a.watch("both", at = 1_000)
        a.add("s1")
        val first = Pipe()
        connect(a, b, first)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        first.cut()
        assertEquals(emptyList(), b.watched())
        val cursor = b.cursor()
        assertTrue(a.store.after(0, "b", limit = 1_000).filter { it.table in HISTORY }.all { it.seq <= cursor })

        b.watch("mine")
        b.watch("both", at = 9_000)
        b.store.renumber(HISTORY)
        b.selection = Selection.ALL.copy(refetch = HISTORY)
        val again = Pipe()
        connect(a, b, again)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        assertTrue(again.fromB.filterIsInstance<Message.Pull>().single().full.containsAll(HISTORY))
        assertEquals(listOf("both", "mine", "old"), b.watched())
        assertEquals(listOf("both", "mine", "old"), a.watched())
        // why: B's edit of "both" came later, so last writer wins keeps it on both sides
        assertEquals(9_000, checkNotNull(a.library.db.history().get("yt", "both")).lastWatchedAtMillis)
        assertEquals(9_000, checkNotNull(b.library.db.history().get("yt", "both")).lastWatchedAtMillis)
        again.cut()
    }

    @Test fun handoffOffSendsNoPlaybackAndIgnoresThePeers() = runTest {
        val (a, b) = pair()
        a.selection = without(SyncType.HANDOFF)
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u")
        a.playback.value = RemotePlayback("a", "A", item, 1_000, playing = true, atMillis = 1)
        b.playback.value = RemotePlayback("b", "B", item, 2_000, playing = true, atMillis = 1)
        a.add("still syncs")
        val pipe = Pipe()
        val bSaidNow = pipe.seenFromB { it is Message.Now }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        bSaidNow.await()
        assertTrue(pipe.fromA.filterIsInstance<Message.Now>().all { it.state == null })
        assertNull(a.remote.tryReceive().getOrNull())
        assertEquals(listOf("still syncs"), b.subscriptions())
        pipe.cut()
    }

    @Test fun pausedExchangesNothingAndResumesFromTheCursor() = runTest {
        val (a, b) = pair()
        a.selection = Selection.PAUSED
        a.add("x")
        b.add("y")
        a.playback.value = RemotePlayback("a", "A", WireItem("yt", "v", ContentType.VIDEO, "V", "u"), 1_000, playing = true, atMillis = 1)
        val paused = Pipe()
        connect(a, b, paused)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        assertTrue((paused.fromA + paused.fromB).filterIsInstance<Message.Changes>().all { it.changes.isEmpty() })
        assertTrue(paused.fromA.filterIsInstance<Message.Now>().all { it.state == null })
        assertEquals(listOf("x"), a.subscriptions())
        assertEquals(listOf("y"), b.subscriptions())
        paused.cut()

        a.selection = Selection.ALL
        val resumed = Pipe()
        connect(a, b, resumed)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        assertEquals(listOf("x", "y"), a.subscriptions())
        assertEquals(listOf("x", "y"), b.subscriptions())
        resumed.cut()
    }

    @Test fun matchingHellosAreReady() = runTest {
        val pipe = Pipe()
        val other = async { greet(pipe.b, Message.Hello("B", dbVersion = 20)) }
        assertIs<Greeting.Ready>(greet(pipe.a, Message.Hello("A", dbVersion = 20)))
        assertEquals("A", assertIs<Greeting.Ready>(other.await()).hello.name)
    }

    @Test fun anotherDatabaseVersionSaysWhichDeviceToUpdate() = runTest {
        val pipe = Pipe()
        val older = async { greet(pipe.b, Message.Hello("Old", dbVersion = 19)) }
        val newer = greet(pipe.a, Message.Hello("New", dbVersion = 20))
        assertEquals(PeerProblem.UPDATE_PEER, assertIs<Greeting.Mismatch>(newer).problem)
        assertEquals(PeerProblem.UPDATE_THIS, assertIs<Greeting.Mismatch>(older.await()).problem)
        assertEquals(Message.Bye(BYE_VERSION), pipe.fromA.last())
        assertEquals(Message.Bye(BYE_VERSION), pipe.fromB.last())
    }

    @Test fun anotherProtocolIsAMismatchToo() = runTest {
        val pipe = Pipe()
        val other = async { greet(pipe.b, Message.Hello("B", dbVersion = 20, protocol = SYNC_PROTOCOL + 1)) }
        assertIs<Greeting.Mismatch>(greet(pipe.a, Message.Hello("A", dbVersion = 20)))
        assertIs<Greeting.Mismatch>(other.await())
    }

    @Test fun aChangeFromAClockTwoDaysAheadHoldsTheCursorAndArrivesOnceTheClockCatchesUp() = runTest {
        val a = Side("a", peer = "b")
        val real = a.now.get()
        val day = 24L * 60 * 60 * 1000
        val (_, b) = pair(a)
        b.library.db.sync().let { it.putState(checkNotNull(it.state()).copy(clock = real + 2 * day)) }
        b.add("x")
        val pipe = Pipe()
        val (da, db) = connect(a, b, pipe)
        a.awaitCaughtUp()
        assertTrue(a.cursor() < b.store.lastSeq())
        assertEquals(emptyList(), a.subscriptions())
        assertEquals(true, a.clockAhead.last())
        pipe.cut()
        withTimeout(5_000) {
            da.await()
            db.await()
        }
        a.now.set(real + 3 * day)
        // why: runTest waits for every child, so the second connection must be cut too
        val again = Pipe()
        connect(a, b, again)
        a.awaitCaughtUp()
        assertEquals(listOf("x"), a.subscriptions())
        assertEquals(b.store.lastSeq(), a.cursor())
        assertEquals(false, a.clockAhead.last())
        again.cut()
    }

    @Test fun aFreshPeerReceivesEveryPlaylistWithItsItemsAndFolders() = runTest {
        val a = Side("a", peer = "b")
        val b = Side("b", peer = "a")
        val old = a.library.playlistRepository.createPlaylist("Old")
        for (v in listOf("o1", "o2", "o3", "o4")) a.library.playlistRepository.addToPlaylist(old, video(v))
        b.library.playlistRepository.addToPlaylist(b.library.playlistRepository.createPlaylist("Fresh"), video("b1"))
        pair(a, b)
        val shows = a.library.playlistRepository.createFolder("Shows")
        val fresh = a.library.playlistRepository.createPlaylist("Fresh")
        a.library.playlistRepository.addToPlaylist(fresh, video("f1"))
        a.library.playlistRepository.addToPlaylist(fresh, video("f2"))
        a.library.playlistRepository.setInFolder(shows, old, true)
        a.library.playlistRepository.setInFolder(shows, fresh, true)
        // why: the playlist's entry now comes after its items and its folder membership, so children arrive before their parent
        a.library.playlistRepository.renamePlaylist(old, "Old one")
        a.library.db.playlists().insertExclusions(listOf(SmartExclusion(fresh, "yt", "x")))
        a.library.bookmarkRepository.add(video("bm"), 5_000)
        stripLog(a, "playlist_items", "bookmarks")

        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        // why: the same-named merge (ADR 0007) travels back and forth, so B settles after more than one batch
        withTimeout(10_000) {
            while (b.userPlaylists().count { it.name == "Fresh" } != 1 || b.entries("Fresh").size != 3 || b.library.db.playlists().listFolderMembers().size != 2) b.caughtUp.receive()
        }
        assertEquals(setOf("Old one", "Fresh"), b.userPlaylists().map { it.name }.toSet())
        assertEquals(2, b.userPlaylists().size)
        assertEquals(listOf("o1", "o2", "o3", "o4"), b.entries("Old one"))
        assertEquals(setOf("f1", "f2", "b1"), b.entries("Fresh").toSet())
        assertTrue(b.library.db.playlists().listEntries().all { it.thumbnails.isEmpty() })
        val folder = b.library.db.playlists().listFolders().single { it.name == "Shows" }
        assertEquals(b.userPlaylists().map { it.id }.toSet(), b.library.db.playlists().listFolderMembers().filter { it.folderId == folder.id }.map { it.playlistId }.toSet())
        val freshOnB = b.userPlaylists().single { it.name == "Fresh" }.id
        assertTrue(SmartExclusion(freshOnB, "yt", "x") in b.library.db.playlists().listExclusions())
        assertEquals(listOf("bm"), b.library.db.bookmarks().list().map { it.itemId })
        pipe.cut()
    }

    @Test fun aPairedPeerThatSkippedStaleRowsGetsThemOnceTheSenderReinstalls() = runTest {
        val (a, b) = pair()
        val mix = a.library.playlistRepository.createPlaylist("Mix")
        for (v in listOf("v1", "v2", "v3", "v4")) a.library.playlistRepository.addToPlaylist(mix, video(v))
        stripLog(a, "playlist_items")
        val first = Pipe()
        connect(a, b, first)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        first.cut()

        // why: as under the old code, which rejected these rows and let the cursor pass them
        b.library.db.useWriterConnection {
            it.execSQL("DELETE FROM playlist_items")
            it.execSQL("DELETE FROM sync_log WHERE tbl = 'playlist_items'")
        }
        val triggers = a.library.db.useWriterConnection { c ->
            c.usePrepared("SELECT name FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'sync\\_playlist\\_items\\_%' ESCAPE '\\'") { st ->
                buildList { while (st.step()) add(st.getText(0)) }
            }
        }
        assertTrue(triggers.isNotEmpty())
        a.library.db.useWriterConnection { c -> for (t in triggers) c.execSQL("DROP TRIGGER \"$t\"") }
        a.store.start("a")

        val again = Pipe()
        connect(a, b, again)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        assertEquals(listOf("v1", "v2", "v3", "v4"), b.entries("Mix"))
        again.cut()
    }

    @Test fun aFullPullAlsoSendsTheReceiversOwnRows() = runTest {
        val (a, b) = pair()
        b.add("s1")
        val first = Pipe()
        connect(a, b, first)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        first.cut()

        b.selection = Selection.ALL.copy(refetch = SyncType.SUBSCRIPTIONS.tables.toSet())
        val again = Pipe()
        connect(a, b, again)
        a.awaitCaughtUp()
        b.awaitCaughtUp()
        val sent = again.fromA.pages().filter { it.fullTable == "subscriptions" }.flatMap { it.changes }
        assertTrue(sent.any { it.pk == """["yt","s1"]""" && it.device == "b" })
        assertEquals(listOf("s1"), b.subscriptions())
        again.cut()
    }
}
