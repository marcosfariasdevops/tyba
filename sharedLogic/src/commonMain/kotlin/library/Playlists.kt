package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** [previews]: the first [PREVIEW_COUNT] entries in playlist order. */
public data class PlaylistSummary(val playlist: Playlist, val count: Int, val previews: List<PlaylistEntry>)

public const val PREVIEW_COUNT: Int = 3

private val builtinNames = mapOf(BuiltinPlaylist.LIKED to "Liked", BuiltinPlaylist.DISLIKED to "Disliked", BuiltinPlaylist.WATCH_LATER to "Watch later")

/** Idempotent: the unique index on builtin makes a second insert a no-op. */
internal suspend fun Library.ensureBuiltins() {
    db.playlists().insertIgnore(BuiltinPlaylist.entries.map { Playlist(id = builtinPlaylistId(it), name = builtinNames.getValue(it), builtin = it, createdAtMillis = clock()) })
}
