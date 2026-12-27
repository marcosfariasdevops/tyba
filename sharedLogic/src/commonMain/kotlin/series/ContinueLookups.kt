package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How long a Continue that stopped short asks for nothing more, so a page opened again, or a second look at the same one, is no second round of requests. */
private const val STOPPED_MILLIS = 60_000L

/** The entries whose stop is remembered, the newest. */
private const val KEPT_STOPS = 100

/** The lookups of what Continue plays (docs/library.md): several at once for the same entry are one, whose answer they share. */
internal class ContinueLookups(private val clock: () -> Long) {
    private class Lookup {
        val lock = Mutex()
        var users = 0
        var found: Result<SeriesContinue?>? = null
    }

    private val lock = Mutex()
    private val running = mutableMapOf<Pair<String, String>, Lookup>()
    private val stops = LinkedHashMap<Pair<String, String>, Long>()

    /** What [find] finds after [last], or found for the one who asked at the same time. */
    suspend fun after(last: HistoryEntry, find: suspend () -> SeriesContinue?): SeriesContinue? {
        val key = last.source to last.itemId
        val lookup = lock.withLock { running.getOrPut(key) { Lookup() }.also { it.users++ } }
        try {
            return lookup.lock.withLock { (lookup.found ?: Result.success(find()).also { lookup.found = it }).getOrNull() }
        } finally {
            withContext(NonCancellable) { lock.withLock { if (--lookup.users == 0) running.remove(key) } }
        }
    }

    /** Remembers that the lookup after [last] stopped before it could tell. */
    suspend fun stopped(last: HistoryEntry): Unit = lock.withLock {
        val key = last.source to last.itemId
        stops.remove(key)
        stops[key] = clock()
        if (stops.size > KEPT_STOPS) stops.remove(stops.keys.first())
    }

    suspend fun stoppedLately(last: HistoryEntry): Boolean = lock.withLock { stops[last.source to last.itemId] }?.let { isFresh(it, clock(), STOPPED_MILLIS) } == true
}
