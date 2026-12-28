package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolderMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SmartExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.builtinPlaylistId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.remotePlaylistId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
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

private val builtinNames = mapOf(BuiltinPlaylist.LIKED to "Liked", BuiltinPlaylist.DISLIKED to "Disliked", BuiltinPlaylist.WATCH_LATER to "Watch later")

// why: a source playlist can hold 5000 videos; 100 pages covers that and stops a cursor that never ends
private const val MAX_PAGES = 100

// why: when this device last found a synced playlist unchanged. Kept here and not in the playlist's row, which a peer is sent and which would then beat
// the peer's deletion of the playlist while its items lose to theirs (#2142). The DEVICE_PREFIX keeps it out of device sync
private const val CHECKED_PREFIX = "${DEVICE_PREFIX}playlist.checked."

// why: the check is stored as "checked/row", and holds only while the row keeps the time it had: a row saved again, restored or written by a peer
// under the same id is another list
private fun checkedValue(at: Long, rowSyncedAt: Long): String = "$at/$rowSyncedAt"

private fun Playlist.checked(value: String?): Playlist = value?.removeSuffix("/$syncedAtMillis")?.takeIf { it != value }?.toLongOrNull()?.let { copy(syncedAtMillis = it) } ?: this

internal class RoomPlaylistRepository(
    private val db: TybaDatabase,
    private val gatekeeper: ContentGatekeeper,
    private val channelRepository: ChannelRepository,
    private val feedWrites: FeedWrites,
    private val sourceCalls: SourceCalls,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : PlaylistRepository {

    override val thumbnailCache: PlaylistThumbnailCache = PlaylistThumbnailCache()

    // shortcut: counts are computed in memory over all entries; move to SQL if playlists grow large.
    override fun playlists(): Flow<List<PlaylistSummary>> = combine(db.playlists().observe(), entries(), db.settings().observePrefix(CHECKED_PREFIX).distinctUntilChanged()) { ps, es, checked ->
        val byList = es.groupBy { it.playlistId }
        val checkedAt = checked.associate { it.key to it.value }
        ps.map { p ->
            val items = byList[p.id].orEmpty()
            PlaylistSummary(p.checked(checkedAt[CHECKED_PREFIX + p.id]), items.size, items.sortedBy { it.position }.take(PREVIEW_COUNT), items)
        }
    }.onStart { ensureBuiltins() }

    override fun playlistEntries(id: Long): Flow<List<PlaylistEntry>> = gatekeeper.gated(db.playlists().observeEntries(id))

    override fun entries(): Flow<List<PlaylistEntry>> = gatekeeper.gated(db.playlists().observeAllEntries())

    override fun playlistsContaining(item: PlayItem): Flow<Set<Long>> = db.playlists().observeContaining(item.source, item.itemId).map { it.toSet() }

    override fun builtinsContaining(item: PlayItem): Flow<Set<BuiltinPlaylist>> = combine(db.playlists().observe(), playlistsContaining(item)) { ps, ids ->
        ps.filter { it.id in ids }.mapNotNull { it.builtin }.toSet()
    }

    override suspend fun builtinPlaylist(b: BuiltinPlaylist): Playlist {
        ensureBuiltins()
        return checkNotNull(db.playlists().builtin(b))
    }

    override suspend fun createPlaylist(name: String): Long {
        val n = name.trim()
        require(n.isNotEmpty()) { "Playlist name is blank" }
        return db.playlists().insert(Playlist(name = n, createdAtMillis = clock()))
    }

    override suspend fun renamePlaylist(id: Long, name: String) {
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

    override suspend fun deletePlaylist(id: Long) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                requireUserPlaylist(id)
                db.playlists().delete(id)
            }
        }
    }

    override suspend fun addToPlaylist(id: Long, item: PlayItem) {
        db.useWriterConnection { tx -> tx.immediateTransaction { add(id, item) } }
    }

    override suspend fun removeFromPlaylist(id: Long, source: String, itemId: String) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val p = db.playlists().get(id)
                require(p?.synced != true) { "A synced playlist is read-only" }
                if (p?.smart == true) db.playlists().insertExclusions(listOf(SmartExclusion(id, source, itemId)))
                db.playlists().deleteEntry(id, source, itemId)
            }
        }
    }

    override suspend fun setInPlaylist(id: Long, item: PlayItem, on: Boolean) {
        if (on) addToPlaylist(id, item) else removeFromPlaylist(id, item.source, item.itemId)
    }

    override suspend fun toggleBuiltin(b: BuiltinPlaylist, item: PlayItem): Boolean {
        val id = builtinPlaylist(b).id
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val inside = db.playlists().contains(id, item.source, item.itemId)
                if (inside) db.playlists().deleteEntry(id, item.source, item.itemId) else add(id, item)
                !inside
            }
        }
    }

    private suspend fun requireUserPlaylist(id: Long) {
        val p = db.playlists().get(id) ?: return
        require(p.builtin == null) { "Built-in playlists cannot be renamed or deleted" }
    }

    /** Call inside a transaction. */
    private suspend fun add(id: Long, item: PlayItem) {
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
        db.playlists().insertEntry(item.toPlaylistEntry(id, position, clock()))
    }

    override fun playlistFolders(): Flow<List<FolderSummary>> = combine(db.playlists().observeFolders(), db.playlists().observeFolderMembers()) { fs, ms ->
        val byFolder = ms.groupBy({ it.folderId }, { it.playlistId })
        fs.map { FolderSummary(it, byFolder[it.id].orEmpty().toSet()) }
    }

    override suspend fun createFolder(name: String): Long = db.playlists().insertFolder(PlaylistFolder(name = folderName(name), createdAtMillis = clock()))

    override suspend fun renameFolder(id: Long, name: String) {
        db.playlists().renameFolder(id, folderName(name))
    }

    override suspend fun deleteFolder(id: Long) {
        db.playlists().deleteFolder(id)
    }

    override suspend fun setInFolder(folderId: Long, playlistId: Long, on: Boolean) {
        if (on) {
            db.playlists().insertFolderMembers(listOf(PlaylistFolderMember(folderId, playlistId)))
        } else {
            db.playlists().deleteFolderMember(folderId, playlistId)
        }
    }

    private fun folderName(name: String): String = name.trim().also { require(it.isNotEmpty()) { "Folder name is blank" } }

    override suspend fun playlistThumbnails(source: String, ref: PlaylistRef): List<String?> {
        if (ref.thumbnails.isNotEmpty()) return ref.thumbnails
        thumbnailCache.peek(source, ref.id)?.let { return it }
        // why: user-triggered (a playlist on screen); a source that cannot show it gets no thumbnails, whatever it throws
        val thumbs = runCatchingExceptions {
            channelRepository.remotePlaylist(source, ref.id).items.take(PREVIEW_COUNT).map { it.thumbnail }
        }.getOrDefault(emptyList())
        thumbnailCache.put(source, ref.id, thumbs)
        return thumbs
    }

    override suspend fun createSmartPlaylist(name: String, rules: SmartRules): Long {
        val n = name.trim()
        require(n.isNotEmpty()) { "Playlist name is blank" }
        rules.validate()
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val id = db.playlists().insert(Playlist(name = n, createdAtMillis = clock(), rules = rules))
                feedWrites.collectSmart(db.feed().list(), checkNotNull(db.playlists().get(id)))
                id
            }
        }
    }

    override suspend fun setSmartRules(id: Long, rules: SmartRules) {
        rules.validate()
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val p = db.playlists().get(id) ?: return@immediateTransaction
                require(p.smart) { "Not a smart playlist" }
                db.playlists().setRules(id, rules)
                feedWrites.collectSmart(db.feed().list(), p.copy(rules = rules))
            }
        }
    }

    override fun playlistItems(id: Long): Flow<List<PlaylistItem>> = combine(gatekeeper.gated(db.playlists().observeEntries(id)), db.playlists().observe().map { ps -> ps.firstOrNull { it.id == id }?.rules }.distinctUntilChanged()) { entries, rules -> flagUnmatched(rules, entries) }

    override suspend fun removeUnmatched(id: Long) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val rules = db.playlists().get(id)?.rules ?: return@immediateTransaction
                for (i in flagUnmatched(rules, db.playlists().entries(id))) if (i.unmatched) db.playlists().deleteEntry(id, i.entry.source, i.entry.itemId)
            }
        }
    }

    override suspend fun resolvePlaylistLink(url: String): Pair<String, PlaylistRef>? {
        val link = url.trim()
        if (link.isEmpty()) return null
        var failure: Throwable? = null
        for (ext in db.extensions().observeInstalled().first()) {
            runCatchingExceptions {
                sourceCalls.callSourceOrNull(ext.id) { rt -> rt.resolvePlaylist(link)?.let { return ext.id to it } }
            }.onFailure { e ->
                // why: the extension knew the link but the playlist failed (private, deleted); its reason beats "no extension knows it"
                failure = e
            }
        }
        failure?.let { throw it }
        return null
    }

    override suspend fun addSyncedPlaylist(source: String, ref: PlaylistRef): Long {
        val c = ref.creator
        val existing = db.playlists().byRemote(source, ref.id)?.id
        val id = existing
            ?: db.playlists().insert(Playlist(id = remotePlaylistId(source, ref.id), name = ref.title.ifBlank { ref.id }, createdAtMillis = clock(), remoteSource = source, remoteId = ref.id, remoteCreatorId = c?.id, remoteCreatorName = c?.name, remoteCreatorAvatar = c?.avatar))
        if (existing != null && c != null) saveCreator(id, c)
        syncPlaylist(id)
        return id
    }

    // why: a changed row is sent to peers and beats a deletion of the playlist there, so its items are written again to go with it (#2142)
    private suspend fun saveCreator(id: Long, c: CreatorRef) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val p = db.playlists().get(id) ?: return@immediateTransaction
                if (p.remoteCreatorId == c.id && p.remoteCreatorName == c.name && p.remoteCreatorAvatar == c.avatar) return@immediateTransaction
                db.playlists().setRemoteCreator(id, c.id, c.name, c.avatar)
                rewrite(id, db.playlists().entries(id))
            }
        }
    }

    private suspend fun rewrite(id: Long, entries: List<PlaylistEntry>) {
        db.playlists().deleteEntries(id)
        for (chunk in entries.chunked(SAVEPOINT_ROWS)) db.playlists().insertEntries(chunk)
    }

    override suspend fun syncPlaylist(id: Long) {
        val p = db.playlists().get(id) ?: return
        val source = p.remoteSource ?: return
        val remoteId = checkNotNull(p.remoteId)
        val items = mutableListOf<Item>()
        sourceCalls.callSource(source) { rt ->
            var cursor: String? = null
            var pages = 0
            do {
                val page = rt.playlist(remoteId, cursor)
                items += page.items
                cursor = page.nextCursor
            } while (cursor != null && ++pages < MAX_PAGES)
        }
        val now = clock()
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                // why: a change rewrites every row, but "added" should stay when the user first saw the item
                val stored = db.playlists().entries(id)
                val addedAt = stored.associate { (it.source to it.itemId) to it.addedAtMillis }
                val entries = items.distinctBy { it.id }.mapIndexed { i, item -> item.toPlayItem(source).toPlaylistEntry(id, i, addedAt[source to item.id] ?: now) }
                // why: rewritten rows are all logged and sent to every peer again (#2142), so the same list is left alone once it has a time,
                // unless a row is held back from them after its type was long off (ADR 0007), which writing it again settles. The json_array key
                // of the playlist is "[id]" and those of its items start "[id,"
                val syncedAt = db.playlists().get(id)?.syncedAtMillis
                if (syncedAt != null && entries == stored && !db.sync().holdsBack("playlist_items", "[$id,", "[$id-") && !db.sync().holdsBack("playlists", "[$id]", "[$id]-")) {
                    db.settings().put(Setting(CHECKED_PREFIX + id, checkedValue(now, syncedAt)))
                    return@immediateTransaction
                }
                rewrite(id, entries)
                db.playlists().setSynced(id, now)
                // why: a playlist can mix channels; only guess the owner when the channel page did not say
                if (db.playlists().get(id)?.remoteCreatorId == null) {
                    val top = items.distinctBy { it.id }.mapNotNull { it.creator }.groupingBy { it.id }.eachCount()
                    val best = items.distinctBy { it.id }.firstNotNullOfOrNull { i -> i.creator?.takeIf { top[it.id] == top.values.max() } }
                    if (best != null) db.playlists().setRemoteCreator(id, best.id, best.name, null)
                }
            }
        }
    }

    override suspend fun syncDuePlaylists() {
        val now = clock()
        for (p in db.playlists().listSynced()) {
            val syncedAt = p.checked(db.settings().get(CHECKED_PREFIX + p.id)).syncedAtMillis
            if (syncedAt != null && now - syncedAt < SYNC_EVERY_MILLIS) continue
            // why: loop-bound; offline or a broken extension, so the playlist keeps its last copy and the next round retries; an Error is not caught, so it leaves as before
            runCatchingExceptions { syncPlaylist(p.id) }
        }
    }

    override suspend fun runPlaylistSync(every: Duration) {
        while (true) {
            syncDuePlaylists()
            delay(every)
        }
    }

    override suspend fun clonePlaylist(id: Long, name: String): Long {
        val n = name.trim()
        require(n.isNotEmpty()) { "Playlist name is blank" }
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val copy = db.playlists().insert(Playlist(name = n, createdAtMillis = clock()))
                for (chunk in db.playlists().entries(id).chunked(SAVEPOINT_ROWS)) db.playlists().insertEntries(chunk.map { it.copy(playlistId = copy) })
                copy
            }
        }
    }

    override suspend fun ensureBuiltins() {
        db.playlists().insertIgnore(BuiltinPlaylist.entries.map { Playlist(id = builtinPlaylistId(it), name = builtinNames.getValue(it), builtin = it, createdAtMillis = clock()) })
    }
}
