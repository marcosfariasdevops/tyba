package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import kotlin.math.abs

/** Each of [pending] with the item of [items] it names: by chapter link first, then by number when exactly one item not yet matched has it. */
internal fun matchPending(pending: List<PendingProgress>, items: List<Item>): List<Pair<PendingProgress, Item>> {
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
        val same = items.filter { it !in taken && it.entry?.number?.let { m -> abs(m - n) < 1e-6 } == true }
        val hit = same.singleOrNull() ?: continue
        taken += hit
        out += p to hit
    }
    return out
}
