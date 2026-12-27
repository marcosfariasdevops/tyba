package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

/**
 * The changes of a pull that wait for their parent row (ADR 0007). A page writes only those whose parent it brings: writing every waiting
 * row again with each page would make a pull cost the square of its length.
 */
internal class HeldRows {
    private class Held(val change: Change, val parents: List<RowKey>)

    private val rows = LinkedHashMap<RowKey, Held>()
    private val byParent = HashMap<RowKey, MutableSet<RowKey>>()

    // why: the user may turn the parent's type on before the pull ends, and the next session then has to get these rows again
    private val dropped = HashMap<String, Long>()

    /** The lowest log position among the waiting and the dropped changes, only of [table] when given; null when there are none. */
    fun lowestSeq(table: String? = null): Long? = listOfNotNull(
        rows.values.filter { table == null || it.change.table == table }.minOfOrNull { it.change.seq },
        dropped.filterKeys { table == null || it == table }.values.minOrNull(),
    ).minOrNull()

    /** Forgets [change] but for its place in the log, until [releaseAll]. */
    fun drop(change: Change) {
        dropped[change.table] = minOf(dropped[change.table] ?: change.seq, change.seq)
    }

    fun hold(change: Change, parents: List<RowKey>) {
        val key = RowKey(change.table, change.pk)
        rows[key] = Held(change, parents)
        for (p in parents) byParent.getOrPut(p) { LinkedHashSet() } += key
    }

    /** Takes out the changes whose parent [page] brings, and those of a row it changes again. */
    fun release(page: List<Change>): List<Change> = page.flatMap { ch ->
        val key = RowKey(ch.table, ch.pk)
        listOfNotNull(take(key)) + byParent[key].orEmpty().toList().mapNotNull(::take)
    }

    /** Takes every waiting change out, for the last page. */
    fun releaseAll(): List<Change> {
        dropped.clear()
        return rows.keys.toList().mapNotNull(::take)
    }

    private fun take(key: RowKey): Change? {
        val held = rows.remove(key) ?: return null
        for (p in held.parents) {
            val children = byParent[p] ?: continue
            children -= key
            if (children.isEmpty()) byParent -= p
        }
        return held.change
    }
}
