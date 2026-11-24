package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item

// why: a section is a few dozen entries; a source that never ends its pages must not hold the player or the reader
private const val WALK_MAX_PAGES = 5

/**
 * The entries of one section of a series that are loaded so far, and the walk from them to the neighbouring entries, across pages and
 * into the next or previous section (ADR 0066). [ref] names the section; every item in [items] carries an [EntryRef], filled from [ref] when
 * the source left it out, so callers never fill it themselves. Immutable: [load] and [more] return a new walk. Source errors propagate.
 */
public class SectionWalk(private val library: Library, public val source: String, public val ref: EntryRef, items: List<Item> = emptyList(), public val cursor: String? = null) {
    /** The loaded entries in order, without repeats. */
    public val items: List<Item> = items.distinctBy { it.id }.map { it.withEntry(ref) }

    private val sectionId: String? get() = ref.sectionId

    /**
     * This section from its first page, up to the page holding [containing] (page one when null; capped at a few pages). With [cached], a cached
     * first page that holds [containing] is used without asking the source.
     */
    public suspend fun load(containing: String? = null, cached: Boolean = false): SectionWalk {
        val id = sectionId ?: return this
        if (cached) library.cachedSectionEntries(source, ref.seriesId, id)?.let { hit ->
            if (containing == null || hit.items.any { it.id == containing }) return SectionWalk(library, source, ref, hit.items, hit.nextCursor)
        }
        return fetch { all -> containing == null || all.any { it.id == containing } }
    }

    private suspend fun fetch(done: (List<Item>) -> Boolean): SectionWalk {
        val id = sectionId ?: return this
        var all = emptyList<Item>()
        var next: String? = null
        var pages = 0
        do {
            val page = library.sectionEntries(source, ref.seriesId, id, next)
            all = all + page.items
            next = page.nextCursor
        } while (next != null && !done(all) && ++pages < WALK_MAX_PAGES)
        return SectionWalk(library, source, ref, all, next)
    }

    /** This walk with the next page appended; itself when everything is loaded. */
    public suspend fun more(): SectionWalk {
        val id = sectionId ?: return this
        val from = cursor ?: return this
        val page = library.sectionEntries(source, ref.seriesId, id, from)
        return SectionWalk(library, source, ref, items + page.items, page.nextCursor)
    }

    /**
     * The entry after [id]: the loaded list, else the next page, else the first entry of the next non-empty section. Entries the source lists
     * unavailable are passed over (API 1.29.0), so the reader and the player never land on one. Null at the end or when [id] is not loaded.
     */
    public suspend fun next(id: String): Item? {
        val at = items.indexOfFirst { it.id == id }
        if (at < 0) return null
        // why: the entry ended the last page read, so the next one is first on the page after it, not in the next section
        var from = this
        var pages = 0
        while (true) {
            from.items.drop(at + 1).firstOrNull { it.openable }?.let { return it }
            if (from.cursor == null || ++pages >= WALK_MAX_PAGES) break
            from = from.more()
        }
        val sections = sections()
        val here = sections.indexOfFirst { it.id == sectionId }
        if (here < 0) return null
        for (s in sections.drop(here + 1)) {
            var walk = neighbour(s.id, s.number).fetch { false }
            var page = 0
            while (true) {
                walk.items.firstOrNull { it.openable }?.let { return it }
                if (walk.cursor == null || ++page >= WALK_MAX_PAGES) break
                walk = walk.more()
            }
        }
        return null
    }

    /**
     * The entry before [id]: the loaded list, else the last entry of the previous non-empty section, passing over unavailable entries.
     * Null at the start or when [id] is not loaded.
     */
    public suspend fun previous(id: String): Item? {
        val at = items.indexOfFirst { it.id == id }
        if (at < 0) return null
        items.take(at).lastOrNull { it.openable }?.let { return it }
        val sections = sections()
        val here = sections.indexOfFirst { it.id == sectionId }
        if (here < 0) return null
        for (s in sections.take(here).asReversed()) {
            var walk = neighbour(s.id, s.number).fetch { false }
            var page = 0
            while (true) {
                walk.items.lastOrNull { it.openable }?.let { return it }
                if (walk.cursor == null || ++page >= WALK_MAX_PAGES) break
                walk = walk.more()
            }
        }
        return null
    }

    /** True when nothing openable follows [id], nothing more is paged, and the section is the series' last. */
    public suspend fun isLast(id: String): Boolean {
        val at = items.indexOfFirst { it.id == id }
        return at >= 0 && items.drop(at + 1).none { it.openable } && cursor == null && sections().lastOrNull()?.id.let { it == null || it == sectionId }
    }

    private suspend fun sections() = library.seriesInfo(source, ref.seriesId).series.sections

    private fun neighbour(sectionId: String, number: Int?) = SectionWalk(library, source, ref.copy(sectionId = sectionId, section = number, number = null))
}

// why: a source may leave the entry out of its items; the section's ref stands in, and a source's own is never overwritten
internal fun Item.withEntry(ref: EntryRef): Item = if (entry != null) this else copy(entry = ref)

/** Whether the source can open this entry (API 1.29.0): an unavailable one is listed but skipped by navigation. */
internal val Item.openable: Boolean get() = unavailable == null

/**
 * The entry after [currentId] in the section [ref] names, else the first entry of the next section in [io.gitlab.marcosfariasdev.tyba.extensionapi.Series.sections]
 * order (an empty section is skipped); null at the very end, when [ref] has no section or [currentId] is not in its first pages. Source errors propagate.
 */
public suspend fun Library.nextEntry(source: String, ref: EntryRef, currentId: String): Item? =
    SectionWalk(this, source, ref).load(currentId).next(currentId)

/**
 * The entry before [currentId] in the section [ref] names, else the last entry of the section before it (an empty section is skipped, a
 * section is read up to its first few pages); null at the very start, when [ref] has no section or [currentId] is not in its first pages.
 * Source errors propagate.
 */
public suspend fun Library.previousEntry(source: String, ref: EntryRef, currentId: String): Item? =
    SectionWalk(this, source, ref).load(currentId).previous(currentId)
