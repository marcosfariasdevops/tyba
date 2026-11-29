package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.Room
import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tyba
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun open(file: File): TybaDatabase = Room.databaseBuilder<TybaDatabase>(file.path).tyba()

private suspend fun TybaDatabase.triggers(like: String): List<String> = useReaderConnection { c ->
    c.usePrepared("SELECT name FROM sqlite_master WHERE type = 'trigger' AND name LIKE ?1 ESCAPE '\\'") { st ->
        st.bindText(1, like)
        buildList { while (st.step()) add(st.getText(0)) }
    }
}

/** Drops the sync triggers of [table], as a migration that rebuilds it does. */
private suspend fun TybaDatabase.dropTriggers(table: String) {
    val names = triggers(triggerPrefix(table).replace("_", "\\_") + "%")
    assertTrue(names.isNotEmpty())
    useWriterConnection { c -> names.forEach { c.execSQL("DROP TRIGGER ${quoted(it)}") } }
}

private suspend fun TybaDatabase.exec(sql: String) {
    useWriterConnection { it.execSQL(sql) }
}

private suspend fun TybaDatabase.logCount(): Long = useReaderConnection { c ->
    c.usePrepared("SELECT COUNT(*) FROM sync_log") { st ->
        st.step()
        st.getLong(0)
    }
}

private fun item(id: String) = PlayItem("yt", id, ContentType.VIDEO, "Title $id", "https://x/$id")

private fun itemPk(playlist: Long, id: String) = """[$playlist,"yt","$id"]"""

private class Installed {
    val library: Library = testLibrary()
    val store = SyncStore(library.db)
}

class SyncInstallTest {
    @Test fun triggersComeBackWhenTheDatabaseOpens() = runBlocking<Unit> {
        val file = File.createTempFile("tyba-sync", ".db").also { it.delete() }
        val first = open(file)
        SyncStore(first).start("a")
        first.dropTriggers("playlists")
        first.close()

        val db = open(file)
        val id = db.playlists().insert(Playlist(name = "New"))
        val entry = assertNotNull(SyncStore(db).logged("playlists", "[$id]"))
        assertTrue(checkNotNull(entry.row).contains(""""name":"New""""))
        db.close()
        file.delete()
    }

    @Test fun aMissingSyncedTableRollsTheInstallBackWithoutFailingTheOpen() = runBlocking<Unit> {
        val file = File.createTempFile("tyba-sync", ".db").also { it.delete() }
        val first = open(file)
        SyncStore(first).start("a")
        first.dropTriggers("playlists")
        first.exec("DROP TABLE custom_volumes")
        first.close()

        val db = open(file)
        val id = db.playlists().insert(Playlist(name = "New"))
        assertEquals("New", db.playlists().get(id)?.name)
        // why: the install stopped at the missing table and was rolled back, so the playlists triggers are still missing
        assertNull(SyncStore(db).logged("playlists", "[$id]"))
        db.close()
        file.delete()
    }

    @Test fun aDatabaseThatNeverSyncedGetsNoTriggers() = runBlocking<Unit> {
        val file = File.createTempFile("tyba-sync", ".db").also { it.delete() }
        val first = open(file)
        first.subscriptions().upsert(Subscription("yt", "c1", "C1"))
        first.close()

        val db = open(file)
        assertEquals(emptyList(), db.triggers("sync\\_%"))
        assertEquals(0, db.logCount())
        db.close()
        file.delete()
    }

    @Test fun aStaleLogIsReconciledWhenTheTriggersAreReinstalled() = runBlocking<Unit> {
        val a = Installed().also { it.store.start("a") }
        val id = a.library.createPlaylist("Mix")
        for (v in listOf("v1", "v2", "v3")) a.library.addToPlaylist(id, item(v))
        val v1 = checkNotNull(a.store.logged("playlist_items", itemPk(id, "v1")))
        val playlist = checkNotNull(a.store.logged("playlists", "[$id]"))
        val db = a.library.db
        db.exec("UPDATE sync_log SET row = json_remove(row, '$.thumbnails') WHERE tbl = 'playlist_items'")
        db.dropTriggers("playlists")
        db.dropTriggers("playlist_items")
        db.exec("UPDATE playlists SET name = 'Renamed'")
        db.exec("DELETE FROM playlist_items WHERE itemId = 'v2'")
        a.library.addToPlaylist(id, item("v4"))

        a.store.start("a")

        val v1After = checkNotNull(a.store.logged("playlist_items", itemPk(id, "v1")))
        assertEquals(v1.ts to v1.device, v1After.ts to v1After.device)
        assertTrue(v1After.seq > v1.seq)
        assertTrue(checkNotNull(v1After.row).contains("\"thumbnails\""))
        val playlistAfter = checkNotNull(a.store.logged("playlists", "[$id]"))
        assertTrue(playlistAfter.ts > playlist.ts)
        assertTrue(checkNotNull(playlistAfter.row).contains(""""name":"Renamed""""))
        val v2 = checkNotNull(a.store.logged("playlist_items", itemPk(id, "v2")))
        assertTrue(v2.deleted)
        assertTrue(v2.ts > v1.ts)
        assertNotNull(a.store.logged("playlist_items", itemPk(id, "v4")))

        val b = Installed().also { it.store.start("b") }
        b.store.apply(a.store.after(0, "b", limit = 1_000))
        assertEquals("Renamed", b.library.db.playlists().get(id)?.name)
        assertEquals(listOf("v1", "v3", "v4"), b.library.db.playlists().entries(id).map { it.itemId })
    }

    @Test fun aLoggedTombstoneOfARowThatCameBackIsLive() = runBlocking<Unit> {
        val a = Installed().also { it.store.start("a") }
        val db = a.library.db
        db.subscriptions().upsert(Subscription("yt", "c1", "C1"))
        db.subscriptions().delete("yt", "c1")
        val tombstone = checkNotNull(a.store.logged("subscriptions", """["yt","c1"]"""))
        assertTrue(tombstone.deleted)
        db.dropTriggers("subscriptions")
        db.subscriptions().upsert(Subscription("yt", "c1", "Back"))

        a.store.start("a")

        val entry = checkNotNull(a.store.logged("subscriptions", """["yt","c1"]"""))
        assertEquals(false, entry.deleted)
        assertTrue(entry.ts > tombstone.ts)
        assertTrue(checkNotNull(entry.row).contains(""""name":"Back""""))
    }

    @Test fun reconcilingTwiceChangesNothing() = runBlocking<Unit> {
        val a = Installed().also { it.store.start("a") }
        val db = a.library.db
        db.subscriptions().upsert(Subscription("yt", "c1", "C1"))
        db.dropTriggers("subscriptions")
        db.subscriptions().upsert(Subscription("yt", "c1", "Edited"))
        a.store.start("a")
        val seq = a.store.lastSeq()
        a.store.start("a")
        a.store.start("a")
        assertEquals(seq, a.store.lastSeq())
    }
}
