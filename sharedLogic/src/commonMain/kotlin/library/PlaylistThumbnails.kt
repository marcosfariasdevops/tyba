package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import kotlinx.coroutines.CancellationException

private const val MAX_ENTRIES = 500

/** In-memory mosaic thumbnails of remote playlists, by (source, playlist id); lives as long as the Library. */
public class PlaylistThumbnailCache internal constructor() {
    private val map = object : LinkedHashMap<Pair<String, String>, List<String?>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, List<String?>>) = size > MAX_ENTRIES
    }

    public fun peek(source: String, playlistId: String): List<String?>? = synchronized(map) { map[source to playlistId] }

    internal fun put(source: String, playlistId: String, thumbnails: List<String?>) {
        synchronized(map) { map[source to playlistId] = thumbnails }
    }
}

/** [ref].thumbnails when it has any; else the cached or freshly fetched first page's first PREVIEW_COUNT thumbnails. A failed fetch caches an empty list (no retry this session) and returns it. */
public suspend fun Library.playlistThumbnails(source: String, ref: PlaylistRef): List<String?> {
    if (ref.thumbnails.isNotEmpty()) return ref.thumbnails
    playlistThumbs.peek(source, ref.id)?.let { return it }
    val thumbs = try {
        channels.remotePlaylist(source, ref.id).items.take(PREVIEW_COUNT).map { it.thumbnail }
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        emptyList()
    }
    playlistThumbs.put(source, ref.id, thumbs)
    return thumbs
}
