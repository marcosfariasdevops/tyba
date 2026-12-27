package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.SavepointCounter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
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
    const ids = (store.get("ids") ?? "a,b,c").split(",");
    const creators = JSON.parse(store.get("cr") ?? "{}");
    const half = Math.ceil(ids.length / 2);
    const page = cursor ? ids.slice(half) : ids.slice(0, half);
    return { items: page.map((id) => ({ id, type: "video", title: id.toUpperCase(), url: "https://e/" + id, creator: creators[id] })), nextCursor: cursor || ids.length <= half ? undefined : "p2" };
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
