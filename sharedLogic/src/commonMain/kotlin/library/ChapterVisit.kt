package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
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

    // why: ADR 0019 puts every release of an entry in one row, where its first release is listed; this is that order with the release to open
    private fun entries(items: List<Item>, current: Item): List<Pair<String, Item?>> {
        val groups = LinkedHashMap<String, MutableList<Item>>()
        for (item in items) groups.getOrPut(item.entryKey()) { mutableListOf() } += item
        return groups.map { (key, releases) -> key to choose(releases.filter { it.openable && !hidden(it) }, current) }
    }

    /** The release to open: the current chapter's language, then its group, then the reading order, then the source's order. */
    private fun choose(releases: List<Item>, current: Item): Item? = releases.withIndex().minWithOrNull(
        compareBy<IndexedValue<Item>>(
            { if (sameTag(it.value.language, current.language)) 0 else 1 },
            { if (sameTag(it.value.group, current.group)) 0 else 1 },
            { languageRank(it.value.language, languages) },
            { it.index },
        ),
    )?.value

    private fun sameTag(a: String?, b: String?): Boolean = !a.isNullOrBlank() && a.equals(b, ignoreCase = true)
}

private fun <T, R : Any> List<T>.lastNotNullOfOrNull(transform: (T) -> R?): R? = asReversed().firstNotNullOfOrNull(transform)

/** The visit for [seriesId]: the work's reading order and the Distractions rules as they are now, matched on the chapter's title and nothing else (docs/reader.md). */
internal suspend fun Library.chapterVisit(source: String, seriesId: String): ChapterVisit {
    val rules = distractionsNow()
    return ChapterVisit(languageOrder(source, seriesId)) { rules.hides(Surface.READER, Candidate(source, null, null, it.title, it.type, it.short, it.membersOnly)) }
}

/**
 * The chapter the reader opens after [currentId] (docs/reader.md): [nextEntry] over entries, one release each, passing over what the Distractions
 * rules hide, and with [skipRead] over entries whose release is already finished. Null at the end. Source errors propagate.
 */
public suspend fun Library.readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean = false): Item? {
    val visit = chapterVisit(source, ref.seriesId)
    return if (skipRead) nextUnreadEntry(source, ref, currentId, visit) else nextEntry(source, ref, currentId, visit)
}

/** The chapter the reader opens before [currentId]: the mirror of [readerNext] without skipping read chapters. */
public suspend fun Library.readerPrevious(source: String, ref: EntryRef, currentId: String): Item? = previousEntry(source, ref, currentId, chapterVisit(source, ref.seriesId))
