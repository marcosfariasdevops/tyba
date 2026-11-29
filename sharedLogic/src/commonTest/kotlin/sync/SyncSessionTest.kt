package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deleteGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.externalIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeFromMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.renameMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.renamePlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setGroupMediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SMALL_PAGE = 3

private class Side(
    val id: String,
    val peer: String,
    val idle: MutableStateFlow<Boolean> = MutableStateFlow(false),
    val pingEveryMillis: Long = PING_EVERY_MILLIS,
    val idleFlushEveryMillis: Long = IDLE_FLUSH_EVERY_MILLIS,
    val now: () -> Long = { System.currentTimeMillis() },
) {
    val library: Library = testLibrary()
    val store = SyncStore(library.db, clock = now)
    val clockAhead = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
    val playback = MutableStateFlow<RemotePlayback?>(null)
    val caughtUp = Channel<Unit>(Channel.UNLIMITED)
    val fullPages = java.util.concurrent.CopyOnWriteArrayList<Pair<String, Long>>()
    val remote = Channel<RemotePlayback?>(Channel.UNLIMITED)
    var selection = Selection.ALL

    fun CoroutineScope.run(channel: MessageChannel): Deferred<String?> = async {
        while (caughtUp.tryReceive().isSuccess) continue
        SyncSession(store, library.db.sync(), library.clock, playback, pageSize = SMALL_PAGE, pingEveryMillis = pingEveryMillis, idle = idle, idleFlushEveryMillis = idleFlushEveryMillis)
            .run(channel, peer, selection, onCaughtUp = { caughtUp.trySend(Unit) }, onRemote = { remote.trySend(it) }, onClockAhead = { clockAhead += it }, onFullPage = { table, seq -> fullPages += table to seq })
    }

    suspend fun awaitCaughtUp() = withTimeout(5_000) { caughtUp.receive() }
    suspend fun cursor() = library.db.sync().peer(peer)!!.cursor
    suspend fun subscriptions() = library.db.subscriptions().list().map { it.creatorId }.sorted()
    suspend fun add(vararg ids: String) = ids.forEach { library.db.subscriptions().upsert(Subscription("yt", it, it)) }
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

private fun ids(n: Int) = Array(n) { "s$it" }

private suspend fun until(what: () -> Boolean) = withTimeout(5_000) { while (!what()) delay(20) }

class SyncSessionTest {
    @Test fun bothSidesTellTheirPace() = runBlocking<Unit> {
        val (a, b) = pair()
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        until { Message.Pace(PING_EVERY_MILLIS) in pipe.fromA && Message.Pace(PING_EVERY_MILLIS) in pipe.fromB }
        pipe.cut()
    }

    @Test fun goingIdleSendsTheIdlePace() = runBlocking<Unit> {
        val a = Side("a", peer = "b")
        val (_, b) = pair(a)
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        a.idle.value = true
        until { Message.Pace(IDLE_PING_EVERY_MILLIS) in pipe.fromA }
        pipe.cut()
    }

    @Test fun anIdleSideHoldsItsChangesUntilItIsActiveAgain() = runBlocking<Unit> {
        val a = Side("a", peer = "b", idleFlushEveryMillis = 60_000)
        val (_, b) = pair(a)
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        a.idle.value = true
        until { Message.Pace(IDLE_PING_EVERY_MILLIS) in pipe.fromA }
        a.add("x")
        delay(500)
        assertEquals(emptyList(), b.subscriptions())
        a.idle.value = false
        until { runBlocking { b.subscriptions() } == listOf("x") }
        pipe.cut()
    }

    @Test fun anIdleSideFlushesAfterTheFlushTime() = runBlocking<Unit> {
        val a = Side("a", peer = "b", idleFlushEveryMillis = 300)
        val (_, b) = pair(a)
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        a.idle.value = true
        until { Message.Pace(IDLE_PING_EVERY_MILLIS) in pipe.fromA }
        a.add("x")
        withTimeout(2_000) { while (b.subscriptions() != listOf("x")) delay(20) }
        assertTrue(a.idle.value)
        pipe.cut()
    }

    @Test fun aPaceSetsTheReadTimeout() = runBlocking<Unit> {
        val (a, b) = pair()
        val pipe = Pipe()
        val timeouts = java.util.concurrent.CopyOnWriteArrayList<Int>()
        val inner = pipe.b
        val recording = object : MessageChannel {
            override suspend fun send(m: Message) = inner.send(m)
            override suspend fun receive() = inner.receive()
            override fun close() = inner.close()
            override fun readTimeout(millis: Int) {
                timeouts += millis
            }
        }
        with(a) { run(pipe.a) }
        with(b) { run(recording) }
        until { readTimeoutFor(PING_EVERY_MILLIS) in timeouts }
        pipe.cut()
    }

    @Test fun readTimeoutOutlastsTwoIdlePings() {
        assertTrue(readTimeoutFor(IDLE_PING_EVERY_MILLIS) > 2 * IDLE_PING_EVERY_MILLIS)
    }

    @Test fun aBatchTravelsInPagesAndAppliesOnceTheLastArrives() = runBlocking<Unit> {
        val (a, b) = pair()
        a.add(*ids(8))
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

    @Test fun groupExclusionsTravelAndLeaveWithTheExcludedGroup() = runBlocking<Unit> {
        val (a, b) = pair()
        val study = a.library.createGroup("Study")
        val chill = a.library.createGroup("Chill", rule = GroupRule(setOf(RuleField.NAME), "lofi"), excluded = listOf(study))
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        assertEquals(listOf(GroupExclusion(chill, study)), b.library.db.groups().listExclusions())
        first.cut()

        a.library.deleteGroup(study)
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(emptyList(), b.library.db.groups().listExclusions())
        again.cut()
    }

    @Test fun aMediaLinkMadeOnOneDeviceReachesTheOtherWithItsMembersAndLeavesWithThem() = runBlocking<Unit> {
        val (a, b) = pair()
        a.add("s0", "s1")
        val manga = NewMember(MemberKey("manga.ext", SubscriptionKind.SERIES, "m1"), "The manga", avatar = "av", url = "http://m")
        val id = a.library.newMediaLink(Subscription("yt", "s0", "s0").asMember(), Subscription("yt", "s1", "s1").asMember())
        a.library.addToMediaLink(id, manga)
        a.library.renameMediaLink(id, "Both")
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        val seen = b.library.mediaLinks().first().links.single()
        assertEquals(id, seen.id)
        assertEquals("Both", seen.name)
        assertEquals(listOf("s0", "s1", "m1"), seen.members.map { it.member.refId })
        assertEquals(listOf(true, true, false), seen.members.map { it.followed })
        first.cut()

        a.library.removeFromMediaLink(id, manga.key)
        a.library.removeFromMediaLink(id, MemberKey("yt", SubscriptionKind.CHANNEL, "s1"))
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertTrue(b.library.mediaLinks().first().isEmpty())
        again.cut()
    }

    @Test fun aGroupsTickedMediaLinkReachesTheOtherDeviceAndLeavesWithTheLink() = runBlocking<Unit> {
        val (a, b) = pair()
        a.add("s0", "s1")
        val s0 = Subscription("yt", "s0", "s0")
        val s1 = Subscription("yt", "s1", "s1")
        val link = a.library.newMediaLink(s0.asMember(), s1.asMember())
        val group = a.library.createGroup("G")
        a.library.setGroupMediaLinks(group, setOf(link))
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        assertEquals(setOf(s0.key, s1.key), b.library.groupedSubscriptions().first().membersOf(group).map { it.key }.toSet())
        first.cut()

        a.library.setGroupMediaLinks(group, emptySet())
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(emptyList(), b.library.groupedSubscriptions().first().membersOf(group))
        again.cut()
    }

    @Test fun anExternalIdSetOnOneDeviceReachesTheOtherAndItsRemovalToo() = runBlocking<Unit> {
        val (a, b) = pair()
        a.library.setExternalId("tracked|yt|s0", "mal", "42")
        a.library.setExternalId("tracked|yt|s0", "anilist", "7")
        val first = Pipe()
        connect(a, b, first)
        b.awaitCaughtUp()
        assertEquals(listOf("anilist:7", "mal:42"), b.library.externalIds("tracked|yt|s0").first().map { "${it.scheme}:${it.id}" })
        assertTrue(b.library.externalIds("tracked|yt|s0").first().all { it.origin == ExternalIdOrigin.USER && it.confirmed })
        first.cut()

        a.library.removeExternalId("tracked|yt|s0", "mal")
        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        assertEquals(listOf("anilist"), b.library.externalIds("tracked|yt|s0").first().map { it.scheme })
        again.cut()
    }

    @Test fun aPeerWithNothingNewStillSaysCaughtUp() = runBlocking<Unit> {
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

    @Test fun aRestartResumesFromTheStoredCursor() = runBlocking<Unit> {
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

    @Test fun aDroppedConnectionResumesFromTheLastStoredPage() = runBlocking<Unit> {
        val (a, b) = pair()
        a.add(*ids(10))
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

    @Test fun eachPageIsCommittedOnItsOwn() = runBlocking<Unit> {
        val (a, b) = pair()
        a.add(*ids(10))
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

    @Test fun aFullPullResumesPerTable() = runBlocking<Unit> {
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

    @Test fun aChildBeforeItsParentWaitsForTheNextPage() = runBlocking<Unit> {
        val (a, b) = pair()
        val playlist = a.library.createPlaylist("Mix")
        repeat(5) { a.library.addToPlaylist(playlist, PlayItem("yt", "v$it", ContentType.VIDEO, "V$it", "u$it")) }
        a.library.renamePlaylist(playlist, "Mix 2")
        val all = a.store.after(0, "b", limit = 1_000)
        // why: the rename moves the playlist's log entry behind its entries, so the entries come first and the playlist on page 2
        assertEquals(List(SMALL_PAGE) { "playlist_items" }, all.take(SMALL_PAGE).map { it.table })
        assertTrue(all.indexOfFirst { it.table == "playlists" } >= SMALL_PAGE)

        val cutting = Pipe()
        cutting.cutAtPage(2)
        val (endA, endB) = connect(a, b, cutting)
        assertNull(withTimeout(5_000) { endA.await() })
        assertNull(withTimeout(5_000) { endB.await() })
        assertEquals(emptyList(), b.library.db.playlists().list().map { it.name })
        assertTrue(b.cursor() < all.first().seq)

        val again = Pipe()
        connect(a, b, again)
        b.awaitCaughtUp()
        val mix = b.library.db.playlists().list().single { it.name == "Mix 2" }
        assertEquals(List(5) { "v$it" }.sorted(), b.library.db.playlists().entries(mix.id).map { it.itemId }.sorted())
        assertEquals(a.store.lastSeq(), b.cursor())
        again.cut()
    }

    @Test fun aDuplicatedPageChangesNothing() = runBlocking<Unit> {
        val (a, b) = pair()
        a.add(*ids(8))
        b.add("mine")
        val pipe = Pipe()
        pipe.relayFromA = { m -> if (m is Message.Changes) listOf(m, m) else listOf(m) }
        connect(a, b, pipe)
        b.awaitCaughtUp()
        assertEquals((ids(8) + "mine").sorted(), b.subscriptions())
        assertEquals(a.store.after(0, "b", limit = 1_000).last().seq, b.cursor())
        pipe.cut()
    }

    @Test fun changesAndPlaybackKeepFlowWhileConnected() = runBlocking<Unit> {
        val (a, b) = pair()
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

    @Test fun aByeEndsTheSessionWithItsReason() = runBlocking<Unit> {
        val (a, _) = pair()
        a.add("kept here")
        val pipe = Pipe()
        val end = with(a) { run(pipe.a) }
        pipe.b.send(Message.Bye(BYE_NOT_PAIRED))
        assertEquals(BYE_NOT_PAIRED, withTimeout(5_000) { end.await() })
        pipe.cut()
    }

    @Test fun aTypeThatIsOffIsNeitherSentNorApplied() = runBlocking<Unit> {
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

    @Test fun aTableTheReceiverDoesNotTakeIsDroppedEvenWhenSent() = runBlocking<Unit> {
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

    @Test fun turningATypeBackOnPullsItInFullAndSendsWhatChangedMeanwhile() = runBlocking<Unit> {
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
        assertEquals(9_000, a.library.db.history().get("yt", "both")!!.lastWatchedAtMillis)
        assertEquals(9_000, b.library.db.history().get("yt", "both")!!.lastWatchedAtMillis)
        again.cut()
    }

    @Test fun handoffOffSendsNoPlaybackAndIgnoresThePeers() = runBlocking<Unit> {
        val (a, b) = pair()
        a.selection = without(SyncType.HANDOFF)
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u")
        a.playback.value = RemotePlayback("a", "A", item, 1_000, playing = true, atMillis = 1)
        b.playback.value = RemotePlayback("b", "B", item, 2_000, playing = true, atMillis = 1)
        a.add("still syncs")
        val pipe = Pipe()
        connect(a, b, pipe)
        b.awaitCaughtUp()
        withTimeout(5_000) { while (pipe.fromB.none { it is Message.Now }) kotlinx.coroutines.delay(10) }
        assertTrue(pipe.fromA.filterIsInstance<Message.Now>().all { it.state == null })
        assertNull(a.remote.tryReceive().getOrNull())
        assertEquals(listOf("still syncs"), b.subscriptions())
        pipe.cut()
    }

    @Test fun pausedExchangesNothingAndResumesFromTheCursor() = runBlocking<Unit> {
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

    @Test fun matchingHellosAreReady() = runBlocking<Unit> {
        val pipe = Pipe()
        val other = async { greet(pipe.b, Message.Hello("B", dbVersion = 20)) }
        assertIs<Greeting.Ready>(greet(pipe.a, Message.Hello("A", dbVersion = 20)))
        assertEquals("A", assertIs<Greeting.Ready>(other.await()).hello.name)
    }

    @Test fun anotherDatabaseVersionSaysWhichDeviceToUpdate() = runBlocking<Unit> {
        val pipe = Pipe()
        val older = async { greet(pipe.b, Message.Hello("Old", dbVersion = 19)) }
        val newer = greet(pipe.a, Message.Hello("New", dbVersion = 20))
        assertEquals(PeerProblem.UPDATE_PEER, assertIs<Greeting.Mismatch>(newer).problem)
        assertEquals(PeerProblem.UPDATE_THIS, assertIs<Greeting.Mismatch>(older.await()).problem)
        assertEquals(Message.Bye(BYE_VERSION), pipe.fromA.last())
        assertEquals(Message.Bye(BYE_VERSION), pipe.fromB.last())
    }

    @Test fun anotherProtocolIsAMismatchToo() = runBlocking<Unit> {
        val pipe = Pipe()
        val other = async { greet(pipe.b, Message.Hello("B", dbVersion = 20, protocol = SYNC_PROTOCOL + 1)) }
        assertIs<Greeting.Mismatch>(greet(pipe.a, Message.Hello("A", dbVersion = 20)))
        assertIs<Greeting.Mismatch>(other.await())
    }

    @Test fun aChangeFromAClockTwoDaysAheadHoldsTheCursorAndArrivesOnceTheClockCatchesUp() = runBlocking<Unit> {
        val real = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        var now = real
        val a = Side("a", peer = "b", now = { now })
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
        now = real + 3 * day
        // why: runBlocking waits for every child, so the second connection must be cut too
        val again = Pipe()
        connect(a, b, again)
        a.awaitCaughtUp()
        assertEquals(listOf("x"), a.subscriptions())
        assertEquals(b.store.lastSeq(), a.cursor())
        assertEquals(false, a.clockAhead.last())
        again.cut()
    }
}
