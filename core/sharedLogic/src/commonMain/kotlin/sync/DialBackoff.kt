package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap

internal const val DIAL_BASE_MILLIS = 15_000L
internal const val DIAL_MAX_MILLIS = 15 * 60_000L

/** A dialed session that ends in a Bye or an error within this long counts as a failed dial. */
internal const val SHORT_SESSION_MILLIS = 30_000L

/** Whether a session that [lastedMillis] long was a failed dial for the backoff (docs/sync.md): it ended in a Bye or an error, and soon. */
internal fun sessionFailed(endedWithBye: Boolean, threw: Boolean, lastedMillis: Long): Boolean = (endedWithBye || threw) && lastedMillis < SHORT_SESSION_MILLIS

/** When each member may be dialed again after failed dials (docs/sync.md): 15 s after the first failure, doubling up to 15 min. Thread-safe. */
internal class DialBackoff(
    private val clock: () -> Long,
    private val base: Long = DIAL_BASE_MILLIS,
    private val max: Long = DIAL_MAX_MILLIS,
) {
    private class Entry(val failures: Int, val nextAt: Long)

    private val entries = concurrentMap<String, Entry>()

    /** True with no failure recorded, or once the member's wait is over. */
    fun due(id: String): Boolean = entries[id]?.let { clock() >= it.nextAt } ?: true

    fun failed(id: String) {
        val now = clock()
        entries.update(id) { _, e ->
            val failures = (e?.failures ?: 0) + 1
            // why: past 20 doublings the wait is capped anyway, and a longer shift would overflow
            val wait = if (failures > 20) max else (base shl (failures - 1)).coerceAtMost(max)
            Entry(failures, now + wait)
        }
    }

    fun succeeded(id: String) {
        entries.remove(id)
    }

    fun reset(id: String) {
        entries.remove(id)
    }

    fun resetAll() {
        entries.clear()
    }

    /** Millis until the soonest of [ids] is due; 0 if one is due now; null when none has a wait. */
    fun nextDueIn(ids: Collection<String>): Long? {
        val now = clock()
        return ids.mapNotNull { entries[it] }.minOfOrNull { (it.nextAt - now).coerceAtLeast(0) }
    }
}
