package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.SavepointCounter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// why: the playlist's contents come from the extension store, so a test can change them between syncs
private const val PLAYLIST_BUNDLE = """globalThis.extension = {
  async resolvePlaylist(url) {
    if (url.includes("private")) throw new Error("playlist is private");
    const m = /list=([\w-]+)/.exec(url);
    return m ? { id: m[1], title: "Remote " + m[1], url } : null;
  },
  async playlist(pid, cursor) {
    if (store.get("down")) throw new Error("source is down");
    const ids = (store.get("ids") ?? "a,b,c").split(",").filter(Boolean);
    const creators = JSON.parse(store.get("cr") ?? "{}");
    const extra = JSON.parse(store.get("x") ?? "{}");
    const half = Math.ceil(ids.length / 2);
    const page = cursor ? ids.slice(half) : ids.slice(0, half);
    return { items: page.map((id) => ({ id, type: "video", title: id.toUpperCase(), url: "https://e/" + id, creator: creators[id], ...extra[id] })), nextCursor: cursor || ids.length <= half ? undefined : "p2" };
  } };"""

private const val OLD_BUNDLE = """globalThis.extension = { async search(q) { return { items: [] }; } };"""

class SyncedPlaylistsTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private var now = 1_000_000L

    private suspend fun graph(db: TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build()): TestGraph {
        val l = TestGraph(
            db,
            HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }),
            HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") },
            CoroutineScope(UnconfinedTestDispatcher()),
            { now },
        )
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        for ((id, code) in listOf("a.old" to OLD_BUNDLE, "p.ext" to PLAYLIST_BUNDLE)) {
            val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, repo, id, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())))
        }
        return l
    }

    private suspend fun TestGraph.setRemote(ids: String) = db.extensions().putStore(StoredValue("p.ext", "ids", ids))

    private suspend fun TestGraph.titles(id: Long) = playlistRepository.playlistEntries(id).first().map { it.title }

    @Test fun linkResolvesThroughTheExtensionThatKnowsIt() = runTest {
        val lib = graph()
        val (source, ref) = lib.playlistRepository.resolvePlaylistLink("  https://e/playlist?list=PL1 ")!!
        assertEquals("p.ext", source)
        assertEquals("PL1", ref.id)
        assertNull(lib.playlistRepository.resolvePlaylistLink("https://nothing.test/x"))
        assertTrue("playlist is private" in assertFailsWith<Exception> { lib.playlistRepository.resolvePlaylistLink("https://e/private") }.message.orEmpty())
    }

    @Test fun importFillsAllPagesAndIsReadOnly() = runTest {
        val lib = graph()
        val (source, ref) = lib.playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!
        val id = lib.playlistRepository.addSyncedPlaylist(source, ref)
        val p = lib.db.playlists().get(id)!!
        assertEquals("Remote PL1", p.name)
        assertTrue(p.synced)
        assertEquals(now, p.syncedAtMillis)
        assertEquals(listOf("A", "B", "C"), lib.titles(id))
        assertEquals(id, lib.playlistRepository.addSyncedPlaylist(source, ref))
        val a = PlayItem("p.ext", "a", ContentType.VIDEO, "A", "https://e/a")
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.addToPlaylist(id, a) }
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.removeFromPlaylist(id, "p.ext", "a") }
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.renamePlaylist(id, "Mine now") }
        val local = lib.playlistRepository.clonePlaylist(id, "Local")
        lib.playlistRepository.renamePlaylist(local, "Mine now")
        assertEquals("Mine now", lib.db.playlists().get(local)!!.name)
    }

    @Test fun aLargePlaylistSyncsAndCopiesInSmallSavepoints() = runTest {
        val counter = SavepointCounter("INSERT OR IGNORE INTO `playlist_items`")
        val lib = graph(counter.database())
        val ids = (0 until 1000).map { "v$it" }
        lib.setRemote(ids.joinToString(","))
        val (source, ref) = lib.playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!
        var id = 0L
        var copy = 0L

        // why: SQLite's cost per row grows with the rows written in one savepoint (SAVEPOINT_ROWS)
        val synced = counter.count { id = lib.playlistRepository.addSyncedPlaylist(source, ref) }
        val copied = counter.count { copy = lib.playlistRepository.clonePlaylist(id, "Copy") }

        for (inserted in listOf(synced, copied)) {
            assertEquals(1000, inserted.sum())
            assertTrue(inserted.max() <= 200, "entries inserted per savepoint: $inserted")
        }
        for (playlist in listOf(id, copy)) assertEquals(ids.withIndex().map { (i, v) -> v to i }, lib.db.playlists().entries(playlist).map { it.itemId to it.position })
    }

    private val chan = CreatorRef("UC1", "Chan", "https://a")

    @Test fun savingStoresTheCreatorAndAnExistingRowGetsIt() = runTest {
        val lib = graph()
        val ref = lib.playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!.second
        val id = lib.playlistRepository.addSyncedPlaylist("p.ext", ref)
        assertNull(lib.db.playlists().get(id)!!.remoteCreatorId)
        lib.playlistRepository.addSyncedPlaylist("p.ext", ref.copy(creator = chan))
        assertEquals(listOf("UC1", "Chan", "https://a"), lib.db.playlists().get(id)!!.let { listOf(it.remoteCreatorId, it.remoteCreatorName, it.remoteCreatorAvatar) })
        val other = lib.playlistRepository.addSyncedPlaylist("p.ext", ref.copy(id = "PL2", creator = chan))
        assertEquals("UC1", lib.db.playlists().get(other)!!.remoteCreatorId)
    }

    @Test fun syncGuessesTheCommonCreatorButKeepsAStoredOne() = runTest {
        val lib = graph()
        lib.db.extensions().putStore(StoredValue("p.ext", "cr", """{"a":{"id":"U1","name":"One"},"b":{"id":"U2","name":"Two"},"c":{"id":"U2","name":"Two"}}"""))
        val ref = lib.playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!.second
        val id = lib.playlistRepository.addSyncedPlaylist("p.ext", ref)
        lib.db.playlists().get(id)!!.let { assertEquals(listOf("U2", "Two", null), listOf(it.remoteCreatorId, it.remoteCreatorName, it.remoteCreatorAvatar)) }
        val saved = lib.playlistRepository.addSyncedPlaylist("p.ext", ref.copy(creator = chan))
        lib.playlistRepository.syncPlaylist(saved)
        assertEquals("UC1", lib.db.playlists().get(saved)!!.remoteCreatorId)
    }

    // why: the sync hops to database threads, so virtual time can't wait for it; poll in real time
    private suspend fun TestGraph.awaitTitles(id: Long, expected: List<String>) = withContext(threads.dispatcher) {
        withTimeout(10.seconds) { while (titles(id) != expected) delay(10) }
    }

    @Test fun syncJobChecksOnItsCadenceAndOnlyTouchesDuePlaylists() = runTest {
        val lib = graph()
        val id = lib.playlistRepository.addSyncedPlaylist("p.ext", lib.playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!.second)
        lib.setRemote("d")
        val job = launch { lib.playlistRepository.runPlaylistSync(30.minutes) }
        runCurrent()
        assertEquals(listOf("A", "B", "C"), lib.titles(id))
        now += SYNC_EVERY_MILLIS
        advanceTimeBy(29.minutes)
        assertEquals(listOf("A", "B", "C"), lib.titles(id))
        advanceTimeBy(2.minutes)
        lib.awaitTitles(id, listOf("D"))
        lib.setRemote("e")
        advanceTimeBy(30.minutes)
        assertEquals(listOf("D"), lib.titles(id))
        job.cancel()
        now += SYNC_EVERY_MILLIS
        advanceTimeBy(60.minutes)
        assertEquals(listOf("D"), lib.titles(id))
    }

    @Test fun dueSyncFollowsTheSourceAndKeepsAddedTimes() = runTest {
        val lib = graph()
        val id = lib.playlistRepository.addSyncedPlaylist("p.ext", lib.playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!.second)
        val addedB = lib.playlistRepository.playlistEntries(id).first().first { it.itemId == "b" }.addedAtMillis
        lib.setRemote("d,b")
        now += SYNC_EVERY_MILLIS - 1
        lib.playlistRepository.syncDuePlaylists()
        assertEquals(listOf("A", "B", "C"), lib.titles(id))
        now += 1
        lib.playlistRepository.syncDuePlaylists()
        assertEquals(listOf("D", "B"), lib.titles(id))
        assertEquals(addedB, lib.playlistRepository.playlistEntries(id).first().first { it.itemId == "b" }.addedAtMillis)
        assertEquals(now, lib.db.playlists().get(id)!!.syncedAtMillis)
    }

    private suspend fun TestGraph.setExtra(json: String) = db.extensions().putStore(StoredValue("p.ext", "x", json))

    private suspend fun TestGraph.import(): Long = playlistRepository.addSyncedPlaylist("p.ext", playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!.second)

    /** The log entries of playlist items written after [seq], which is what peers are sent. */
    private suspend fun SyncStore.itemsAfter(seq: Long) = after(seq, "peer", 1_000).filter { it.table == "playlist_items" }

    private suspend fun TestGraph.shownSyncedAt(id: Long) = playlistRepository.playlists().first().first { it.playlist.id == id }.playlist.syncedAtMillis

    private val everyField = """{"b":{"creator":{"id":"U1","name":"One"},"thumbnail":"https://e/b.jpg","thumbnails":[{"url":"https://e/b.jpg","width":320}],
        "durationSeconds":61,"contentRating":"safe","kind":"series","entry":{"seriesId":"s","seriesTitle":"S","number":2.5}}}"""

    @Test fun aSyncThatFindsNothingNewWritesNoItemAndSendsNone() = runTest {
        val lib = graph()
        val store = SyncStore(lib.db) { now }.also { it.start("me") }
        lib.setExtra(everyField)
        val id = lib.import()
        val stored = lib.db.playlists().entries(id)
        val seq = store.lastSeq()
        now += SYNC_EVERY_MILLIS

        lib.playlistRepository.syncPlaylist(id)

        assertEquals(emptyList(), store.itemsAfter(seq))
        assertEquals(stored, lib.db.playlists().entries(id))
        // why: nothing at all is logged, or the playlist's row would beat a peer's deletion of it; the time is this device's own
        assertEquals(seq, store.lastSeq())
        assertEquals(now, lib.shownSyncedAt(id))
        lib.setRemote("z")
        lib.playlistRepository.syncDuePlaylists()
        assertEquals(listOf("A", "B", "C"), lib.titles(id))
    }

    private suspend fun TestGraph.ratings(id: Long) = db.playlists().entries(id).map { it.contentRating }

    @Test fun aSyncedItemKeepsItsAgeRating() = runTest {
        val lib = graph()
        lib.setExtra("""{"a":{"contentRating":"safe"},"b":{"contentRating":"suggestive"}}""")

        val id = lib.import()

        assertEquals(listOf(ContentRating.SAFE, ContentRating.SUGGESTIVE, null), lib.ratings(id))
    }

    // why: entries stored without their rating (#2164) must differ from the source's, or a sync leaves the unchanged list alone (#2142)
    @Test fun aSyncGivesAnEntryStoredWithoutARatingItsRatingAndSendsIt() = runTest {
        val lib = graph()
        val store = SyncStore(lib.db) { now }.also { it.start("me") }
        lib.setExtra("""{"b":{"contentRating":"suggestive"}}""")
        val id = lib.import()
        val unrated = lib.db.playlists().entries(id).map { it.copy(contentRating = null) }
        lib.db.playlists().deleteEntries(id)
        lib.db.playlists().insertEntries(unrated)
        val seq = store.lastSeq()
        now += SYNC_EVERY_MILLIS

        lib.playlistRepository.syncPlaylist(id)

        assertEquals(listOf(null, ContentRating.SUGGESTIVE, null), lib.ratings(id))
        assertTrue(store.itemsAfter(seq).any { "suggestive" in it.row.orEmpty() })
    }

    @Test fun anyChangeAtTheSourceIsStored() = runTest {
        val lib = graph()
        val id = lib.import()
        suspend fun synced(): List<PlaylistEntry> {
            now += SYNC_EVERY_MILLIS
            lib.playlistRepository.syncPlaylist(id)
            return lib.db.playlists().entries(id)
        }
        var before = lib.db.playlists().entries(id)
        // why: a thumbnail address that rotates, a new one behind the same path, a size, a title, a length and an entry number are all updates
        val changes = listOf(
            """{"a":{"thumbnail":"https://e/a.jpg?sig=1"}}""",
            """{"a":{"thumbnail":"https://e/a.jpg?sig=2"}}""",
            """{"a":{"thumbnail":"https://e/a.jpg?sig=2","thumbnails":[{"url":"https://e/a-s.jpg","width":320}]}}""",
            """{"a":{"title":"New"}}""",
            """{"a":{"title":"New","durationSeconds":9}}""",
            """{"a":{"title":"New","durationSeconds":9,"entry":{"seriesId":"s","seriesTitle":"S","number":1}}}""",
        )
        for (change in changes) {
            lib.setExtra(change)
            val after = synced()
            assertTrue(after != before, change)
            assertEquals(before.map { it.addedAtMillis }, after.map { it.addedAtMillis }, change)
            before = after
        }
        for (ids in listOf("b,a,c", "b,a", "b,a,d")) {
            lib.setRemote(ids)
            assertEquals(ids.split(","), synced().map { it.itemId })
        }
    }

    // why: a type turned back on after the tombstone lifetime holds rows back unsent, and writing them again from the source is what settles them
    @Test fun aSyncSettlesItemsThatAreHeldBackFromPeers() = runTest {
        val lib = graph()
        val store = SyncStore(lib.db) { now }.also { it.start("me") }
        val id = lib.import()
        for (hold in listOf<suspend () -> Unit>({ store.distrust(setOf("playlist_items")) }, {
            store.distrust(setOf("playlist_items"))
            store.settleDistrusted(setOf("playlist_items"), "peer")
        })) {
            hold()
            val seq = store.lastSeq()
            assertEquals(emptyList(), store.itemsAfter(0))
            now += SYNC_EVERY_MILLIS

            lib.playlistRepository.syncPlaylist(id)

            assertEquals(3, store.itemsAfter(seq).count { !it.deleted })
        }
    }

    /** This device runs [act] after a peer deleted the playlist and before the two exchange; either may pull first. Returns both, converged. */
    private suspend fun peerDeletesBefore(peerPullsFirst: Boolean, act: suspend TestGraph.(Long) -> Unit): Pair<Long, List<TestGraph>> {
        val tables = setOf("playlists", "playlist_items")
        val here = graph()
        val peer = graph()
        val mine = SyncStore(here.db).also { it.start("here") }
        val theirs = SyncStore(peer.db).also { it.start("peer") }
        val id = here.import()
        theirs.apply(mine.after(0, "peer", tables = tables))
        val sentToPeer = mine.lastSeq()
        val sentHere = theirs.lastSeq()
        peer.playlistRepository.deletePlaylist(id)
        now += SYNC_EVERY_MILLIS
        here.act(id)

        suspend fun peerPulls() = theirs.apply(mine.after(sentToPeer, "peer", tables = tables))
        suspend fun herePulls() = mine.apply(theirs.after(sentHere, "here", tables = tables))
        if (peerPullsFirst) {
            peerPulls()
            herePulls()
        } else {
            herePulls()
            peerPulls()
        }
        return id to listOf(here, peer)
    }

    // why: the peer deleted the playlist, and this device syncs it with its source before the two exchange
    @Test fun aPeersDeletionWinsOverASyncThatFoundNothingNewInEitherPullOrder() = runTest {
        for (peerPullsFirst in listOf(true, false)) {
            val (id, both) = peerDeletesBefore(peerPullsFirst) { playlistRepository.syncPlaylist(it) }
            for (lib in both) {
                assertNull(lib.db.playlists().get(id), "peer pulls first: $peerPullsFirst")
                assertEquals(emptyList(), lib.db.playlists().entries(id), "peer pulls first: $peerPullsFirst")
            }
        }
    }

    // why: saving it again with another channel name changes the playlist's row, which beats the deletion, so its items must too
    @Test fun aSaveThatChangesTheRowKeepsItsItemsAgainstAPeersDeletion() = runTest {
        for (peerPullsFirst in listOf(true, false)) {
            val (id, both) = peerDeletesBefore(peerPullsFirst) {
                playlistRepository.addSyncedPlaylist("p.ext", playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!.second.copy(creator = chan))
            }
            for (lib in both) assertEquals(listOf("a", "b", "c"), lib.db.playlists().entries(id).map { it.itemId }, "peer pulls first: $peerPullsFirst")
        }
    }

    @Test fun anEarlierCheckDoesNotStandForARowWrittenSince() = runTest {
        val lib = graph()
        val id = lib.import()
        now += SYNC_EVERY_MILLIS
        lib.playlistRepository.syncPlaylist(id)
        assertEquals(now, lib.shownSyncedAt(id))
        // why: a peer's write or a restore brings the row with its own time
        lib.db.playlists().setSynced(id, 5)
        assertEquals(5, lib.shownSyncedAt(id))

        lib.db.playlists().setSynced(id, now - SYNC_EVERY_MILLIS)
        lib.playlistRepository.syncPlaylist(id)
        lib.playlistRepository.deletePlaylist(id)
        lib.db.extensions().putStore(StoredValue("p.ext", "down", "1"))
        assertFailsWith<Exception> { lib.import() }
        assertNull(lib.shownSyncedAt(id))
        lib.db.extensions().putStore(StoredValue("p.ext", "down", ""))
        lib.playlistRepository.syncDuePlaylists()
        assertEquals(listOf("A", "B", "C"), lib.titles(id))
    }

    @Test fun anEmptyPlaylistIsMarkedSyncedAndSettledWhenItsRowIsHeldBack() = runTest {
        val lib = graph()
        val store = SyncStore(lib.db) { now }.also { it.start("me") }
        lib.setRemote("")
        val id = lib.import()
        assertEquals(now, lib.db.playlists().get(id)!!.syncedAtMillis)
        store.distrust(setOf("playlists"))
        val seq = store.lastSeq()
        now += SYNC_EVERY_MILLIS

        lib.playlistRepository.syncPlaylist(id)

        assertEquals(listOf("playlists"), store.after(seq, "peer", 1_000).map { it.table })
    }

    @Test fun cloneIsAnEditableCopy() = runTest {
        val lib = graph()
        val synced = lib.playlistRepository.addSyncedPlaylist("p.ext", lib.playlistRepository.resolvePlaylistLink("https://e/playlist?list=PL1")!!.second)
        val copy = lib.playlistRepository.clonePlaylist(synced, "Copy")
        assertEquals(listOf("A", "B", "C"), lib.titles(copy))
        lib.playlistRepository.removeFromPlaylist(copy, "p.ext", "a")
        assertEquals(listOf("B", "C"), lib.titles(copy))
        assertEquals(listOf("A", "B", "C"), lib.titles(synced))
        assertEquals(null, lib.db.playlists().get(copy)!!.remoteSource)
    }
}
