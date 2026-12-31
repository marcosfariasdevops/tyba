package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartRules
import kotlinx.coroutines.flow.Flow

@Dao
public interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY builtin IS NULL, CASE builtin WHEN 'LIKED' THEN 0 WHEN 'DISLIKED' THEN 1 WHEN 'WATCH_LATER' THEN 2 ELSE 3 END, createdAtMillis, id")
    public fun observe(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlists ORDER BY builtin IS NULL, CASE builtin WHEN 'LIKED' THEN 0 WHEN 'DISLIKED' THEN 1 WHEN 'WATCH_LATER' THEN 2 ELSE 3 END, createdAtMillis, id")
    public suspend fun list(): List<Playlist>

    @Query("SELECT * FROM playlists WHERE id = :id")
    public suspend fun get(id: Long): Playlist?

    @Query("SELECT * FROM playlists WHERE builtin = :b")
    public suspend fun builtin(b: BuiltinPlaylist): Playlist?

    @Insert public suspend fun insert(p: Playlist): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(ps: List<Playlist>)

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    public suspend fun rename(id: Long, name: String)

    @Query("SELECT * FROM playlists WHERE remoteSource = :source AND remoteId = :remoteId")
    public suspend fun byRemote(source: String, remoteId: String): Playlist?

    @Query("SELECT * FROM playlists WHERE remoteSource IS NOT NULL")
    public suspend fun listSynced(): List<Playlist>

    @Query("UPDATE playlists SET syncedAtMillis = :at WHERE id = :id")
    public suspend fun setSynced(id: Long, at: Long)

    @Query("UPDATE playlists SET remoteCreatorId = :creatorId, remoteCreatorName = :name, remoteCreatorAvatar = :avatar WHERE id = :id")
    public suspend fun setRemoteCreator(id: Long, creatorId: String, name: String?, avatar: String?)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    public suspend fun deleteEntries(playlistId: Long)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position")
    public suspend fun entries(playlistId: Long): List<PlaylistEntry>

    /** The position that ends the page of [limit] items of [playlistId] that starts at the position [first]; null when no item is left. */
    @Query("SELECT MAX(position) FROM (SELECT position FROM playlist_items WHERE playlistId = :playlistId AND position >= :first ORDER BY position LIMIT :limit)")
    public suspend fun pageEnd(playlistId: Long, first: Long, limit: Int): Long?

    /** The items of [playlistId] at the positions [first]..[last], in order, for a reader that takes a playlist a page at a time. */
    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId AND position BETWEEN :first AND :last ORDER BY position")
    public suspend fun page(playlistId: Long, first: Long, last: Long): List<PlaylistEntry>

    /** The items of [playlistId] among [itemIds] of [source]. */
    @Query("SELECT source, itemId FROM playlist_items WHERE playlistId = :playlistId AND source = :source AND itemId IN (:itemIds)")
    public suspend fun among(playlistId: Long, source: String, itemIds: List<String>): List<ItemKey>

    @Query("DELETE FROM playlists WHERE id = :id")
    public suspend fun delete(id: Long)

    @Query("DELETE FROM playlists")
    public suspend fun deleteAll()

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position")
    public fun observeEntries(playlistId: Long): Flow<List<PlaylistEntry>>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId, position")
    public fun observeAllEntries(): Flow<List<PlaylistEntry>>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId, position")
    public suspend fun listEntries(): List<PlaylistEntry>

    @Query("SELECT playlistId FROM playlist_items WHERE source = :source AND itemId = :itemId")
    public fun observeContaining(source: String, itemId: String): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM playlist_items WHERE playlistId = :playlistId AND source = :source AND itemId = :itemId)")
    public suspend fun contains(playlistId: Long, source: String, itemId: String): Boolean

    @Query("SELECT MAX(position) FROM playlist_items WHERE playlistId = :playlistId")
    public suspend fun maxPosition(playlistId: Long): Int?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertEntry(e: PlaylistEntry)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertEntries(es: List<PlaylistEntry>)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND source = :source AND itemId = :itemId")
    public suspend fun deleteEntry(playlistId: Long, source: String, itemId: String)

    @Query("SELECT * FROM playlists WHERE rules IS NOT NULL")
    public suspend fun listSmart(): List<Playlist>

    @Query("UPDATE playlists SET rules = :rules WHERE id = :id")
    public suspend fun setRules(id: Long, rules: SmartRules?)

    @Query("SELECT * FROM smart_exclusions")
    public suspend fun listExclusions(): List<SmartExclusion>

    @Query("SELECT * FROM smart_exclusions WHERE playlistId = :playlistId")
    public suspend fun exclusions(playlistId: Long): List<SmartExclusion>

    /** The entries and exclusions of [playlistId] among [itemIds], from any source. */
    @Query("SELECT source, itemId FROM playlist_items WHERE playlistId = :playlistId AND itemId IN (:itemIds) UNION SELECT source, itemId FROM smart_exclusions WHERE playlistId = :playlistId AND itemId IN (:itemIds)")
    public suspend fun knownAmong(playlistId: Long, itemIds: List<String>): List<ItemKey>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertExclusions(es: List<SmartExclusion>)

    @Query("SELECT * FROM playlist_folders ORDER BY createdAtMillis, id")
    public fun observeFolders(): Flow<List<PlaylistFolder>>

    @Query("SELECT * FROM playlist_folders ORDER BY createdAtMillis, id")
    public suspend fun listFolders(): List<PlaylistFolder>

    @Query("SELECT * FROM playlist_folder_members")
    public fun observeFolderMembers(): Flow<List<PlaylistFolderMember>>

    @Query("SELECT * FROM playlist_folder_members")
    public suspend fun listFolderMembers(): List<PlaylistFolderMember>

    @Insert public suspend fun insertFolder(f: PlaylistFolder): Long

    @Query("UPDATE playlist_folders SET name = :name WHERE id = :id")
    public suspend fun renameFolder(id: Long, name: String)

    @Query("DELETE FROM playlist_folders WHERE id = :id")
    public suspend fun deleteFolder(id: Long)

    @Query("DELETE FROM playlist_folders")
    public suspend fun deleteAllFolders()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertFolderMembers(ms: List<PlaylistFolderMember>)

    @Query("DELETE FROM playlist_folder_members WHERE folderId = :folderId AND playlistId = :playlistId")
    public suspend fun deleteFolderMember(folderId: Long, playlistId: Long)
}
