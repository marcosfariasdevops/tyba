package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock

private const val MAX_ENTRIES = 500

/** In-memory mosaic thumbnails of remote playlists, by (source, playlist id); lives as long as the playlist repository that holds it. */
public class PlaylistThumbnailCache internal constructor() {
    private val lock = newLock()
    private val map = object : LinkedHashMap<Pair<String, String>, List<String?>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, List<String?>>) = size > MAX_ENTRIES
    }

    public fun peek(source: String, playlistId: String): List<String?>? = lock.withLock { map[source to playlistId] }

    internal fun put(source: String, playlistId: String, thumbnails: List<String?>) {
        lock.withLock { map[source to playlistId] = thumbnails }
    }
}
