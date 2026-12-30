package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.execSQL
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncRemoval
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.storeWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.wallClockMillis
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Device(val id: String) {
    val library: TestGraph = testGraph()
    val store = SyncStore(library.db)
    val cursors = mutableMapOf<String, Long>()
}

/** A row for [id] at [version] signed by [keys]; the manifest names [manifestId] and [manifestVersion] unless a test says otherwise. */
private fun signedExtension(
    keys: Keys,
    repo: String,
    id: String,
    version: String,
    manifestId: String = id,
    manifestVersion: String = version,
): InstalledExtension {
    val code = "globalThis.extension = {}"
    val m = Json.encodeToString(manifest().copy(id = manifestId, version = manifestVersion))
    return InstalledExtension(id, repo, "T", version, m, code, keys.sign(m.encodeToByteArray(), code.encodeToByteArray()))
}

private suspend fun device(id: String) = Device(id).also { it.store.start(id) }

/** Everything [from] has that [to] has not seen, in pages as a session sends them. */
private suspend fun pull(to: Device, from: Device): Applied {
    val all = mutableListOf<Change>()
    while (true) {
        val page = from.store.after(to.cursors[from.id] ?: 0, to.id, limit = 3)
        if (page.isEmpty()) break
        all += page
        to.cursors[from.id] = page.last().seq
    }
    return to.store.apply(all)
}

/** Like [pull], but applies each page of [limit] on its own as a session does, carrying held children to the next page. */
private suspend fun pullPaged(to: Device, from: Device, limit: Int = 2) {
    var carried = emptyList<Change>()
    while (true) {
        val page = from.store.after(to.cursors[from.id] ?: 0, to.id, limit)
        if (page.isEmpty()) break
        val next = from.store.after(page.last().seq, to.id, 1)
        carried = to.store.apply(carried + page, last = next.isEmpty()).held
        to.cursors[from.id] = page.last().seq
    }
}

private suspend fun both(a: Device, b: Device) {
    pull(b, a)
    pull(a, b)
}

private fun sub(id: String, name: String = id) = Subscription("yt", id, name)

private const val DAY = 24L * 60 * 60 * 1000

private fun watched(id: String, at: Long) = HistoryEntry("yt", id, ContentType.VIDEO, id, "u", lastWatchedAtMillis = at)

private fun item(id: String) = PlayItem("yt", id, ContentType.VIDEO, "Title $id", "https://x/$id")

private suspend fun customDb(table: String, ddl: String): TybaDatabase = testDatabase().also { db ->
    db.useWriterConnection { c ->
        c.execSQL("DROP TABLE ${quoted(table)}")
        c.execSQL(ddl)
    }
}

private suspend fun Device.userGroups(name: String) = library.db.groups().listUserGroups().filter { it.name.trim().equals(name, ignoreCase = true) && it.autoCategory == null }

private suspend fun Device.userPlaylists(name: String) = library.db.playlists().list().filter { it.name == name && it.builtin == null && it.remoteSource == null }

private suspend fun Device.entries(playlistId: Long) = library.db.playlists().entries(playlistId).map { it.itemId }

/** This change as a peer logged it before its table had [keys] (#395). */
private fun Change.without(vararg keys: String) = copy(row = row?.let { JsonObject(Json.parseToJsonElement(it).jsonObject - keys.toSet()).toString() })

class SyncStoreTest {
    // why: a peer whose app does not compose its feed texts sends them as its sources wrote them
    @Test fun aPeersFeedTextsAreStoredComposed() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.library.db.subscriptions().upsert(sub("c"))
        val entry = EntryRef("s", decomposeNfd("Época"), number = 12.0)
        a.library.db.feed().upsertAll(listOf(FeedItem("yt", "v", "c", decomposeNfd("Vovó"), ContentType.VIDEO, decomposeNfd("Ação"), "u", entry = entry)))

        assertEquals(0, pull(b, a).rejected)

        val stored = assertNotNull(b.library.db.feed().get("yt", "v"))
        assertEquals("Ação" to "Vovó", stored.title to stored.creatorName)
        assertEquals(entry.copy(seriesTitle = "Época"), stored.entry)
        assertEquals(emptyList(), b.store.after(0, "a"), "the composed row is not a change of this device")
    }

    @Test fun aFullPullReadsTheSamePagesWhicheverIndexItUses() = runBlocking<Unit> {
        val d = Device("a")
        d.store.start("a")
        repeat(7) {
            d.library.db.subscriptions().upsert(Subscription("yt", "s$it", "s$it"))
            d.library.db.history().upsert(HistoryEntry("yt", "h$it", ContentType.VIDEO, "h$it", "u", lastWatchedAtMillis = it.toLong()))
        }
        d.store.apply(listOf(Change("history", """["yt","theirs"]""", 1_000L, "b", deleted = true, seq = 1)))
        val whole = d.store.after(0, "", limit = 1_000).filter { it.table == "history" }
        assertEquals(8, whole.size)
        assertEquals(8, d.store.countFull(0, setOf("history")))
        assertEquals(15, d.store.countFull(0, setOf("history", "subscriptions")))
        assertEquals(0, d.store.countFull(0, emptySet()))
        // why: how many are left picks the index
        for (left in listOf(0L, 3L, 4L, 1_000L)) {
            assertEquals(whole.take(3), d.store.fullAfter(0, "history", left, limit = 3))
            assertEquals(whole.takeLast(2), d.store.fullAfter(whole[5].seq, "history", left, limit = 3))
            assertEquals(emptyList(), d.store.fullAfter(whole.last().seq, "history", left, limit = 3))
        }
        assertEquals(2, d.store.countFull(whole[5].seq, setOf("history")))
    }

    @Test fun compositePrimaryKeyReplaysTheTriggersExactKeyAndRowBytes() = runBlocking<Unit> {
        val ddl = "CREATE TABLE grants (a TEXT NOT NULL, b TEXT NOT NULL, PRIMARY KEY (b, a))"
        val dbA = customDb("grants", ddl)
        val dbB = customDb("grants", ddl)
        val a = SyncStore(dbA).also { it.start("a") }
        val b = SyncStore(dbB).also { it.start("b") }
        dbA.useWriterConnection { it.execSQL("INSERT INTO grants (a, b) VALUES ('one', 'two')") }
        val inserted = a.after(0, "b", tables = setOf("grants")).single()
        assertEquals("""["two","one"]""", inserted.pk)
        assertEquals("""{"a":"one","b":"two"}""", inserted.row)
        assertEquals(inserted.row, a.logged("grants", inserted.pk)?.row)
        b.apply(listOf(inserted))
        assertEquals(inserted.row, b.logged("grants", inserted.pk)?.row)

        dbA.useWriterConnection { it.execSQL("UPDATE grants SET a = 'uno' WHERE b = 'two'") }
        val changes = a.after(inserted.seq, "b", tables = setOf("grants"))
        val updated = changes.single { it.pk == """["two","uno"]""" }
        assertEquals("""["two","uno"]""", updated.pk)
        assertEquals("""{"a":"uno","b":"two"}""", updated.row)
        assertEquals(updated.row, a.logged("grants", updated.pk)?.row)
        b.apply(changes)
        assertEquals(updated.row, b.logged("grants", updated.pk)?.row)
        assertTrue(assertNotNull(b.logged("grants", """["two","one"]""")).deleted)
        assertEquals(1L, b.rows("grants"))
    }

    // why: apply() checks only the rows it wrote for a missing parent, which holds only while every delete cascades to children by the parent's key
    @Test fun everyForeignKeyOfASyncedTableCascadesFromItsParentsKey() = runBlocking<Unit> {
        val a = device("a")
        val wrong = a.library.db.useWriterConnection { c ->
            c.usePrepared(
                "SELECT m.name, f.\"table\", f.\"to\", f.on_delete, (SELECT p.pk FROM pragma_table_info(f.\"table\") p WHERE p.name = f.\"to\") " +
                    "FROM sqlite_master m JOIN pragma_foreign_key_list(m.name) f WHERE m.type = 'table'",
            ) { st ->
                buildList {
                    while (st.step()) {
                        val table = st.getText(0)
                        val keyed = !st.isNull(4) && st.getLong(4) > 0
                        if (Tables.synced.any { it.name == table } && (st.getText(3) != "CASCADE" || !keyed)) add("$table -> ${st.getText(1)}.${st.getText(2)}")
                    }
                }
            }
        }
        assertEquals(emptyList(), wrong)
    }

    @Test fun feedRowsForAChannelTheReceiverDoesNotFollowAreNotDeletedOnTheSender() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1"))
        a.library.db.feed().upsertAll(listOf(FeedItem("yt", "v1", "c1", "c1", ContentType.VIDEO, "V", "u", fetchedAtMillis = 5)))
        val feedOnly = a.store.after(0, "b", tables = setOf("feed_items"))
        val applied = b.store.apply(feedOnly)
        assertEquals(1, applied.orphansRemoved)
        assertEquals(0, b.library.db.feed().list().size)
        val pk = feedOnly.single().pk
        assertNull(b.store.logged("feed_items", pk))

        pull(a, b)
        both(a, b)
        assertEquals(1, a.library.db.feed().list().size)
        assertEquals(false, a.store.logged("feed_items", pk)?.deleted)
    }

    private suspend fun feedChildOfUnknownParent(): Pair<Device, Change> {
        val a = device("a")
        a.library.db.subscriptions().upsert(sub("c1"))
        a.library.db.feed().upsertAll(listOf(FeedItem("yt", "v1", "c1", "c1", ContentType.VIDEO, "V", "u", fetchedAtMillis = 5)))
        return device("b") to a.store.after(0, "b", tables = setOf("feed_items")).single()
    }

    @Test fun aChildWhoseParentIsMissingIsHeldOnAPageThatIsNotTheLast() = runBlocking<Unit> {
        val (b, child) = feedChildOfUnknownParent()
        val applied = b.store.apply(listOf(child), last = false)
        assertEquals(listOf(child), applied.held)
        assertEquals(0, applied.applied)
        assertEquals(0, applied.orphansRemoved)
        assertEquals(0, b.library.db.feed().list().size)
        assertNull(b.store.logged("feed_items", child.pk))
        // why: the transaction committed, so the writer is free and a later write goes through
        b.library.db.subscriptions().upsert(sub("later"))
        assertEquals(1, b.library.db.subscriptions().list().size)
    }

    @Test fun aChildWhoseParentIsMissingIsDroppedOnTheLastPage() = runBlocking<Unit> {
        val (b, child) = feedChildOfUnknownParent()
        val applied = b.store.apply(listOf(child), last = true)
        assertEquals(1, applied.orphansRemoved)
        assertEquals(emptyList(), applied.held)
        assertEquals(0, b.library.db.feed().list().size)
        assertNull(b.store.logged("feed_items", child.pk))
    }

    @Test fun aPagesParentsLoggedLaterLeaveOutWhatThePeerIsNotSent() = runBlocking<Unit> {
        val a = device("a")
        val ids = listOf("later", "earlier", "gone", "peers", "distrusted")
        a.library.db.subscriptions().upsert(sub("earlier"))
        (ids - "earlier").forEach { a.library.db.subscriptions().upsert(sub(it, "old")) }
        a.library.db.feed().upsertAll(ids.map { FeedItem("yt", "v-$it", it, it, ContentType.VIDEO, "V", "u", fetchedAtMillis = 5) })
        val page = a.store.after(0, "b", tables = setOf("feed_items"))
        (ids - "earlier").forEach { a.library.db.subscriptions().upsert(sub(it, "new")) }
        a.library.db.useWriterConnection {
            it.execSQL("UPDATE sync_log SET deleted = 1 WHERE tbl = 'subscriptions' AND pk = '[\"yt\",\"gone\"]'")
            it.execSQL("UPDATE sync_log SET device = 'b' WHERE tbl = 'subscriptions' AND pk = '[\"yt\",\"peers\"]'")
            it.execSQL("UPDATE sync_log SET ts = 0 WHERE tbl = 'subscriptions' AND pk = '[\"yt\",\"distrusted\"]'")
        }
        assertEquals(emptyList(), a.store.parentsLoggedLater(page, "b", setOf("feed_items"), mutableSetOf()))
        val seen = mutableSetOf<RowKey>()
        val both = setOf("feed_items", "subscriptions")
        assertEquals(listOf("""["yt","later"]"""), a.store.parentsLoggedLater(page, "b", both, seen).map { it.pk })
        assertEquals(emptyList(), a.store.parentsLoggedLater(page, "b", both, seen))
    }

    @Test fun aHeldChildIsAppliedOnceItsParentArrivesWithTheNextPage() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1"))
        a.library.db.feed().upsertAll(listOf(FeedItem("yt", "v1", "c1", "c1", ContentType.VIDEO, "V", "u", fetchedAtMillis = 5)))
        val child = a.store.after(0, "b", tables = setOf("feed_items")).single()
        val parent = a.store.after(0, "b", tables = setOf("subscriptions")).single()
        val held = b.store.apply(listOf(child), last = false).held
        val last = b.store.apply(held + parent, last = true)
        assertEquals(emptyList(), last.held)
        assertEquals(0, last.orphansRemoved)
        assertEquals(1, b.library.db.feed().list().size)
        assertEquals(1, b.library.db.subscriptions().list().size)
    }

    @Test fun aRowTravelsAndALaterEditWins() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1", "First"))
        pull(b, a)
        assertEquals("First", b.library.db.subscriptions().get("yt", "c1")?.name)

        b.library.db.subscriptions().upsert(sub("c1", "Renamed on b"))
        pull(a, b)
        assertEquals("Renamed on b", a.library.db.subscriptions().get("yt", "c1")?.name)
    }

    @Test fun aWorksGroupingTravels() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.seriesRepository.setGrouping("rss", "s", 15, false)
        pull(b, a)
        assertEquals(15, b.library.db.seriesGrouping().listAll().single().blockSize)

        b.library.seriesRepository.setGrouping("rss", "s", 20, true)
        pull(a, b)
        assertEquals(20 to true, a.library.db.seriesGrouping().listAll().single().let { it.blockSize to it.overSource })

        a.library.seriesRepository.clearGrouping("rss", "s")
        pull(b, a)
        assertEquals(emptyList(), b.library.db.seriesGrouping().listAll())
    }

    @Test fun bookHighlightIdentityColorAndDeleteTravelBetweenPeers() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val item = PlayItem("books", "book", ContentType.BOOK, "Book", "u")
        val id = a.library.bookmarkRepository.addHighlight(item, 5, 9, "text", BookHighlightColor.YELLOW)
        pull(b, a)
        assertEquals(a.library.bookmarkRepository.highlightsOf(item).first(), b.library.bookmarkRepository.highlightsOf(item).first())
        assertEquals(id, b.library.bookmarkRepository.highlightsOf(item).first().single().id)

        b.library.bookmarkRepository.setHighlightColor(id, BookHighlightColor.PINK)
        pull(a, b)
        assertEquals(BookHighlightColor.PINK, a.library.bookmarkRepository.highlightsOf(item).first().single().color)

        a.library.bookmarkRepository.deleteHighlight(id)
        pull(b, a)
        assertTrue(b.library.bookmarkRepository.highlightsOf(item).first().isEmpty())
    }

    @Test fun bookHighlightNoteEditsAndRemovalTravelBetweenPeers() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val item = PlayItem("books", "book", ContentType.BOOK, "Book", "u")
        val id = a.library.bookmarkRepository.addHighlight(item, 5, 9, "text", BookHighlightColor.YELLOW)
        a.library.bookmarkRepository.setHighlightNote(id, "First idea")
        pull(b, a)
        val original = b.library.bookmarkRepository.highlightsOf(item).first().single()
        assertEquals("First idea", original.note)

        b.library.bookmarkRepository.setHighlightNote(id, "Edited idea")
        pull(a, b)
        assertEquals(original.copy(note = "Edited idea"), a.library.bookmarkRepository.highlightsOf(item).first().single())

        a.library.bookmarkRepository.setHighlightNote(id, null)
        pull(b, a)
        assertEquals(original.copy(note = null), b.library.bookmarkRepository.highlightsOf(item).first().single())
    }

    @Test fun deleteTravelsAndCascades() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1"))
        a.library.db.feed().upsertAll(listOf(FeedItem("yt", "v1", "c1", "c1", ContentType.VIDEO, "V", "u", fetchedAtMillis = 5)))
        pull(b, a)
        assertEquals(1, b.library.db.feed().list().size)

        a.library.db.subscriptions().delete("yt", "c1")
        pull(b, a)
        assertNull(b.library.db.subscriptions().get("yt", "c1"))
        assertEquals(0, b.library.db.feed().list().size)
    }

    @Test fun deviceSettingsStay() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val synced = boolPref("feed.hideWatched", PrefScope.SYNCED, false)
        val local = boolPref("device.window.max", PrefScope.DEVICE, false)
        a.library.prefs.set(synced, true)
        a.library.prefs.set(local, true)
        pull(b, a)
        assertTrue(b.library.prefs.prefValue(synced))
        assertEquals(false, b.library.prefs.prefValue(local))
    }

    @Test fun concurrentEditsConverge() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1", "from a"))
        b.library.db.subscriptions().upsert(sub("c1", "from b"))
        both(a, b)
        both(a, b)
        assertEquals(a.library.db.subscriptions().get("yt", "c1")?.name, b.library.db.subscriptions().get("yt", "c1")?.name)
    }

    @Test fun followStatesMergeByGenerationCompletedBaselineAndLaterBaselineTime() = runBlocking<Unit> {
        val a = Device("a")
        val b = Device("b")
        b.library.db.followStates().upsert(FollowState("rss", "gen", generation = 2, baselineComplete = true, baselineAtMillis = 50))
        a.library.db.followStates().upsert(FollowState("rss", "gen", generation = 3, baselineComplete = false))
        b.library.db.followStates().upsert(FollowState("rss", "done", generation = 2, baselineComplete = true, baselineAtMillis = 60))
        b.library.db.followStates().upsert(FollowState("rss", "later", generation = 4, baselineComplete = true, baselineAtMillis = 80))
        a.store.start("a")
        b.store.start("b")
        val seeded = b.store.after(0, "a", tables = setOf("follow_states")).single { it.pk == """["rss","done"]""" }
        assertEquals(60L, seeded.ts)
        // why: a's later writes are newer in the log, but the completed baseline and the later baseline time still win
        a.library.db.followStates().upsert(FollowState("rss", "done", generation = 2, baselineComplete = false))
        a.library.db.followStates().upsert(FollowState("rss", "later", generation = 4, baselineComplete = true, baselineAtMillis = 70))

        both(a, b)
        both(a, b)
        val expected = mapOf(
            "gen" to FollowState("rss", "gen", generation = 3, baselineComplete = false),
            "done" to FollowState("rss", "done", generation = 2, baselineComplete = true, baselineAtMillis = 60),
            "later" to FollowState("rss", "later", generation = 4, baselineComplete = true, baselineAtMillis = 80),
        )
        for (d in listOf(a, b)) assertEquals(expected, d.library.db.followStates().list().associateBy { it.creatorId })
    }

    @Test fun aDistrustedFollowStateLosesToThePeersRow() = runBlocking<Unit> {
        val a = Device("a")
        val b = Device("b")
        a.store.start("a")
        b.store.start("b")
        b.library.db.followStates().upsert(FollowState("rss", "c", generation = 4, baselineComplete = true, baselineAtMillis = 100))
        b.store.distrust(setOf("follow_states"))
        assertEquals(0L, checkNotNull(b.store.logged("follow_states", """["rss","c"]""")).ts)
        a.library.db.followStates().upsert(FollowState("rss", "c", generation = 3, baselineComplete = false))

        val result = pull(b, a)
        assertEquals(1, result.applied)
        assertEquals(FollowState("rss", "c", generation = 3, baselineComplete = false), b.library.db.followStates().get("rss", "c"))
    }

    @Test fun changesTravelThroughAThirdDevice() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val c = device("c")
        a.library.db.subscriptions().upsert(sub("c1"))
        pull(b, a)
        pull(c, b)
        assertEquals("c1", c.library.db.subscriptions().get("yt", "c1")?.name)
    }

    @Test fun rewritingTheSameRowLogsNothing() = runBlocking<Unit> {
        val a = device("a")
        a.library.db.subscriptions().upsert(sub("c1"))
        val seq = a.store.lastSeq()
        a.library.db.subscriptions().upsert(sub("c1"))
        assertEquals(seq, a.store.lastSeq())
    }

    @Test fun rowsFromBeforeSyncAreSeeded() = runBlocking<Unit> {
        val a = Device("a")
        a.library.db.subscriptions().upsert(sub("old"))
        a.store.start("a")
        val b = device("b")
        pull(b, a)
        assertEquals("old", b.library.db.subscriptions().get("yt", "old")?.name)
    }

    @Test fun builtinPlaylistsMerge() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.playlistRepository.addToPlaylist(a.library.playlistRepository.builtinPlaylist(BuiltinPlaylist.LIKED).id, item("v1"))
        b.library.playlistRepository.addToPlaylist(b.library.playlistRepository.builtinPlaylist(BuiltinPlaylist.LIKED).id, item("v2"))
        both(a, b)
        for (d in listOf(a, b)) {
            val liked = d.library.db.playlists().list().filter { it.builtin == BuiltinPlaylist.LIKED }
            assertEquals(1, liked.size)
            assertEquals(setOf("v1", "v2"), d.library.db.playlists().entries(liked.single().id).map { it.itemId }.toSet())
        }
    }

    @Test fun onlyADeletionThatAMergeByNameCouldOvertakeWaitsForTheLastPage() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val playlists = a.library.db.playlists()
        playlists.insert(Playlist(id = 1, name = "From the source", remoteSource = "yt", remoteId = "r"))
        playlists.insert(Playlist(id = 2, name = "Liked", builtin = BuiltinPlaylist.LIKED))
        playlists.insert(Playlist(id = 3, name = "Mix"))
        a.library.db.groups().insert(Group(id = 4, name = "Category", position = 0, autoCategory = "Music"))
        a.library.db.groups().insert(Group(id = 5, name = "Mine", position = 1))
        pull(b, a)
        listOf(1L, 2L, 3L).forEach { playlists.delete(it) }
        listOf(4L, 5L).forEach { a.library.db.groups().delete(it) }

        val held = b.store.apply(a.store.after(b.cursors.getValue("a"), "b"), last = false).held

        assertEquals(listOf("playlists" to "[3]", "user_groups" to "[5]"), held.map { it.table to it.pk }.sortedBy { it.first })
        assertEquals(listOf(3L), b.library.db.playlists().list().map { it.id })
        assertEquals(listOf(5L), b.library.db.groups().list().map { it.id })
    }

    @Test fun aPlaylistDeletedAndMadeAgainBeforeThePeerConnectsIsTheNewOneThere() = runBlocking<Unit> {
        // why: the new one's id is random, and whether it is smaller than the old one's decides how the merge by name goes
        for ((old, new) in listOf(1L to 2L, 2L to 1L)) {
            val a = device("a")
            val b = device("b")
            a.library.db.playlists().insert(Playlist(id = old, name = "Mix"))
            listOf("v1", "v2", "v3").forEach { a.library.playlistRepository.addToPlaylist(old, item(it)) }
            pull(b, a)
            a.library.playlistRepository.deletePlaylist(old)
            a.library.db.playlists().insert(Playlist(id = new, name = "Mix"))
            listOf("v5", "v4").forEach { a.library.playlistRepository.addToPlaylist(new, item(it)) }

            pullPaged(b, a)
            both(a, b)
            both(a, b)

            for (d in listOf(a, b)) {
                assertEquals(listOf(new), d.userPlaylists("Mix").map { it.id }, "${d.id}: $old then $new")
                assertEquals(listOf("v5", "v4"), d.entries(new), "${d.id}: $old then $new")
            }
        }
    }

    @Test fun anEntryAddedToAPlaylistDeletedElsewhereGoes() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val id = a.library.playlistRepository.createPlaylist("Mix")
        pull(b, a)
        b.library.playlistRepository.deletePlaylist(id)
        a.library.playlistRepository.addToPlaylist(id, item("v1"))
        both(a, b)
        both(a, b)
        for (d in listOf(a, b)) {
            assertNull(d.library.db.playlists().get(id))
            assertEquals(0, d.library.db.playlists().entries(id).size)
        }
    }

    @Test fun anExtensionNeedsTheSignatureOfItsPinnedRepo() = runBlocking<Unit> {
        val keys = Keys()
        val code = "globalThis.extension = {}"
        val a = device("a")
        val b = device("b")
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "good", "1.0.0"))
        val forged = signedExtension(keys, "https://repo", "forged", "1.0.0")
        a.library.db.extensions().upsertInstalled(forged.copy(code = "evil()"))
        val r = pull(b, a)
        assertEquals(listOf("good"), b.library.db.extensions().installedFrom("https://repo").map { it.id })
        assertEquals(1, r.rejected)
        assertEquals(code, b.library.db.extensions().installed("good")?.code)
    }

    @Test fun aPeersUpdateKeepsWhatTheExtensionUsedAndItsRemovalRemovesIt() = runBlocking<Unit> {
        val keys = Keys()
        val a = device("a")
        val b = device("b")
        suspend fun used(): Int = b.library.get<ExtensionUsageRepository>().usage("ext").first().hosts.size
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "ext", "1.0.0"))
        pull(b, a)
        b.library.get<ExtensionUsageRepository>().record("ext", "example.org", setOf(ExtensionUse.HIDDEN_PAGE))
        b.library.storeWrites.await()
        assertEquals(1, used())
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "ext", "1.1.0"))
        pull(b, a)
        assertEquals("1.1.0", b.library.db.extensions().installed("ext")?.version)
        assertEquals(1, used())
        a.library.db.extensions().deleteInstalled("ext")
        pull(b, a)
        assertNull(b.library.db.extensions().installed("ext"))
        assertEquals(0, used())
    }

    @Test fun aRowWhoseIdIsNotTheSignedManifestsIsRejected() = runBlocking<Unit> {
        val keys = Keys()
        val a = device("a")
        val b = device("b")
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "victim", "1.0.0", manifestId = "other"))
        val r = pull(b, a)
        assertEquals(1, r.rejected)
        assertNull(b.library.db.extensions().installed("victim"))
    }

    @Test fun aRowUnderABuiltInIdIsRejected() = runBlocking<Unit> {
        val keys = Keys()
        val a = device("a")
        val b = device("b")
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "@fake", "1.0.0"))
        val r = pull(b, a)
        assertEquals(1, r.rejected)
        assertNull(b.library.db.extensions().installed("@fake"))
    }

    @Test fun aRowWhoseVersionIsNotTheSignedManifestsIsRejected() = runBlocking<Unit> {
        val keys = Keys()
        val a = device("a")
        val b = device("b")
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "ext", "9.0.0", manifestVersion = "1.0.0"))
        val r = pull(b, a)
        assertEquals(1, r.rejected)
        assertNull(b.library.db.extensions().installed("ext"))
    }

    @Test fun aRowCannotMoveAnInstalledExtensionToAnotherRepo() = runBlocking<Unit> {
        val k1 = Keys()
        val k2 = Keys()
        val a = device("a")
        val b = device("b")
        b.library.db.extensions().insertRepos(listOf(Repo("https://r1", Base64.encode(k1.public)), Repo("https://r2", Base64.encode(k2.public))))
        val mine = signedExtension(k1, "https://r1", "ext", "1.0.0")
        b.library.db.extensions().upsertInstalled(mine)
        b.library.db.extensions().addGrants(listOf(Grant("ext", "example.org")))
        b.library.db.extensions().putStore(StoredValue("ext", "k", "v"))
        a.library.db.extensions().insertRepos(listOf(Repo("https://r2", Base64.encode(k2.public))))
        delay(5)
        a.library.db.extensions().upsertInstalled(signedExtension(k2, "https://r2", "ext", "1.0.0"))
        val r = pull(b, a)
        assertEquals(1, r.rejected)
        assertEquals("https://r1", b.library.db.extensions().installed("ext")?.repoUrl)
        assertEquals(listOf("example.org"), b.library.db.extensions().grantsOf("ext"))
        assertEquals(listOf("v"), b.library.db.extensions().storeOf("ext").map { it.value })
    }

    @Test fun aRowOlderThanTheInstalledOneIsRejectedAndANewerOneApplies() = runBlocking<Unit> {
        val keys = Keys()
        val a = device("a")
        val b = device("b")
        for (d in listOf(a, b)) d.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        b.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "ext", "2.0.0"))
        // why: the newer write wins, so A writes after B's clock has moved on
        delay(5)
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "ext", "1.0.0"))
        val old = pull(b, a)
        assertEquals(1, old.rejected)
        assertEquals("2.0.0", b.library.db.extensions().installed("ext")?.version)
        delay(5)
        a.library.db.extensions().upsertInstalled(signedExtension(keys, "https://repo", "ext", "2.1.0"))
        val newer = pull(b, a)
        assertEquals(0, newer.rejected)
        assertEquals("2.1.0", b.library.db.extensions().installed("ext")?.version)
    }

    @Test fun aPeerCannotReplaceOrDeleteAManualInstall() = runBlocking<Unit> {
        val keys = Keys()
        val m = Json.encodeToString(manifest()).encodeToByteArray()
        val code = "globalThis.extension = {}".encodeToByteArray()
        val a = device("a")
        val b = device("b")
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(InstalledExtension("test.ext", "https://repo", "T", "1", m.decodeToString(), code.decodeToString(), keys.sign(m, code)))
        b.library.extensions.installUnsigned(parseUnsignedExtension(m, code), approved = setOf("example.org"))
        val r = pull(b, a)
        assertEquals("local:", b.library.db.extensions().installed("test.ext")?.repoUrl)
        assertEquals(1, r.rejected)
        val d = b.store.apply(listOf(Change("extensions", """["test.ext"]""", 6, "a", true, null)))
        assertEquals(1, d.rejected)
        assertEquals("local:", b.library.db.extensions().installed("test.ext")?.repoUrl)
    }

    @Test fun aRepoWithAnotherKeyIsNotTaken() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        b.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(Keys().public))))
        val pinned = b.library.db.extensions().repo("https://repo")?.publicKey
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(Keys().public))))
        pull(b, a)
        assertEquals(pinned, b.library.db.extensions().repo("https://repo")?.publicKey)
    }

    @Test fun aRowWhoseKeyDiffersFromItsClaimedKeyIsRejected() = runBlocking<Unit> {
        val b = device("b")
        val local = boolPref("device.sync.relay", PrefScope.DEVICE, false)
        b.library.db.extensions().insertRepos(listOf(Repo("https://repo", "pinned")))
        val r = b.store.apply(
            listOf(
                Change("settings", """["theme"]""", 5, "a", false, """{"key":"device.sync.relay","value":"true"}"""),
                Change("repos", """["https://evil/x"]""", 5, "a", false, """{"url":"https://repo","publicKey":"other","addedAtMillis":0}"""),
            ),
        )
        assertEquals(2, r.rejected)
        assertEquals(false, b.library.prefs.prefValue(local))
        assertEquals("pinned", b.library.db.extensions().repo("https://repo")?.publicKey)
    }

    @Test fun aChangeTimedFarInTheFutureIsRejected() = runBlocking<Unit> {
        val b = device("b")
        val before = b.store.lastSeq()
        val r = b.store.apply(listOf(Change("subscriptions", """["yt","c1"]""", Long.MAX_VALUE, "a", false, """{"source":"yt","channelId":"c1","name":"N"}""")))
        assertEquals(1, r.rejected)
        assertEquals(before, b.store.lastSeq())
        assertNull(b.library.db.subscriptions().get("yt", "c1"))
    }

    @Test fun aChangeNeverComesBackAsNewer() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1"))
        pull(b, a)
        val r = pull(a, b)
        assertEquals(0, r.applied)
    }

    @Test fun sameNamedGroupsMadeApartBecomeOne() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1"))
        b.library.db.subscriptions().upsert(sub("c2"))
        b.library.db.subscriptions().upsert(sub("c3"))
        val ga = a.library.groups.create("Music", members = listOf(SubKey("yt", "c1")))
        val gb = b.library.groups.create("music", members = listOf(SubKey("yt", "c2")), banned = listOf(SubKey("yt", "c3")))
        both(a, b)
        both(a, b)
        for (d in listOf(a, b)) {
            val g = d.userGroups("music").single()
            assertEquals(minOf(ga, gb), g.id)
            assertEquals(setOf("c1", "c2"), d.library.db.groups().membersOf(g.id).map { it.creatorId }.toSet())
            assertEquals(setOf("c3"), d.library.db.groups().bansOf(g.id).map { it.creatorId }.toSet())
        }
        assertEquals(a.userGroups("music").single().name, b.userGroups("music").single().name)
    }

    @Test fun sameNamedPlaylistsMadeApartKeepTheSurvivorsOrderThenTheRest() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val pa = a.library.playlistRepository.createPlaylist("Mix")
        listOf("v1", "v2").forEach { a.library.playlistRepository.addToPlaylist(pa, item(it)) }
        val pb = b.library.playlistRepository.createPlaylist("Mix")
        listOf("v2", "v3").forEach { b.library.playlistRepository.addToPlaylist(pb, item(it)) }
        both(a, b)
        both(a, b)
        val expected = if (pa < pb) listOf("v1", "v2", "v3") else listOf("v2", "v3", "v1")
        for (d in listOf(a, b)) {
            val p = d.userPlaylists("Mix").single()
            assertEquals(minOf(pa, pb), p.id)
            assertEquals(expected, d.entries(p.id))
        }
    }

    @Test fun sameNamedFoldersMadeApartBecomeOne() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val p1 = a.library.playlistRepository.createPlaylist("One")
        val fa = a.library.playlistRepository.createFolder("Shows")
        a.library.playlistRepository.setInFolder(fa, p1, true)
        val p2 = b.library.playlistRepository.createPlaylist("Two")
        val fb = b.library.playlistRepository.createFolder("Shows")
        b.library.playlistRepository.setInFolder(fb, p2, true)
        both(a, b)
        both(a, b)
        for (d in listOf(a, b)) {
            val f = d.library.db.playlists().listFolders().filter { it.name == "Shows" }.single()
            assertEquals(minOf(fa, fb), f.id)
            assertEquals(setOf(p1, p2), d.library.db.playlists().listFolderMembers().filter { it.folderId == f.id }.map { it.playlistId }.toSet())
        }
    }

    @Test fun duplicatesAlreadyThereMergeWhenSyncStarts() = runBlocking<Unit> {
        val a = Device("a")
        val db = a.library.db
        listOf("c1", "c2").forEach { db.subscriptions().upsert(sub(it)) }
        val g1 = db.groups().insert(Group(id = 10, name = "Music", position = 0))
        val g2 = db.groups().insert(Group(id = 20, name = "Music ", position = 1, allChannels = true))
        val category = db.groups().insert(Group(id = 30, name = "Music", position = 2, autoCategory = "Music"))
        db.groups().addMembers(listOf(GroupMember(g1, "yt", "c1"), GroupMember(g2, "yt", "c1"), GroupMember(g2, "yt", "c2")))
        db.groups().addBans(listOf(GroupBan(g2, "yt", "c2")))
        val p1 = db.playlists().insert(Playlist(id = 40, name = "Mix"))
        val p2 = db.playlists().insert(Playlist(id = 50, name = "MIX"))
        a.library.playlistRepository.addToPlaylist(p2, item("v2"))
        a.library.playlistRepository.addToPlaylist(p2, item("v1"))
        a.library.playlistRepository.addToPlaylist(p1, item("v1"))
        a.store.start("a")

        assertEquals(listOf(g1), a.userGroups("music").map { it.id })
        assertEquals(false, db.groups().listUserGroups().single { it.id == g1 }.allChannels)
        assertEquals(setOf("c1", "c2"), db.groups().membersOf(g1).map { it.creatorId }.toSet())
        assertEquals(setOf("c2"), db.groups().bansOf(g1).map { it.creatorId }.toSet())
        assertEquals("Music", db.groups().byAutoCategory("Music")?.name)
        assertEquals(category, db.groups().byAutoCategory("Music")?.id)
        assertEquals(listOf(p1), db.playlists().list().filter { it.name.equals("mix", ignoreCase = true) }.map { it.id })
        assertEquals(listOf("v1", "v2"), a.entries(p1))

        val b = device("b")
        pull(b, a)
        assertEquals(listOf(g1), b.userGroups("music").map { it.id })
        assertEquals(setOf("c1", "c2"), b.library.db.groups().membersOf(g1).map { it.creatorId }.toSet())
        assertEquals(listOf("v1", "v2"), b.entries(p1))
        assertNull(b.library.db.playlists().get(p2))
    }

    @Test fun applyReportsTheLowestSeqOfAChangeDatedMoreThanADayAhead() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        b.library.db.subscriptions().upsert(sub("c1"))
        b.library.db.subscriptions().upsert(sub("c2"))
        b.library.db.subscriptions().upsert(sub("c3"))
        val changes = b.store.after(0, "a")
        val ahead = wallClockMillis() + 2 * MAX_FUTURE_MILLIS
        val skewed = changes.map { if (it.pk.contains("c2") || it.pk.contains("c3")) it.copy(ts = ahead) else it }
        val result = a.store.apply(skewed)
        assertEquals(2, result.rejected)
        assertEquals(changes.first { it.pk.contains("c2") }.seq, result.clockAheadSeq)
        assertNull(a.library.db.subscriptions().get("yt", "c2"))
        assertEquals("c1", a.library.db.subscriptions().get("yt", "c1")?.name)
        assertNull(a.store.apply(emptyList()).clockAheadSeq)
    }

    @Test fun aPrunedTopEntryDoesNotGiveItsSeqAgain() = runBlocking<Unit> {
        val a = device("a")
        val late = SyncStore(a.library.db, clock = { wallClockMillis() + 365L * 24 * 60 * 60 * 1000 })
        a.library.db.subscriptions().upsert(sub("c1"))
        a.library.db.subscriptions().upsert(sub("c2"))
        a.library.db.subscriptions().delete("yt", "c2")
        val top = a.store.lastSeq()
        late.prune()
        assertTrue(a.store.lastSeq() < top)
        a.library.db.subscriptions().upsert(sub("c3"))
        assertEquals(top + 1, a.store.lastSeq())
    }

    @Test fun aPrunedTopEntryDoesNotGiveItsSeqAgainAfterRenumber() = runBlocking<Unit> {
        val a = device("a")
        val late = SyncStore(a.library.db, clock = { wallClockMillis() + 365L * 24 * 60 * 60 * 1000 })
        a.library.db.subscriptions().upsert(sub("c1"))
        a.library.db.subscriptions().upsert(sub("c2"))
        a.library.db.subscriptions().delete("yt", "c2")
        a.store.renumber(setOf("subscriptions"))
        val top = a.store.lastSeq()
        late.prune()
        a.library.db.subscriptions().upsert(sub("c3"))
        assertEquals(top + 1, a.store.lastSeq())
    }

    @Test fun aPrunedTopEntryDoesNotGiveItsSeqAgainAfterApply() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val late = SyncStore(a.library.db, clock = { wallClockMillis() + 365L * 24 * 60 * 60 * 1000 })
        b.library.db.subscriptions().upsert(sub("c1"))
        b.library.db.subscriptions().upsert(sub("c2"))
        b.library.db.subscriptions().delete("yt", "c2")
        pull(a, b)
        val top = a.store.lastSeq()
        late.prune()
        a.library.db.subscriptions().upsert(sub("c3"))
        assertEquals(top + 1, a.store.lastSeq())
    }

    @Test fun aRemovedDevicesRowIsRefusedButItsDeletionIsApplied() = runBlocking<Unit> {
        val b = device("b")
        b.library.db.sync().putRemoval(SyncRemoval("x", 1))
        val row = """{"id":"x","name":"X","certificate":"c","addedAtMillis":1}"""
        val r = b.store.apply(listOf(Change("sync_devices", """["x"]""", 5, "a", false, row)))
        assertEquals(1, r.rejected)
        assertNull(b.library.db.sync().device("x"))

        b.library.db.sync().putDevice(SyncDevice("x", "X", "c", 1))
        val d = b.store.apply(listOf(Change("sync_devices", """["x"]""", wallClockMillis() + 60_000, "a", true, null)))
        assertEquals(1, d.applied)
        assertNull(b.library.db.sync().device("x"))
    }

    @Test fun prunedHistoryIsNotLoggedAsADelete() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.history().upsert(watched("old", 1_000))
        a.library.db.partProgress().upsert(PartProgress("yt", "old", "p1", 5, 10, false, 1))
        pull(b, a)
        a.library.prefs.set(HistoryKeepPref, Retention.DAYS_30)
        assertEquals(1, a.library.history.prune(nowMillis = 400 * DAY))
        assertNull(a.store.logged("history", """["yt","old"]"""))
        assertNull(a.store.logged("part_progress", """["yt","old","p1"]"""))
        pull(b, a)
        assertNotNull(b.library.db.history().get("yt", "old"))
        assertEquals(1, b.library.db.partProgress().forItem("yt", "old").size)

        b.library.db.history().upsert(watched("old", 2_000))
        pull(a, b)
        assertEquals(2_000, a.library.db.history().get("yt", "old")?.lastWatchedAtMillis)
    }

    @Test fun aManualHistoryRemovalStillTravels() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.history().upsert(watched("x", 1_000))
        pull(b, a)
        assertNotNull(b.library.db.history().get("yt", "x"))
        a.library.history.remove("yt", "x")
        pull(b, a)
        assertNull(b.library.db.history().get("yt", "x"))
    }

    @Test fun historyFromBeforeSyncIsSeededAtItsOwnTime() = runBlocking<Unit> {
        val a = Device("a")
        val b = Device("b")
        a.library.db.history().upsert(watched("v", 9_000))
        b.library.db.history().upsert(watched("v", 5_000))
        a.store.start("a")
        b.store.start("b")
        both(a, b)
        both(a, b)
        assertEquals(9_000, a.library.db.history().get("yt", "v")?.lastWatchedAtMillis)
        assertEquals(9_000, b.library.db.history().get("yt", "v")?.lastWatchedAtMillis)
        assertEquals(9_000, a.store.logged("history", """["yt","v"]""")?.ts)
    }

    @Test fun aSeedTimeInTheFutureIsCappedAtNow() = runBlocking<Unit> {
        val a = Device("a")
        a.library.db.history().upsert(watched("v", wallClockMillis() + 10 * DAY))
        a.store.start("a")
        val ts = checkNotNull(a.store.logged("history", """["yt","v"]""")).ts
        assertTrue(ts <= wallClockMillis())
        assertTrue(ts > 1)
    }

    @Test fun rowsWithoutASeedTimeStillSeedAtOne() = runBlocking<Unit> {
        val a = Device("a")
        a.library.db.subscriptions().upsert(sub("old"))
        a.store.start("a")
        assertEquals(1, a.store.logged("subscriptions", """["yt","old"]""")?.ts)
    }

    private suspend fun Device.mix(vararg ids: String): Long {
        val id = library.playlistRepository.createPlaylist("Mix")
        for (v in ids) library.playlistRepository.addToPlaylist(id, item(v))
        return id
    }

    @Test fun aParentsTombstoneIsLoggedBeforeItsChildren() = runBlocking<Unit> {
        val a = device("a")
        val id = a.mix("v1", "v2", "v3", "v4")
        a.library.playlistRepository.deletePlaylist(id)
        val log = a.store.after(0, "b", limit = 1_000)
        val parent = log.single { it.table == "playlists" && it.deleted }.seq
        val children = log.filter { it.table == "playlist_items" && it.deleted }
        assertEquals(4, children.size)
        assertTrue(children.all { it.seq > parent })
    }

    @Test fun aParentEditedAfterItsDeletionElsewhereKeepsItsChildren() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val id = a.mix("v1", "v2", "v3", "v4")
        pull(b, a)
        a.library.playlistRepository.deletePlaylist(id)
        // why: the triggers stamp with the wall clock; this keeps b's edit later than every tombstone of the cascade
        delay(20)
        b.library.playlistRepository.renamePlaylist(id, "Kept")
        pullPaged(b, a)
        pull(a, b)
        both(a, b)
        for (d in listOf(a, b)) {
            assertEquals("Kept", d.library.db.playlists().get(id)?.name)
            assertEquals(listOf("v1", "v2", "v3", "v4"), d.entries(id))
        }
    }

    @Test fun aChildDeletedAloneStaysDeletedWhenItsParentIsEdited() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val id = a.mix("v1", "v2")
        pull(b, a)
        a.library.playlistRepository.removeFromPlaylist(id, "yt", "v1")
        delay(20)
        b.library.playlistRepository.renamePlaylist(id, "Renamed")
        both(a, b)
        both(a, b)
        for (d in listOf(a, b)) assertEquals(listOf("v2"), d.entries(id))
    }

    @Test fun aRowWithoutANewColumnTakesItsDefault() = runBlocking<Unit> {
        val a = device("a")
        val id = a.mix("v1")
        val changes = a.store.after(0, "b", limit = 1_000).map { if (it.table == "playlist_items") it.without("thumbnails") else it }
        val b = device("b")
        assertEquals(0, b.store.apply(changes).rejected)
        assertEquals(listOf("v1"), b.entries(id))
        assertEquals(emptyList(), b.library.db.playlists().entries(id).single().thumbnails)
        val logged = b.store.logged("playlist_items", changes.single { it.table == "playlist_items" }.pk)
        assertTrue(Json.parseToJsonElement(checkNotNull(logged?.row)).jsonObject.containsKey("thumbnails"))
    }

    @Test fun aRowWithoutAColumnKeepsTheLocalValue() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val id = a.library.playlistRepository.createPlaylist("Mix")
        val image = SizedImage("https://x/v1.jpg", 120, 90)
        a.library.db.playlists().insertEntry(PlaylistEntry(id, "yt", "v1", ContentType.VIDEO, "Old", "https://x/v1", position = 0, addedAtMillis = 1, thumbnails = listOf(image)))
        pull(b, a)
        a.library.db.useWriterConnection { it.execSQL("UPDATE playlist_items SET title = 'New' WHERE itemId = 'v1'") }
        val changes = a.store.after(b.cursors.getValue("a"), "b", limit = 1_000).map { it.without("thumbnails") }
        assertEquals(0, b.store.apply(changes).rejected)
        val entry = b.library.db.playlists().entries(id).single()
        assertEquals("New", entry.title)
        assertEquals(listOf(image), entry.thumbnails)
    }

    @Test fun aRowWithoutARequiredColumnIsStillRejected() = runBlocking<Unit> {
        val a = device("a")
        val id = a.mix("v1")
        val changes = a.store.after(0, "b", limit = 1_000).map { if (it.table == "playlist_items") it.without("title") else it }
        val b = device("b")
        assertEquals(1, b.store.apply(changes).rejected)
        assertEquals(emptyList(), b.entries(id))
    }
}
