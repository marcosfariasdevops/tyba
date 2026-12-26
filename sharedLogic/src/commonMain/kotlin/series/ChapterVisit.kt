package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item

/**
 * What the reader's next and previous chapter visit (docs/reader.md): one release of each entry, and none the Distractions rules hide.
 * [languages] is the work's reading order (docs/library.md); [hidden] says whether a rule hides an item.
 */
public class ChapterVisit(private val languages: List<String>, private val hidden: (Item) -> Boolean = { false }) {
    /** The entry after [current] in [items]: its release to open, else null. [current] need not be visitable itself. */
    internal fun after(items: List<Item>, current: Item): Item? {
        val entries = entries(items, current)
        val at = entries.indexOfFirst { it.first == current.entryKey() }
        return if (at < 0) null else entries.drop(at + 1).firstNotNullOfOrNull { it.second }
    }

    /** The entry before [current] in [items]: its release to open, else null. */
    internal fun before(items: List<Item>, current: Item): Item? {
        val entries = entries(items, current)
        val at = entries.indexOfFirst { it.first == current.entryKey() }
        return if (at < 0) null else entries.take(at).lastNotNullOfOrNull { it.second }
    }

    /** The first entry of [items] that has a release to open, as that release. */
    internal fun first(items: List<Item>, current: Item): Item? = entries(items, current).firstNotNullOfOrNull { it.second }

    /** The last entry of [items] that has a release to open, as that release. */
    internal fun last(items: List<Item>, current: Item): Item? = entries(items, current).lastNotNullOfOrNull { it.second }

    /**
     * One release of each entry of [items], in their order: the item [openId] for its own entry, else the one [after] and [before] would open from it, or
     * a hidden one where the entry has no other. An entry with none to open is left out.
     */
    public fun releases(items: List<Item>, openId: String): List<Item> {
        val current = items.firstOrNull { it.id == openId }
        val own = current?.entryKey()
        return items.groupBy { it.entryKey() }.mapNotNull { (key, releases) -> if (key == own) current else choose(releases, current) ?: choose(releases, current, evenHidden = true) }
    }

    // why: ADR 0019 puts every release of an entry in one row, where its first release is listed; this is that order with the release to open
    private fun entries(items: List<Item>, current: Item): List<Pair<String, Item?>> = items.groupBy { it.entryKey() }.map { (key, releases) -> key to choose(releases, current) }

    /** The release to open, one that is hidden only with [evenHidden]: the current chapter's language, then its group, then the reading order, then the source's order. */
    private fun choose(releases: List<Item>, current: Item?, evenHidden: Boolean = false): Item? = releases.filter { it.openable && (evenHidden || !hidden(it)) }.withIndex().minWithOrNull(
        compareBy<IndexedValue<Item>>(
            { if (sameTag(it.value.language, current?.language)) 0 else 1 },
            { if (sameTag(it.value.group, current?.group)) 0 else 1 },
            { languageRank(it.value.language, languages) },
            { it.index },
        ),
    )?.value

    private fun sameTag(a: String?, b: String?): Boolean = !a.isNullOrBlank() && a.equals(b, ignoreCase = true)
}

private fun <T, R : Any> List<T>.lastNotNullOfOrNull(transform: (T) -> R?): R? = asReversed().firstNotNullOfOrNull(transform)
