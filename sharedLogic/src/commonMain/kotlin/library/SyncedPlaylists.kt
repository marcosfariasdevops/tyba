package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

public const val SYNC_EVERY_MILLIS: Long = 6 * 60 * 60 * 1000L
public const val SYNC_ON_OPEN_MILLIS: Long = 5 * 60 * 1000L

// why: a source playlist can hold 5000 videos; 100 pages covers that and stops a cursor that never ends
private const val MAX_PAGES = 100

public suspend fun Library.resolvePlaylistLink(url: String): Pair<String, PlaylistRef>? {
    val link = url.trim()
    if (link.isEmpty()) return null
    var failure: Exception? = null
    for (ext in db.extensions().observeInstalled().first()) {
        try {
            callSourceOrNull(ext.id) { rt -> rt.resolvePlaylist(link)?.let { return ext.id to it } }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the extension knew the link but the playlist failed (private, deleted); its reason beats "no extension knows it"
            failure = e
        }
    }
    failure?.let { throw it }
    return null
}

public suspend fun Library.addSyncedPlaylist(source: String, ref: PlaylistRef): Long {
    val c = ref.creator
    val existing = db.playlists().byRemote(source, ref.id)?.id
    val id = existing
        ?: db.playlists().insert(Playlist(id = remotePlaylistId(source, ref.id), name = ref.title.ifBlank { ref.id }, createdAtMillis = clock(), remoteSource = source, remoteId = ref.id, remoteCreatorId = c?.id, remoteCreatorName = c?.name, remoteCreatorAvatar = c?.avatar))
    if (existing != null && c != null) db.playlists().setRemoteCreator(id, c.id, c.name, c.avatar)
    syncPlaylist(id)
    return id
}

public suspend fun Library.syncPlaylist(id: Long) {
    val p = db.playlists().get(id) ?: return
    val source = p.remoteSource ?: return
    val remoteId = checkNotNull(p.remoteId)
    val items = mutableListOf<Item>()
    callSource(source) { rt ->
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
            // why: the sync rewrites every row, but "added" should stay when the user first saw the item
            val addedAt = db.playlists().entries(id).associate { (it.source to it.itemId) to it.addedAtMillis }
            db.playlists().deleteEntries(id)
            db.playlists().insertEntries(
                items.distinctBy { it.id }.mapIndexed { i, item ->
                    item.toPlayItem(source).toEntry(id, i, addedAt[source to item.id] ?: now)
                },
            )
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

public suspend fun Library.syncDuePlaylists() {
    val now = clock()
    for (p in db.playlists().listSynced()) {
        if (p.syncedAtMillis != null && now - p.syncedAtMillis < SYNC_EVERY_MILLIS) continue
        try {
            syncPlaylist(p.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // why: offline or a broken extension; the playlist keeps its last copy and the next round retries
        }
    }
}

/** Runs until cancelled: synced playlists follow their source while the app is open, checking every [every]. */
public suspend fun Library.runPlaylistSync(every: Duration = 30.minutes) {
    while (true) {
        syncDuePlaylists()
        delay(every)
    }
}

public suspend fun Library.clonePlaylist(id: Long, name: String): Long {
    val n = name.trim()
    require(n.isNotEmpty()) { "Playlist name is blank" }
    return db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val copy = db.playlists().insert(Playlist(name = n, createdAtMillis = clock()))
            db.playlists().insertEntries(db.playlists().entries(id).map { it.copy(playlistId = copy) })
            copy
        }
    }
}

internal fun PlayItem.toEntry(playlistId: Long, position: Int, addedAtMillis: Long): PlaylistEntry = PlaylistEntry(playlistId, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, position, addedAtMillis, entry, thumbnails)
