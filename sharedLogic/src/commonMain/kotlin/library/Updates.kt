package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry

/** How long an update stays in the Updates tab. */
internal const val UPDATES_KEEP_MILLIS: Long = 90L * 24 * 60 * 60 * 1000

/** The uploads one refresh round found, newest published first. */
public data class UpdateRound(val atMillis: Long, val entries: List<UpdateEntry>) {
    val unread: Int get() = entries.count { it.readAtMillis == null }
}

/** [entries] grouped by the round that saw them, newest round first, each round's items newest published first. */
public fun groupRounds(entries: List<UpdateEntry>): List<UpdateRound> = entries.groupBy { it.roundAtMillis }.toList().sortedByDescending { it.first }
    .map { (at, list) -> UpdateRound(at, list.sortedWith(compareByDescending<UpdateEntry> { it.publishedAtMillis ?: 0 }.thenBy { it.itemId })) }
