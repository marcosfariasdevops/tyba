package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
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
        val lib = testLibrary()
        val first = lib.playlists().first()
        assertEquals(listOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.DISLIKED, BuiltinPlaylist.WATCH_LATER), first.map { it.playlist.builtin })
        assertEquals(listOf(0, 0, 0), first.map { it.count })
        assertEquals(first, lib.playlists().first())
        assertEquals(3, lib.db.playlists().list().size)
    }

    @Test fun toggleLikedAndWatchLater() = runTest {
        val lib = testLibrary()
        val i = item("a")
        assertTrue(lib.toggleBuiltin(BuiltinPlaylist.LIKED, i))
        assertEquals(setOf(BuiltinPlaylist.LIKED), lib.builtinsContaining(i).first())
        assertTrue(lib.toggleBuiltin(BuiltinPlaylist.WATCH_LATER, i))
        assertEquals(setOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.WATCH_LATER), lib.builtinsContaining(i).first())
        assertFalse(lib.toggleBuiltin(BuiltinPlaylist.LIKED, i))
        assertEquals(setOf(BuiltinPlaylist.WATCH_LATER), lib.builtinsContaining(i).first())
        assertFalse(lib.toggleBuiltin(BuiltinPlaylist.WATCH_LATER, i))
        assertEquals(emptySet(), lib.builtinsContaining(i).first())
    }

    @Test fun likeAndDislikeExclude() = runTest {
        val lib = testLibrary()
        val a = item("a")
        val user = lib.createPlaylist("Mix")
        lib.addToPlaylist(user, a)
        assertTrue(lib.toggleBuiltin(BuiltinPlaylist.WATCH_LATER, a))
        assertTrue(lib.toggleBuiltin(BuiltinPlaylist.LIKED, a))
        assertEquals(setOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.WATCH_LATER), lib.builtinsContaining(a).first())
        assertTrue(lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, a))
        assertEquals(setOf(BuiltinPlaylist.DISLIKED, BuiltinPlaylist.WATCH_LATER), lib.builtinsContaining(a).first())
        assertTrue(lib.toggleBuiltin(BuiltinPlaylist.LIKED, a))
        assertEquals(setOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.WATCH_LATER), lib.builtinsContaining(a).first())
        lib.addToPlaylist(lib.builtinPlaylist(BuiltinPlaylist.DISLIKED).id, a)
        assertEquals(setOf(BuiltinPlaylist.DISLIKED, BuiltinPlaylist.WATCH_LATER), lib.builtinsContaining(a).first())
        assertEquals(setOf(user), lib.playlistsContaining(a).first() - lib.db.playlists().list().filter { it.builtin != null }.map { it.id }.toSet())
    }

    @Test fun userPlaylistLifecycle() = runTest {
        val lib = testLibrary()
        assertFailsWith<IllegalArgumentException> { lib.createPlaylist("  ") }
        val id = lib.createPlaylist("  Mix ")
        assertEquals("Mix", lib.db.playlists().get(id)!!.name)
        val a = item("a")
        val b = item("b")
        lib.addToPlaylist(id, a)
        lib.addToPlaylist(id, b)
        lib.addToPlaylist(id, a)
        val entries = lib.playlistEntries(id).first()
        assertEquals(listOf("a" to 0, "b" to 1), entries.map { it.itemId to it.position })
        assertEquals(a, entries[0].toPlayItem())
        assertEquals(setOf(id), lib.playlistsContaining(a).first())
        lib.renamePlaylist(id, "Other")
        assertEquals("Other", lib.db.playlists().get(id)!!.name)
        assertFailsWith<IllegalArgumentException> { lib.renamePlaylist(id, " ") }
        lib.removeFromPlaylist(id, a.source, a.itemId)
        assertEquals(listOf("b"), lib.playlistEntries(id).first().map { it.itemId })
        lib.setInPlaylist(id, a, true)
        lib.setInPlaylist(id, b, false)
        assertEquals(listOf("a"), lib.playlistEntries(id).first().map { it.itemId })
        lib.deletePlaylist(id)
        assertTrue(lib.db.playlists().listEntries().isEmpty())
        val liked = lib.builtinPlaylist(BuiltinPlaylist.LIKED).id
        assertFailsWith<IllegalArgumentException> { lib.renamePlaylist(liked, "x") }
        assertFailsWith<IllegalArgumentException> { lib.deletePlaylist(liked) }
        assertEquals(BuiltinPlaylist.LIKED, lib.db.playlists().get(liked)!!.builtin)
    }

    @Test fun summaryCountsAndPreviews() = runTest {
        val lib = testLibrary()
        val id = lib.createPlaylist("Mix")
        lib.addToPlaylist(id, item("a", "t1"))
        lib.addToPlaylist(id, item("b", "t2"))
        lib.toggleBuiltin(BuiltinPlaylist.LIKED, item("c"))
        val s = lib.playlists().first()
        assertEquals(listOf("Liked" to 1, "Disliked" to 0, "Watch later" to 0, "Mix" to 2), s.map { it.playlist.name to it.count })
        assertEquals(listOf(listOf("c"), emptyList(), emptyList(), listOf("a", "b")), s.map { p -> p.previews.map { it.itemId } })
        lib.addToPlaylist(id, item("d"))
        lib.addToPlaylist(id, item("e"))
        assertEquals(listOf("a", "b", "d"), lib.playlists().first().last().previews.map { it.itemId })
        lib.removeFromPlaylist(id, "rss", "a")
        assertEquals(listOf("t2", null, null), lib.playlists().first().last().previews.map { it.thumbnail })
    }
}
