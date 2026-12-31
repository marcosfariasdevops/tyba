package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Playlists (docs/library.md): the built-in Liked, Disliked and Watch later, the user's own, smart playlists that fill from their rules,
 * playlists synced from a source, the folders that tag them, and the mosaic thumbnails of remote playlists.
 */
public interface PlaylistRepository {
    /** In-memory mosaic thumbnails of remote playlists, filled by [playlistThumbnails]; lives as long as this repository. */
    public val thumbnailCache: PlaylistThumbnailCache

    /** Built-ins first (LIKED, DISLIKED, WATCH_LATER), then user playlists oldest first. */
    public fun playlists(): Flow<List<PlaylistSummary>>

    public fun playlistEntries(id: Long): Flow<List<PlaylistEntry>>

    /** The entries of every playlist, each playlist's in its order. */
    public fun entries(): Flow<List<PlaylistEntry>>

    public fun playlistsContaining(item: PlayItem): Flow<Set<Long>>

    public fun builtinsContaining(item: PlayItem): Flow<Set<BuiltinPlaylist>>

    public suspend fun builtinPlaylist(b: BuiltinPlaylist): Playlist

    public suspend fun createPlaylist(name: String): Long

    public suspend fun renamePlaylist(id: Long, name: String)

    /** Entries go with it (cascade). */
    public suspend fun deletePlaylist(id: Long)

    /** Appends; no-op if already in the playlist. */
    public suspend fun addToPlaylist(id: Long, item: PlayItem)

    /** On a smart playlist the item is remembered, so its rules never collect it again. */
    public suspend fun removeFromPlaylist(id: Long, source: String, itemId: String)

    public suspend fun setInPlaylist(id: Long, item: PlayItem, on: Boolean)

    /** Returns the new membership. */
    public suspend fun toggleBuiltin(b: BuiltinPlaylist, item: PlayItem): Boolean

    /** Oldest first. */
    public fun playlistFolders(): Flow<List<FolderSummary>>

    public suspend fun createFolder(name: String): Long

    public suspend fun renameFolder(id: Long, name: String)

    /** Its playlists stay. */
    public suspend fun deleteFolder(id: Long)

    public suspend fun setInFolder(folderId: Long, playlistId: Long, on: Boolean)

    /** [ref].thumbnails when it has any; else the cached or freshly fetched first page's first PREVIEW_COUNT thumbnails. A failed fetch caches an empty list (no retry this session) and returns it. */
    public suspend fun playlistThumbnails(source: String, ref: PlaylistRef): List<String?>

    /** Creates the playlist and collects the matching items already in the feed. */
    public suspend fun createSmartPlaylist(name: String, rules: SmartRules): Long

    /** Items that no longer match stay; [removeUnmatched] drops them. New matches in the feed are collected. */
    public suspend fun setSmartRules(id: Long, rules: SmartRules)

    /** Entries in playlist order, flagged against the playlist's current rules. */
    public fun playlistItems(id: Long): Flow<List<PlaylistItem>>

    public suspend fun removeUnmatched(id: Long)

    public suspend fun resolvePlaylistLink(url: String): Pair<String, PlaylistRef>?

    public suspend fun addSyncedPlaylist(source: String, ref: PlaylistRef): Long

    public suspend fun syncPlaylist(id: Long)

    public suspend fun syncDuePlaylists()

    /** Runs until cancelled: synced playlists follow their source while the app is open, checking every [every]. */
    public suspend fun runPlaylistSync(every: Duration = 30.minutes)

    public suspend fun clonePlaylist(id: Long, name: String): Long

    /** Adds the built-in playlists that are missing. Idempotent: the unique index on builtin makes a second insert a no-op. */
    public suspend fun ensureBuiltins()
}
