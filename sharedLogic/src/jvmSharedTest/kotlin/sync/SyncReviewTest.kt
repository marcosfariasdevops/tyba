package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val REVIEW_LONG_OFF = TOMBSTONE_MAX_AGE_MILLIS + 24L * 60 * 60 * 1000

/** A device that syncs as `me` with the members [members], over [db]. */
private class Reviewing(db: TybaDatabase? = null, members: List<String> = listOf("peer")) {
    val now = AtomicLong(1_000_000)
    val library: TestGraph = if (db == null) testGraph(clock = { now.get() }) else testGraph(db = db, clock = { now.get() })
    val store = SyncStore(library.db)
    val selection = SyncSelection(library.prefs, library.clock, store) { members }

    /** Turns playlists off past the tombstone lifetime and back on. */
    suspend fun longOff() {
        selection.setSyncs(SyncType.PLAYLISTS, false)
        now.addAndGet(REVIEW_LONG_OFF)
        selection.setSyncs(SyncType.PLAYLISTS, true)
    }

    suspend fun entry(id: Long) = store.logged("playlists", "[$id]")

    suspend fun sent(peer: String = "peer") = store.after(0, peer, limit = 1_000)
}

private suspend fun reviewing(db: TybaDatabase? = null, members: List<String> = listOf("peer")) = Reviewing(db, members).also { it.store.start("me") }

private fun reviewKey(id: Long) = RowKey("playlists", "[$id]")

class SyncReviewTest {
    @Test fun rowsWithNoProofOfDeletionAwaitReviewUnsent() = runTest {
        val d = reviewing()
        val third = testGraph()
        val thirdStore = SyncStore(third.db).also { it.start("third") }
        val theirs = third.playlistRepository.createPlaylist("Theirs")
        d.store.apply(thirdStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" })
        val mine = d.library.playlistRepository.createPlaylist("Mine")
        d.longOff()

        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)

        val review = d.store.review().first()
        assertEquals(setOf(reviewKey(mine), reviewKey(theirs)), review.map { it.key }.toSet())
        assertTrue(review.all { it.type == SyncType.PLAYLISTS })
        assertEquals("me", review.single { it.key == reviewKey(mine) }.device)
        assertEquals("third", review.single { it.key == reviewKey(theirs) }.device)
        assertEquals(setOf("Mine", "Theirs"), review.map { it.label }.toSet())
        assertEquals("Mine", d.library.db.playlists().get(mine)?.name)
        assertEquals("Theirs", d.library.db.playlists().get(theirs)?.name)
        for (p in listOf("peer", "third")) assertTrue(d.sent(p).none { it.table == "playlists" && it.pk in setOf("[$mine]", "[$theirs]") })
    }

    @Test fun restoringSendsTheRowAsALocalEdit() = runTest {
        val d = reviewing()
        val mine = d.library.playlistRepository.createPlaylist("Mine")
        val other = d.library.playlistRepository.createPlaylist("Other")
        d.longOff()
        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)
        val before = checkNotNull(d.entry(mine))

        d.store.restore(listOf(reviewKey(mine)))

        val after = checkNotNull(d.entry(mine))
        assertEquals("me", after.device)
        assertTrue(after.ts > 0)
        assertTrue(after.seq > before.seq)
        assertTrue(d.sent().any { it.table == "playlists" && it.pk == "[$mine]" && !it.deleted })
        assertEquals(listOf(reviewKey(other)), d.store.review().first().map { it.key })
    }

    @Test fun deletingTravelsAsTombstonesWithTheChildren() = runTest {
        val d = reviewing()
        val mine = d.library.playlistRepository.createPlaylist("Mine")
        d.library.playlistRepository.addToPlaylist(mine, PlayItem("yt", "v1", ContentType.VIDEO, "V1", "https://x/v1"))
        d.longOff()
        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)
        assertEquals(setOf("playlists", "playlist_items"), d.store.review().first().map { it.key.table }.toSet())

        d.store.discard(listOf(reviewKey(mine)))

        assertNull(d.library.db.playlists().get(mine))
        val tombstone = checkNotNull(d.entry(mine))
        assertTrue(tombstone.deleted)
        assertTrue(tombstone.ts > 0)
        val sent = d.sent()
        assertTrue(sent.any { it.table == "playlists" && it.pk == "[$mine]" && it.deleted })
        assertTrue(sent.any { it.table == "playlist_items" && it.deleted })
        assertTrue(d.store.review().first().isEmpty())
    }

    @Test fun aRowSaysWhatTheContentGateJudgesItBy() = runTest {
        val d = reviewing()
        val mine = d.library.playlistRepository.createPlaylist("Mine")
        d.library.playlistRepository.addToPlaylist(mine, PlayItem("yt", "v1", ContentType.VIDEO, "V1", "https://x/v1", contentRating = ContentRating.EROTICA))
        d.longOff()
        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)

        val rows = d.store.review().first().associateBy { it.key.table }
        assertEquals("yt" to ContentRating.EROTICA, rows.getValue("playlist_items").let { it.source to it.rating })
        assertNull(rows.getValue("playlists").source)
    }

    @Test fun aPeersTombstoneArrivingLaterRemovesTheRow() = runTest {
        val d = reviewing()
        val third = testGraph()
        val thirdStore = SyncStore(third.db).also { it.start("third") }
        val theirs = third.playlistRepository.createPlaylist("Theirs")
        d.store.apply(thirdStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" })
        d.longOff()
        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)

        third.db.playlists().delete(theirs)
        d.store.apply(thirdStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" })

        assertNull(d.library.db.playlists().get(theirs))
        assertTrue(d.store.review().first().isEmpty())
    }

    @Test fun theAuthorsFullPullStillRemovesItsRow() = runTest {
        val d = reviewing(members = listOf("peer", "third"))
        val third = testGraph()
        val thirdStore = SyncStore(third.db).also { it.start("third") }
        val theirs = third.playlistRepository.createPlaylist("Theirs")
        d.store.apply(thirdStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" })
        val peer = testGraph()
        val peerStore = SyncStore(peer.db).also { it.start("peer") }
        val gone = peer.playlistRepository.createPlaylist("Gone")
        d.store.apply(peerStore.after(0, "me", limit = 1_000).filter { it.table == "playlists" })
        d.longOff()

        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)
        assertNull(d.library.db.playlists().get(gone))
        assertNull(d.entry(gone))
        assertEquals(listOf(reviewKey(theirs)), d.store.review().first().map { it.key })

        // why: the third device catches up later without its row, which proves it deleted it
        d.selection.exchange("third").caughtUp(Selection.ALL.tables)
        assertNull(d.library.db.playlists().get(theirs))
        assertNull(d.entry(theirs))
        assertTrue(d.store.review().first().isEmpty())
        assertTrue(d.sent("x").none { it.pk == "[$theirs]" })
    }

    @Test fun aLaterPeerThatDidNotWriteTheRowLeavesItInReview() = runTest {
        val d = reviewing(members = listOf("peer", "other"))
        val mine = d.library.playlistRepository.createPlaylist("Mine")
        d.longOff()
        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)
        d.selection.exchange("other").caughtUp(Selection.ALL.tables)
        assertEquals(listOf(reviewKey(mine)), d.store.review().first().map { it.key })
        assertTrue(d.sent("other").none { it.pk == "[$mine]" })
    }

    @Test fun aLocalEditOfARowInReviewSendsIt() = runTest {
        val d = reviewing()
        val mine = d.library.playlistRepository.createPlaylist("Mine")
        d.longOff()
        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)
        d.library.db.playlists().rename(mine, "Edited")
        assertTrue(d.store.review().first().isEmpty())
        assertTrue(d.sent().any { it.pk == "[$mine]" && !it.deleted })
    }

    @Test fun theReviewSurvivesARestart() = runBlocking<Unit> {
        val file = File.createTempFile("tyba-review", ".db").also { it.delete() }
        val first = Room.databaseBuilder<TybaDatabase>(file.path).tyba()
        val d = reviewing(first)
        val mine = d.library.playlistRepository.createPlaylist("Mine")
        d.longOff()
        d.selection.exchange("peer").caughtUp(Selection.ALL.tables)
        d.library.stop()
        first.close()

        val db = Room.databaseBuilder<TybaDatabase>(file.path).tyba()
        val again = reviewing(db)
        assertEquals(listOf(reviewKey(mine)), again.store.review().first().map { it.key })
        assertTrue(again.sent().none { it.pk == "[$mine]" })
        again.store.restore(listOf(reviewKey(mine)))
        assertTrue(again.sent().any { it.pk == "[$mine]" })
        again.library.stop()
        db.close()
        file.delete()
    }
}
