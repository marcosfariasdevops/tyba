package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceDao

/** The key that what is saved of the work of [seriesId] on [source] is under: its home's, or its own when it was never joined. */
internal suspend fun WorkSourceDao.homeKey(source: String, seriesId: String): WorkKey = homeOf(source, seriesId) ?: WorkKey(source, seriesId)

private val byKey = compareBy<WorkKey>({ it.source }, { it.seriesId })

/**
 * The home of the work of every source in [links], where each points at the source it was joined to (ADR 0030). Joins made on two
 * devices can form a chain or a cycle: a chain ends at its last source, and a cycle at its smallest key, so every device agrees.
 */
public fun workHomes(links: Map<WorkKey, WorkKey>): Map<WorkKey, WorkKey> = (links.keys + links.values).associateWith { homeOf(it, links) }

private fun homeOf(start: WorkKey, links: Map<WorkKey, WorkKey>): WorkKey {
    val seen = mutableListOf<WorkKey>()
    var at = start
    while (at !in seen) {
        seen += at
        val next = links[at]
        if (next == null || next == at) return at
        at = next
    }
    return seen.drop(seen.indexOf(at)).minWith(byKey)
}
