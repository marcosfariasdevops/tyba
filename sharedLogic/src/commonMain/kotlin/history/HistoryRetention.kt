package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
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

internal suspend fun PrefStore.recordsHistory(source: String): Boolean = !prefValue(HistoryPausedPref) && prefValue(historyRecordPref(source))
