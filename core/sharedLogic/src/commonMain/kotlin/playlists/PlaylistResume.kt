package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress

/** Where a playlist goes on: at the item in place [index], with its history row in [seen] when it was opened before. */
public data class PlaylistResume(val index: Int, val seen: HistoryEntry? = null)

/**
 * Where to go on in [items], from the history rows by "source/itemId" ([watched]): at the item opened last while it is not finished, else at the next one
 * after it that is not. Null when none was opened, or nothing after the last one is left.
 */
public fun playlistResume(items: List<PlayItem>, watched: Map<String, HistoryEntry>): PlaylistResume? {
    val rows = items.map { watched["${it.source}/${it.itemId}"] }
    val last = rows.indices.filter { rows[it] != null }.maxByOrNull { rows[it]?.lastWatchedAtMillis ?: 0 } ?: return null
    val at = (last..items.lastIndex).firstOrNull { rows[it]?.progress?.finished != true } ?: return null
    return PlaylistResume(at, rows[at])
}
