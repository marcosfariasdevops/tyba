package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.paged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref

public const val DOWNLOAD_AHEAD_SETTING: String = "downloads.ahead"
public const val MAX_DOWNLOAD_AHEAD: Int = 10

/** How many chapters after the one open to keep downloaded (ADR 0010); 0, the default, is off. */
public val DownloadAheadPref: Pref<Int> =
    Pref(DOWNLOAD_AHEAD_SETTING, PrefScope.SYNCED, 0, Int::toString) { it.toIntOrNull()?.takeIf { v -> v in 0..MAX_DOWNLOAD_AHEAD } }

public const val DELETE_READ_SETTING: String = "downloads.deleteRead"

/** Whether a read chapter's download is deleted once another chapter of the work is opened (ADR 0010); off by default. */
public val DeleteReadPref: Pref<Boolean> = boolPref(DELETE_READ_SETTING, PrefScope.SYNCED, false)

/**
 * Up to [count] chapters after [currentId], each found by [next] from the one before it, in that order.
 * [next] gets the entry of the chapter before and its id; a chapter without an entry passes on the previous one.
 * Stops early at the end or when a source cycles back to a chapter already seen.
 */
public suspend fun chaptersAhead(currentId: String, ref: EntryRef, count: Int, next: suspend (EntryRef, String) -> Item?): List<Item> {
    val found = mutableListOf<Item>()
    val seen = mutableSetOf(currentId)
    var id = currentId
    var at = ref
    while (found.size < count) {
        val item = next(at, id) ?: break
        if (!seen.add(item.id)) break
        found += item
        id = item.id
        at = item.entry ?: at
    }
    return found
}

/**
 * The rows to delete while chapter [currentId] of the work [seriesId] on [source] is open: finished, unpinned
 * downloads of paged chapters of that work whose key is in [finished], other than the open one. Keeps the order of [rows].
 */
public fun readToDelete(rows: List<DownloadEntry>, source: String, seriesId: String, currentId: String, finished: Set<String>): List<DownloadEntry> = rows.filter {
    it.source == source &&
        it.entry?.seriesId == seriesId &&
        it.type.paged &&
        it.status == DownloadStatus.DONE &&
        !it.pinned &&
        downloadKey(it.source, it.itemId) in finished &&
        it.itemId != currentId
}
