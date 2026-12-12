package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** How long an update stays in the Updates tab. */
internal const val UPDATES_KEEP_MILLIS: Long = 90L * 24 * 60 * 60 * 1000

/** The uploads one refresh round found, newest published first. */
public data class UpdateRound(val atMillis: Long, val entries: List<UpdateEntry>) {
    val unread: Int get() = entries.count { it.readAtMillis == null }
}

/** [entries] grouped by the round that saw them, newest round first, each round's items newest published first. */
public fun groupRounds(entries: List<UpdateEntry>): List<UpdateRound> = entries.groupBy { it.roundAtMillis }.toList().sortedByDescending { it.first }
    .map { (at, list) -> UpdateRound(at, list.sortedWith(compareByDescending<UpdateEntry> { it.publishedAtMillis ?: 0 }.thenBy { it.itemId })) }

public fun Library.updateRounds(): Flow<List<UpdateRound>> = gated(db.updates().observe()).map(::groupRounds)

/** How many updates are unread; the Library destination's badge, counting only what the content gate leaves in the list. */
public fun Library.unreadUpdates(): Flow<Int> = gated(db.updates().observe()).map { rows -> rows.count { it.readAtMillis == null } }

public suspend fun Library.markUpdateRead(source: String, itemId: String): Unit = db.updates().markRead(source, itemId, clock())

public suspend fun Library.markAllUpdatesRead(): Unit = db.updates().markAllRead(clock())

/** Lists [items] as seen by the round at [roundAt] and drops what is older than [UPDATES_KEEP_MILLIS]. */
internal suspend fun Library.recordUpdates(items: List<FeedItem>, roundAt: Long) {
    db.updates().deleteBefore(clock() - UPDATES_KEEP_MILLIS)
    if (items.isEmpty()) return
    db.updates().insertIgnore(
        items.map {
            UpdateEntry(it.source, it.itemId, it.creatorId, it.creatorName, it.type, it.title, it.url, it.thumbnail, it.durationSeconds, it.publishedAtMillis, roundAt, entry = it.entry, thumbnails = it.thumbnails, contentRating = it.contentRating)
        },
    )
}
