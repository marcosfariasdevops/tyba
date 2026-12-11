package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.withoutSyncDeletes

/** How long a history row is kept after it was last watched (docs/library.md). */
public enum class Retention(public val days: Int?) {
    FOREVER(null),
    DAYS_7(7),
    DAYS_30(30),
    DAYS_90(90),
    YEAR(365),
}

/** Synced; ends up as the rule of every source that has no [historyKeepPref] of its own. */
public val HistoryKeepPref: Pref<Retention> = enumPref("history.keep", PrefScope.SYNCED, Retention.FOREVER)

/** Whether history records [source] (on by default); off stops new rows, the old ones stay. */
public fun historyRecordPref(source: String): Pref<Boolean> = boolPref("history.source.$source.record", PrefScope.SYNCED, true)

/** [source]'s own retention; null (the default) follows [HistoryKeepPref]. */
public fun historyKeepPref(source: String): Pref<Retention?> = Pref("history.source.$source.keep", PrefScope.SYNCED, null, { it?.name.orEmpty() }) { v -> Retention.entries.firstOrNull { it.name == v } }

/** The source's own retention when it has one, else the global one. */
public fun effectiveRetention(global: Retention, perSource: Retention?): Retention = perSource ?: global

/** Rows last watched before this are due for deletion; null when [retention] keeps them forever. */
public fun retentionCutoff(retention: Retention, nowMillis: Long): Long? = retention.days?.let { nowMillis - it * DAY_MILLIS }

internal suspend fun Library.recordsHistory(source: String): Boolean = !prefValue(HistoryPausedPref) && prefValue(historyRecordPref(source))

/**
 * Deletes the history rows older than their source's effective retention, with their part progress; watch sessions stay.
 * Retention is local to each device (ADR 0007): the deletes leave no tombstone, so a peer keeps its rows; a later edit from a peer
 * brings a row back and the next prune takes it again. A manual removal or clear still travels. Returns how many rows went.
 */
public suspend fun Library.pruneHistory(nowMillis: Long = clock()): Int {
    val global = prefValue(HistoryKeepPref)
    val cutoffs = db.history().sources().mapNotNull { s ->
        retentionCutoff(effectiveRetention(global, prefValue(historyKeepPref(s))), nowMillis)?.let { s to it }
    }
    // why: one write transaction, so observers see one change instead of two per row
    return db.useWriterConnection { tx ->
        tx.immediateTransaction {
            withoutSyncDeletes {
                var removed = 0
                for ((source, cutoff) in cutoffs) {
                    db.partProgress().deleteOfHistoryOlderThan(source, cutoff)
                    removed += db.history().deleteOlderThan(source, cutoff)
                }
                removed
            }
        }
    }
}

/** Clears [source]'s history, part progress and watch sessions, as [clearHistory] does for every source. */
public suspend fun Library.clearHistory(source: String) {
    db.history().deleteForSource(source)
    db.partProgress().deleteForSource(source)
    db.watchSessions().deleteForSource(source)
}
