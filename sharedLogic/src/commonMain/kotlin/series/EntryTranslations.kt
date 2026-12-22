package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item

/** One entry of a work as one row (ADR 0019): every translation of it, the one a tap opens first. */
public data class EntryTranslations(val key: String, val translations: List<Item>) {
    init {
        require(translations.isNotEmpty())
    }

    /** The translation a tap opens. The row is read or downloaded when any of the translations is. */
    val shown: Item get() = translations.first()
    val itemIds: List<String> get() = translations.map { it.id }

    /** The translations' language tags, in translation order, once each (case-insensitive), blanks and nulls left out. */
    val languages: List<String> get() = translations.mapNotNull { it.language?.takeIf(String::isNotBlank) }.distinctBy { it.lowercase() }

    /**
     * The translations to change when the whole entry is marked finished, or not. An entry is finished once one translation is [done], as its row shows it,
     * so finishing takes the shown one, and none when one is done already; the other way takes every one that is done.
     */
    public fun toMark(finished: Boolean, done: (Item) -> Boolean): List<Item> = if (finished) listOf(shown).takeIf { translations.none(done) }.orEmpty() else translations.filter(done)
}

/** The key two items share when they are the same entry (same section and number); an entry without a number is its own. */
internal fun Item.entryKey(): String = entry?.takeIf { it.number != null }?.let { "entry:${it.sectionId}:${it.number}" } ?: "item:$id"

/**
 * Groups the items into entries (ADR 0019): same section and number, whatever the position or page, each group where its first member appears and its
 * translations in the order of [languages] (ties and unknown languages keep the source's order). An item without an entry number stays alone.
 */
public fun List<Item>.byEntry(languages: List<String>): List<EntryTranslations> {
    val groups = LinkedHashMap<String, MutableList<Item>>()
    for (item in this) groups.getOrPut(item.entryKey()) { mutableListOf() } += item
    return groups.map { (key, items) -> EntryTranslations(key, items.distinctBy { it.id }.sortedBy { languageRank(it.language, languages) }) }
}
