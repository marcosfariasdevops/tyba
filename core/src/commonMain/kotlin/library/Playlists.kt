package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** [previews]: the first [PREVIEW_COUNT] entries in playlist order. */
public data class PlaylistSummary(val playlist: Playlist, val count: Int, val previews: List<PlaylistEntry>)

public const val PREVIEW_COUNT: Int = 3

private val builtinNames = mapOf(BuiltinPlaylist.LIKED to "Liked", BuiltinPlaylist.DISLIKED to "Disliked", BuiltinPlaylist.WATCH_LATER to "Watch later")

/** Idempotent: the unique index on builtin makes a second insert a no-op. */
internal suspend fun Library.ensureBuiltins() {
    db.playlists().insertIgnore(BuiltinPlaylist.entries.map { Playlist(id = builtinPlaylistId(it), name = builtinNames.getValue(it), builtin = it, createdAtMillis = clock()) })
}

/** Built-ins first (LIKED, DISLIKED, WATCH_LATER), then user playlists oldest first. */
// shortcut: counts are computed in memory over all entries; move to SQL if playlists grow large.
public fun Library.playlists(): Flow<List<PlaylistSummary>> =
    combine(db.playlists().observe(), db.playlists().observeAllEntries()) { ps, es ->
        val byList = es.groupBy { it.playlistId }
        ps.map { p ->
            val items = byList[p.id].orEmpty()
            PlaylistSummary(p, items.size, items.sortedBy { it.position }.take(PREVIEW_COUNT))
        }
    }.onStart { ensureBuiltins() }

public fun Library.playlistEntries(id: Long): Flow<List<PlaylistEntry>> = db.playlists().observeEntries(id)

public fun Library.playlistsContaining(item: PlayItem): Flow<Set<Long>> =
    db.playlists().observeContaining(item.source, item.itemId).map { it.toSet() }

public fun Library.builtinsContaining(item: PlayItem): Flow<Set<BuiltinPlaylist>> =
    combine(db.playlists().observe(), playlistsContaining(item)) { ps, ids ->
        ps.filter { it.id in ids }.mapNotNull { it.builtin }.toSet()
    }

public suspend fun Library.builtinPlaylist(b: BuiltinPlaylist): Playlist {
    ensureBuiltins()
    return checkNotNull(db.playlists().builtin(b))
}

public suspend fun Library.createPlaylist(name: String): Long {
    val n = name.trim()
    require(n.isNotEmpty()) { "Playlist name is blank" }
    return db.playlists().insert(Playlist(name = n, createdAtMillis = clock()))
}

public suspend fun Library.renamePlaylist(id: Long, name: String) {
    val n = name.trim()
    require(n.isNotEmpty()) { "Playlist name is blank" }
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            requireUserPlaylist(id)
            require(db.playlists().get(id)?.synced != true) { "A synced playlist is read-only" }
            db.playlists().rename(id, n)
        }
    }
}

/** Entries go with it (cascade). */
public suspend fun Library.deletePlaylist(id: Long) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            requireUserPlaylist(id)
            db.playlists().delete(id)
        }
    }
}

/** Appends; no-op if already in the playlist. */
public suspend fun Library.addToPlaylist(id: Long, item: PlayItem) {
    db.useWriterConnection { tx -> tx.immediateTransaction { add(id, item) } }
}

/** On a smart playlist the item is remembered, so its rules never collect it again. */
public suspend fun Library.removeFromPlaylist(id: Long, source: String, itemId: String) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val p = db.playlists().get(id)
            require(p?.synced != true) { "A synced playlist is read-only" }
            if (p?.smart == true) db.playlists().insertExclusions(listOf(SmartExclusion(id, source, itemId)))
            db.playlists().deleteEntry(id, source, itemId)
        }
    }
}

public suspend fun Library.setInPlaylist(id: Long, item: PlayItem, on: Boolean) {
    if (on) addToPlaylist(id, item) else removeFromPlaylist(id, item.source, item.itemId)
}

/** Returns the new membership. */
public suspend fun Library.toggleBuiltin(b: BuiltinPlaylist, item: PlayItem): Boolean {
    val id = builtinPlaylist(b).id
    return db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val inside = db.playlists().contains(id, item.source, item.itemId)
            if (inside) db.playlists().deleteEntry(id, item.source, item.itemId) else add(id, item)
            !inside
        }
    }
}

public fun PlaylistEntry.toPlayItem(): PlayItem =
    PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, episode = episode)

private suspend fun Library.requireUserPlaylist(id: Long) {
    val p = db.playlists().get(id) ?: return
    require(p.builtin == null) { "Built-in playlists cannot be renamed or deleted" }
}

/** Call inside a transaction. */
private suspend fun Library.add(id: Long, item: PlayItem) {
    require(db.playlists().get(id)?.synced != true) { "A synced playlist is read-only" }
    require(db.playlists().get(id)?.smart != true) { "A smart playlist fills from its rules" }
    // why: like and dislike are mutually exclusive (grill Q6).
    val opposite = when (db.playlists().get(id)?.builtin) {
        BuiltinPlaylist.LIKED -> BuiltinPlaylist.DISLIKED
        BuiltinPlaylist.DISLIKED -> BuiltinPlaylist.LIKED
        else -> null
    }
    opposite?.let { o -> db.playlists().builtin(o)?.let { db.playlists().deleteEntry(it.id, item.source, item.itemId) } }
    val position = (db.playlists().maxPosition(id) ?: -1) + 1
    db.playlists().insertEntry(
        PlaylistEntry(id, item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail, item.durationSeconds, position, clock(), item.episode),
    )
}
