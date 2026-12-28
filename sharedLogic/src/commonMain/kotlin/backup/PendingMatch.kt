package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import kotlin.math.abs

/**
 * Each of [pending] with the item of [items] it names: by chapter link first, then by section and number when exactly one item not yet matched has them.
 * [seasons]: the series has several sections, so an episode with no season in its entry can be of any.
 */
internal fun matchPending(pending: List<PendingProgress>, items: List<Item>, seasons: Boolean = false): List<Pair<PendingProgress, Item>> {
    val taken = mutableSetOf<Item>()
    val out = mutableListOf<Pair<PendingProgress, Item>>()
    val rest = mutableListOf<PendingProgress>()
    for (p in pending) {
        val hit = items.firstOrNull { it !in taken && chapterPath(it.url) == p.chapterUrl }
        if (hit == null) {
            rest += p
        } else {
            taken += hit
            out += p to hit
        }
    }
    for (p in rest) {
        val n = p.number ?: continue
        val same = items.filter { it !in taken && it.entry?.number?.let { m -> abs(m - n) < 1e-6 } == true && p.fits(it, rest, seasons) }
        val hit = same.singleOrNull() ?: continue
        taken += hit
        out += p to hit
    }
    return out
}

private fun PendingProgress.fits(item: Item, all: List<PendingProgress>, seasons: Boolean): Boolean {
    val at = item.entry?.section
    // why: the number of an episode starts again in each season, and one with no season is of the first
    if (!item.type.readable) return (at != null || !seasons) && (section ?: 1) == (at ?: 1)
    if (section == null || at != null) return section == null || section == at
    return all.none { it.number == number && it.section != null && it.section != section }
}
