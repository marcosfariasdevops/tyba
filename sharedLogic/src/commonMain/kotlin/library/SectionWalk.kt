package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series

// why: a section is a few dozen entries; a source that never ends its pages must not hold the player or the reader
private const val WALK_MAX_PAGES = 5

// why: a section is walked to its end only for a whole-series view or a download; a source whose pages never end must still let them finish
internal const val WALK_TO_END_MAX_PAGES: Int = 1000

/**
 * The entries of one section of a series that are loaded so far, and the walk from them to the neighbouring entries, across pages and
 * into the next or previous section (ADR 0019). [ref] names the section; every item in [items] carries an [EntryRef], filled from [ref] when
 * the source left it out, so callers never fill it themselves. Immutable: [load] and [more] return a new walk. Source errors propagate.
 */
public class SectionWalk internal constructor(
    private val library: Library,
    public val source: String,
    public val ref: EntryRef,
    items: List<Item>,
    public val cursor: String?,
    private val followed: Set<String>,
    private val series: Series?,
) {
    public constructor(library: Library, source: String, ref: EntryRef, items: List<Item> = emptyList(), cursor: String? = null, series: Series? = null) :
        this(library, source, ref, items, cursor, emptySet(), series)

    /** The loaded entries in order, without repeats. */
    public val items: List<Item> = items.distinctBy { it.id }.map { it.withEntry(ref) }

    private val sectionId: String? get() = ref.sectionId

    /**
     * This section from its first page, up to the page holding [containing] (page one when null; capped at a few pages). With [cached], a cached
     * first page that holds [containing] is used without asking the source.
     */
    public suspend fun load(containing: String? = null, cached: Boolean = false): SectionWalk {
        val id = sectionId ?: return this
        if (cached) {
            library.cachedSectionEntries(source, ref.seriesId, id, series)?.let { hit ->
                if (containing == null || hit.items.any { it.id == containing }) return SectionWalk(library, source, ref, hit.items, hit.nextCursor, series)
            }
        }
        return fetch(WALK_MAX_PAGES) { all -> containing == null || all.any { it.id == containing } }
    }

    /** This section from its first page to its last (at most [WALK_TO_END_MAX_PAGES] pages; a cursor already followed ends it). Source errors propagate. */
    public suspend fun toEnd(): SectionWalk = toEnd(WALK_TO_END_MAX_PAGES)

    /** [toEnd] with a smaller cap, for tests. */
    internal suspend fun toEnd(maxPages: Int): SectionWalk = fetch(maxPages) { false }

    private suspend fun fetch(maxPages: Int, done: (List<Item>) -> Boolean): SectionWalk {
        val id = sectionId ?: return this
        var all = emptyList<Item>()
        var next: String? = null
        var seen = emptySet<String>()
        var pages = 0
        do {
            val page = library.sectionEntries(source, ref.seriesId, id, next, series)
            all = all + page.items
            val step = follow(seen, next, page.nextCursor)
            seen = step.first
            next = step.second
        } while (next != null && !done(all) && ++pages < maxPages)
        return SectionWalk(library, source, ref, all, next, seen, series)
    }

    /** This walk with the next page appended; itself when everything is loaded. */
    public suspend fun more(): SectionWalk {
        val id = sectionId ?: return this
        val from = cursor ?: return this
        val page = library.sectionEntries(source, ref.seriesId, id, from, series)
        val step = follow(followed, from, page.nextCursor)
        return SectionWalk(library, source, ref, items + page.items, step.second, step.first, series)
    }

    // why: a source whose cursors cycle would otherwise be walked, and its pages repeated, forever; the page's items are kept, its cursor is dropped
    private fun follow(followed: Set<String>, fetchedWith: String?, nextCursor: String?): Pair<Set<String>, String?> {
        val seen = if (fetchedWith == null) followed else followed + fetchedWith
        return seen to nextCursor?.takeIf { it !in seen }
    }

    /**
     * The entry after [id]: the loaded list, else the next page, else the first entry of the next non-empty section. Entries the source lists
     * unavailable are passed over (API 1.29.0), so the reader and the player never land on one. With a [visit] the entry is one release of the next
     * entry that has one to open (docs/reader.md). Null at the end or when [id] is not loaded.
     */
    public suspend fun next(id: String, visit: ChapterVisit? = null): Item? {
        val at = items.indexOfFirst { it.id == id }
        if (at < 0) return null
        val current = items[at]
        // why: the entry ended the last page read, so the next one is first on the page after it, not in the next section
        var from = this
        var pages = 0
        while (true) {
            (if (visit == null) from.items.drop(at + 1).firstOrNull { it.openable } else visit.after(from.items, current))?.let { return it }
            if (from.cursor == null || ++pages >= WALK_MAX_PAGES) break
            from = from.more()
        }
        val work = seriesDetails()
        val sections = work.sections
        val here = sections.indexOfFirst { it.id == sectionId }
        if (here < 0) return null
        for (s in sections.drop(here + 1)) {
            var walk = neighbour(s.id, s.number, work).fetch(WALK_MAX_PAGES) { false }
            var page = 0
            while (true) {
                (if (visit == null) walk.items.firstOrNull { it.openable } else visit.first(walk.items, current))?.let { return it }
                if (walk.cursor == null || ++page >= WALK_MAX_PAGES) break
                walk = walk.more()
            }
        }
        return null
    }

    /**
     * The entry before [id]: the loaded list, else the last entry of the previous non-empty section, passing over unavailable entries.
     * With a [visit] the entry is one release of the previous entry that has one to open (docs/reader.md). Null at the start or when [id] is not loaded.
     */
    public suspend fun previous(id: String, visit: ChapterVisit? = null): Item? {
        val at = items.indexOfFirst { it.id == id }
        if (at < 0) return null
        val current = items[at]
        (if (visit == null) items.take(at).lastOrNull { it.openable } else visit.before(items, current))?.let { return it }
        val work = seriesDetails()
        val sections = work.sections
        val here = sections.indexOfFirst { it.id == sectionId }
        if (here < 0) return null
        for (s in sections.take(here).asReversed()) {
            var walk = neighbour(s.id, s.number, work).fetch(WALK_MAX_PAGES) { false }
            var page = 0
            while (true) {
                (if (visit == null) walk.items.lastOrNull { it.openable } else visit.last(walk.items, current))?.let { return it }
                if (walk.cursor == null || ++page >= WALK_MAX_PAGES) break
                walk = walk.more()
            }
        }
        return null
    }

    /** True when nothing openable follows [id], nothing more is paged, and the section is the series' last. */
    public suspend fun isLast(id: String): Boolean {
        val at = items.indexOfFirst { it.id == id }
        return at >= 0 && items.drop(at + 1).none { it.openable } && cursor == null && seriesDetails().sections.lastOrNull()?.id.let { it == null || it == sectionId }
    }

    private suspend fun seriesDetails() = series ?: library.seriesInfo(source, ref.seriesId).series

    private fun neighbour(sectionId: String, number: Int?, work: Series) = SectionWalk(library, source, ref.copy(sectionId = sectionId, section = number, number = null), series = work)
}

// why: a source may leave the entry out of its items, or its section id; the section being read stands in, and a source's own values are never overwritten
internal fun Item.withEntry(ref: EntryRef): Item {
    val own = entry ?: return copy(entry = ref)
    return if (own.sectionId.isNullOrEmpty() && ref.sectionId != null) copy(entry = own.copy(sectionId = ref.sectionId)) else this
}

/** Whether the source can open this entry (API 1.29.0): an unavailable one is listed but skipped by navigation. */
internal val Item.openable: Boolean get() = unavailable == null

/**
 * The entry after [currentId] in the section [ref] names, else the first entry of the next section in [io.gitlab.marcosfariasdev.tyba.extensionapi.Series.sections]
 * order (an empty section is skipped); null at the very end, when [ref] has no section or [currentId] is not in its first pages. Source errors propagate.
 */
public suspend fun Library.nextEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit? = null): Item? = SectionWalk(this, source, ref).load(currentId).next(currentId, visit)

/**
 * The entry before [currentId] in the section [ref] names, else the last entry of the section before it (an empty section is skipped, a
 * section is read up to its first few pages); null at the very start, when [ref] has no section or [currentId] is not in its first pages.
 * Source errors propagate.
 */
public suspend fun Library.previousEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit? = null): Item? = SectionWalk(this, source, ref).load(currentId).previous(currentId, visit)
