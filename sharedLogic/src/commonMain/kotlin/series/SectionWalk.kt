package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series

/**
 * The pages a chapter's opening reads of a volume beside the way to the open chapter (docs/reader.md): enough for nearly every volume next to it, while a long one
 * waits until someone goes there.
 */
internal const val WALK_NEAR_PAGES: Int = 5

// why: a source may send pages with nothing new for ever, each under a cursor of its own, so no cursor guard ends them
private const val EMPTY_PAGES_MAX = 20

// why: a section is walked to its end only for a whole-series view or a download; a source whose pages never end must still let them finish

/** The most pages one walk to the end of a paged list asks for. */
public const val WALK_TO_END_MAX_PAGES: Int = 1000

/** A walk stopped at the most pages it may read, so whether there is an entry further on is not known. A walk allowed more pages can tell. */
public class WalkUnfinishedException : Exception("The section goes on past the pages read")

/** The entries of a [SectionWalk] that may come from pages read before it. */
internal interface KeptEntries {
    /** Told that the whole section [ref] names was read and does not list [id]; true when that may be the pages' age, and they are dropped, so it is worth reading once more. */
    suspend fun missed(source: String, ref: EntryRef, id: String): Boolean
}

/**
 * The entries of one section of a series that are loaded so far, and the walk from them to the neighbouring entries, across pages and
 * into the next or previous section (ADR 0019). [ref] names the section; every item in [items] carries an [EntryRef], filled from [ref] when
 * the source left it out, so callers never fill it themselves. Immutable: [load] and [more] return a new walk. Source errors propagate.
 */
public class SectionWalk internal constructor(
    private val entries: SeriesRepository,
    public val source: String,
    public val ref: EntryRef,
    items: List<Item>,
    public val cursor: String?,
    private val followed: Set<String>,
    private val series: Series?,
) {
    public constructor(entries: SeriesRepository, source: String, ref: EntryRef, items: List<Item> = emptyList(), cursor: String? = null, series: Series? = null) :
        this(entries, source, ref, items, cursor, emptySet(), series)

    /** The loaded entries in order, without repeats. */
    public val items: List<Item> = items.distinctBy { it.id }.map { it.withEntry(ref) }

    private val sectionId: String? get() = ref.sectionId

    /** This section from its first page, up to the page holding [containing] however far that is ([reach]); page one when it is null. */
    public suspend fun load(containing: String? = null): SectionWalk {
        val first = page(null)
        return if (containing == null) first else first.reach(containing)
    }

    /**
     * This walk read on up to the page holding [id], or to its end when none does: an entry that was added since the pages were kept is on none of them, so the section is
     * then read once more. [onPage] gets the walk after each page, so what was read outlives a failure.
     */
    public suspend fun reach(id: String, onPage: (SectionWalk) -> Unit = {}): SectionWalk {
        var walk = readTo(id, onPage)
        while (!walk.holds(id) && (entries as? KeptEntries)?.missed(source, ref, id) == true) walk = page(null).readTo(id, onPage)
        return walk
    }

    private suspend fun readTo(id: String, onPage: (SectionWalk) -> Unit): SectionWalk = readOn(WALK_TO_END_MAX_PAGES) { walk ->
        onPage(walk)
        walk.holds(id)
    }

    internal fun holds(id: String): Boolean = items.any { it.id == id }

    /** This section's first page, from the cache when the page there holds [containing]. Source errors propagate. */
    public suspend fun firstPage(containing: String): SectionWalk = cachedPage(containing) ?: load()

    private suspend fun cachedPage(containing: String): SectionWalk? = sectionId?.let { id -> entries.cachedSectionEntries(source, ref.seriesId, id, series) }
        ?.let { hit -> SectionWalk(entries, source, ref, hit.items, hit.nextCursor, series) }
        ?.takeIf { it.holds(containing) }

    /** This section from its first page to its last (at most [WALK_TO_END_MAX_PAGES] pages; a cursor already followed ends it). Source errors propagate. */
    public suspend fun toEnd(): SectionWalk = toEnd(WALK_TO_END_MAX_PAGES)

    /** [toEnd] with a smaller cap, for tests. */
    internal suspend fun toEnd(maxPages: Int): SectionWalk {
        var walk = page(null)
        repeat(maxPages - 1) { walk = walk.more() }
        return walk
    }

    /** The first entry of this section that [wanted] takes, null when it has none. Throws [WalkUnfinishedException] when the pages that may be read do not tell. */
    internal suspend fun find(wanted: (Item) -> Boolean): Item? = page(null).readOn(WALK_TO_END_MAX_PAGES) { walk -> walk.items.any(wanted) }.items.firstOrNull(wanted)

    /**
     * This walk, at one page or more, read on until [done] or its end; [EMPTY_PAGES_MAX] pages in a row with nothing new are its end too. [least] pages are read
     * before [done] is asked. Throws [WalkUnfinishedException] when it has read [pages] pages and could go on.
     */
    private suspend fun readOn(pages: Int, least: Int = 1, done: (SectionWalk) -> Boolean): SectionWalk {
        var walk = this
        var read = 1
        var empty = 0
        while (walk.cursor != null && (read < least || !done(walk))) {
            // why: past [done] the pages only add to the choice, so one that may not be asked for does not take away what there is
            val longer = if (read >= pages) null else walk.moreOrNull()
            if (longer == null) return walk.takeIf(done) ?: throw WalkUnfinishedException()
            read++
            empty = if (longer.items.size > walk.items.size) 0 else empty + 1
            walk = longer
            if (empty == EMPTY_PAGES_MAX) return SectionWalk(entries, source, ref, walk.items, null, walk.followed, series)
        }
        return walk
    }

    private suspend fun moreOrNull(): SectionWalk? = try {
        more()
    } catch (_: WalkUnfinishedException) {
        null
    }

    /** This walk with the next page appended; itself when everything is loaded. */
    public suspend fun more(): SectionWalk = if (cursor == null) this else page(cursor)

    /** This walk with the page [from] names appended, or started again at the first page when it is null; itself without a section. */
    private suspend fun page(from: String?): SectionWalk {
        val id = sectionId ?: return this
        val page = entries.sectionEntries(source, ref.seriesId, id, from, series)
        val (seen, next) = follow(if (from == null) emptySet() else followed, from, page.nextCursor)
        return SectionWalk(entries, source, ref, if (from == null) page.items else items + page.items, next, seen, series)
    }

    // why: a source whose cursors cycle would otherwise be walked, and its pages repeated, forever; the page's items are kept, its cursor is dropped
    private fun follow(followed: Set<String>, fetchedWith: String?, nextCursor: String?): Pair<Set<String>, String?> {
        val seen = if (fetchedWith == null) followed else followed + fetchedWith
        return seen to nextCursor?.takeIf { it !in seen }
    }

    /**
     * The entry after [id]: the loaded list, else the pages after it, else the first entry of the next non-empty section. Entries the source lists
     * unavailable are passed over (API 1.29.0), so the reader and the player never land on one. With a [visit] the entry is one release of the next
     * entry that has one to open (docs/reader.md). Null at the end or when [id] is not loaded. Reads at most [pages] pages of each section, this one's
     * loaded pages counting as one, and throws [WalkUnfinishedException] when they do not tell.
     */
    public suspend fun next(id: String, visit: ChapterVisit? = null, pages: Int = WALK_TO_END_MAX_PAGES): Item? {
        val at = items.indexOfFirst { it.id == id }
        if (at < 0) return null
        val current = items[at]
        val after = { walk: SectionWalk -> if (visit == null) walk.items.drop(at + 1).firstOrNull { it.openable } else visit.after(walk.items, current) }
        // why: the entry may end the last page read, so the next one is first on the page after it, not in the next section
        after(readOn(pages) { after(it) != null })?.let { return it }
        val first = { walk: SectionWalk -> if (visit == null) walk.items.firstOrNull { it.openable } else visit.first(walk.items, current) }
        val work = seriesDetails()
        for (s in work.sections.afterThis()) {
            // why: the releases of the section's first entry may be on more than its first page, and the visit picks among those read
            val walk = neighbour(s, work).page(null).readOn(pages, least = WALK_NEAR_PAGES) { first(it) != null }
            first(walk)?.let { return it }
        }
        return null
    }

    /**
     * The entry before [id]: the loaded list, else the last entry of the previous non-empty section, passing over unavailable entries.
     * With a [visit] the entry is one release of the previous entry that has one to open (docs/reader.md). Null at the start or when [id] is not loaded.
     * A section is given from its start only, so its last entry takes all of its pages: a section of more than [pages] throws [WalkUnfinishedException].
     */
    public suspend fun previous(id: String, visit: ChapterVisit? = null, pages: Int = WALK_TO_END_MAX_PAGES): Item? {
        val at = items.indexOfFirst { it.id == id }
        if (at < 0) return null
        val current = items[at]
        (if (visit == null) items.take(at).lastOrNull { it.openable } else visit.before(items, current))?.let { return it }
        val work = seriesDetails()
        for (s in work.sections.beforeThis()) {
            val all = neighbour(s, work).page(null).readOn(pages) { false }.items
            (if (visit == null) all.lastOrNull { it.openable } else visit.last(all, current))?.let { return it }
        }
        return null
    }

    /** True when nothing openable follows [id], nothing more is paged, and the section is the series' last. */
    public suspend fun isLast(id: String): Boolean {
        val at = items.indexOfFirst { it.id == id }
        return at >= 0 && items.drop(at + 1).none { it.openable } && cursor == null && seriesDetails().sections.lastOrNull()?.id.let { it == null || it == sectionId }
    }

    private suspend fun seriesDetails() = series ?: entries.info(source, ref.seriesId).series

    private fun List<Section>.afterThis(): List<Section> = indexOfFirst { it.id == sectionId }.let { here -> if (here < 0) emptyList() else drop(here + 1) }

    /** The sections before this one, the nearest first. */
    private fun List<Section>.beforeThis(): List<Section> = take(indexOfFirst { it.id == sectionId }.coerceAtLeast(0)).asReversed()

    private fun neighbour(section: Section, work: Series) = SectionWalk(entries, source, ref.copy(sectionId = section.id, section = section.number, number = null), series = work)
}

// why: a source may leave the entry out of its items, or its section id; the section being read stands in, and a source's own values are never overwritten
internal fun Item.withEntry(ref: EntryRef): Item {
    val own = entry ?: return copy(entry = ref)
    return if (own.sectionId.isNullOrEmpty() && ref.sectionId != null) copy(entry = own.copy(sectionId = ref.sectionId)) else this
}

/** Whether the source can open this entry (API 1.29.0): an unavailable one is listed but skipped by navigation. */
internal val Item.openable: Boolean get() = unavailable == null
