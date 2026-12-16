package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key

private const val ACCENTED = "àáâãäåāăąçćčďđèéêëēėęěğìíîïīįıłñńňòóôõöøōőŕřśšşťùúûüūůűųýÿźżž"
private const val PLAIN = "aaaaaaaaacccddeeeeeeeegiiiiiiilnnnooooooooorrssstuuuuuuuuyyzzz"

private val FOLD: Map<Char, Char> = ACCENTED.indices.associate { ACCENTED[it] to PLAIN[it] }

/** Lower-cased with common Latin accents removed, so "Café" and "cafe" compare equal. */
internal fun foldForSearch(text: String): String = buildString(text.length) {
    for (c in text.lowercase()) append(FOLD[c] ?: c)
}

/**
 * The channels the group editor lists: those whose name contains [query] (case and accent insensitive), the ones [selected] first, then by name.
 * why: pure so the 1000+ channel ordering is tested without a screen.
 */
internal fun pickerRows(subs: List<Subscription>, selected: (SubKey) -> Boolean, query: String): List<Subscription> {
    val q = foldForSearch(query.trim())
    return subs.asSequence()
        .filter { q.isEmpty() || q in foldForSearch(it.name) }
        .map { Triple(it, selected(it.key), foldForSearch(it.name)) }
        .sortedWith(compareBy<Triple<Subscription, Boolean, String>> { !it.second }.thenBy { it.third })
        .map { it.first }
        .toList()
}
