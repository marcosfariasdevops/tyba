package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaylistsTest {
    private fun item(id: String, thumb: String? = null) = PlayItem("rss", id, ContentType.VIDEO, "T$id", "http://$id", thumbnail = thumb)

    @Test fun builtinsExistOnFirstRead() = runTest {
        val lib = testGraph()
        val first = lib.playlistRepository.playlists().first()
        assertEquals(listOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.DISLIKED, BuiltinPlaylist.WATCH_LATER), first.map { it.playlist.builtin })
        assertEquals(listOf(0, 0, 0), first.map { it.count })
        assertEquals(first, lib.playlistRepository.playlists().first())
        assertEquals(3, lib.db.playlists().list().size)
    }

    @Test fun toggleLikedAndWatchLater() = runTest {
        val lib = testGraph()
        val i = item("a")
        assertTrue(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, i))
        assertEquals(setOf(BuiltinPlaylist.LIKED), lib.playlistRepository.builtinsContaining(i).first())
        assertTrue(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.WATCH_LATER, i))
        assertEquals(setOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.WATCH_LATER), lib.playlistRepository.builtinsContaining(i).first())
        assertFalse(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, i))
        assertEquals(setOf(BuiltinPlaylist.WATCH_LATER), lib.playlistRepository.builtinsContaining(i).first())
        assertFalse(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.WATCH_LATER, i))
        assertEquals(emptySet(), lib.playlistRepository.builtinsContaining(i).first())
    }

    @Test fun likeAndDislikeExclude() = runTest {
        val lib = testGraph()
        val a = item("a")
        val user = lib.playlistRepository.createPlaylist("Mix")
        lib.playlistRepository.addToPlaylist(user, a)
        assertTrue(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.WATCH_LATER, a))
        assertTrue(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, a))
        assertEquals(setOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.WATCH_LATER), lib.playlistRepository.builtinsContaining(a).first())
        assertTrue(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.DISLIKED, a))
        assertEquals(setOf(BuiltinPlaylist.DISLIKED, BuiltinPlaylist.WATCH_LATER), lib.playlistRepository.builtinsContaining(a).first())
        assertTrue(lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, a))
        assertEquals(setOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.WATCH_LATER), lib.playlistRepository.builtinsContaining(a).first())
        lib.playlistRepository.addToPlaylist(lib.playlistRepository.builtinPlaylist(BuiltinPlaylist.DISLIKED).id, a)
        assertEquals(setOf(BuiltinPlaylist.DISLIKED, BuiltinPlaylist.WATCH_LATER), lib.playlistRepository.builtinsContaining(a).first())
        assertEquals(setOf(user), lib.playlistRepository.playlistsContaining(a).first() - lib.db.playlists().list().filter { it.builtin != null }.map { it.id }.toSet())
    }

    @Test fun userPlaylistLifecycle() = runTest {
        val lib = testGraph()
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.createPlaylist("  ") }
        val id = lib.playlistRepository.createPlaylist("  Mix ")
        assertEquals("Mix", lib.db.playlists().get(id)!!.name)
        val a = item("a")
        val b = item("b")
        lib.playlistRepository.addToPlaylist(id, a)
        lib.playlistRepository.addToPlaylist(id, b)
        lib.playlistRepository.addToPlaylist(id, a)
        val entries = lib.playlistRepository.playlistEntries(id).first()
        assertEquals(listOf("a" to 0, "b" to 1), entries.map { it.itemId to it.position })
        assertEquals(a, entries[0].toPlayItem())
        assertEquals(setOf(id), lib.playlistRepository.playlistsContaining(a).first())
        lib.playlistRepository.renamePlaylist(id, "Other")
        assertEquals("Other", lib.db.playlists().get(id)!!.name)
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.renamePlaylist(id, " ") }
        lib.playlistRepository.removeFromPlaylist(id, a.source, a.itemId)
        assertEquals(listOf("b"), lib.playlistRepository.playlistEntries(id).first().map { it.itemId })
        lib.playlistRepository.setInPlaylist(id, a, true)
        lib.playlistRepository.setInPlaylist(id, b, false)
        assertEquals(listOf("a"), lib.playlistRepository.playlistEntries(id).first().map { it.itemId })
        lib.playlistRepository.deletePlaylist(id)
        assertTrue(lib.db.playlists().listEntries().isEmpty())
        val liked = lib.playlistRepository.builtinPlaylist(BuiltinPlaylist.LIKED).id
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.renamePlaylist(liked, "x") }
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.deletePlaylist(liked) }
        assertEquals(BuiltinPlaylist.LIKED, lib.db.playlists().get(liked)!!.builtin)
    }

    @Test fun summaryCountsAndPreviews() = runTest {
        val lib = testGraph()
        val id = lib.playlistRepository.createPlaylist("Mix")
        lib.playlistRepository.addToPlaylist(id, item("a", "t1"))
        lib.playlistRepository.addToPlaylist(id, item("b", "t2"))
        lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, item("c"))
        val s = lib.playlistRepository.playlists().first()
        assertEquals(listOf("Liked" to 1, "Disliked" to 0, "Watch later" to 0, "Mix" to 2), s.map { it.playlist.name to it.count })
        assertEquals(listOf(listOf("c"), emptyList(), emptyList(), listOf("a", "b")), s.map { p -> p.previews.map { it.itemId } })
        lib.playlistRepository.addToPlaylist(id, item("d"))
        lib.playlistRepository.addToPlaylist(id, item("e"))
        assertEquals(listOf("a", "b", "d"), lib.playlistRepository.playlists().first().last().previews.map { it.itemId })
        lib.playlistRepository.removeFromPlaylist(id, "rss", "a")
        assertEquals(listOf("t2", null, null), lib.playlistRepository.playlists().first().last().previews.map { it.thumbnail })
    }
}
