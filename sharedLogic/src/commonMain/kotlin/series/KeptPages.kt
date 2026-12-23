package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The sections whose pages are kept: the one being read, those on either side of it, and one of another work. */
private const val KEPT_SECTIONS = 4

/** The entries remembered as in no page of their section, the ones found missing last. */
private const val KEPT_UNLISTED = 100

// why: the lookups of one opening share every page, but a later one asks for a section's last page again, as a new chapter shows up there
private const val CHANGED_MILLIS = 60_000L

/** One section as a source is asked for it, with all that changes what its pages hold or their order. */
internal data class SectionAsk(
    val source: String,
    val seriesId: String,
    val sectionId: String,
    val languages: List<String>?,
    val order: List<String>,
    val seriesRating: ContentRating?,
    val maxRating: ContentRating,
)

/**
 * The pages of the sections read last, in memory (docs/library.md), for the walks to a neighbouring entry: a source gives a section from its start only, so each
 * walk goes over every page before the entry, and the next entry's walk over the same ones again. Pages are kept for [windowMillis] of [clock], a section's last
 * one for a minute. An entry that a whole section does not list is remembered as long as its pages, whichever sections were read since.
 */
internal class KeptPages(private val clock: () -> Long, private val windowMillis: suspend () -> Long) {
    private class Kept(val page: Page<Item>, val atMillis: Long)

    private class Section {
        /** Held while a page is asked for, so two walks at once ask for it once. */
        val asking = Mutex()
        var pages = emptyMap<String?, Kept>()
    }

    private val lock = Mutex()
    private val sections = LinkedHashMap<SectionAsk, Section>()
    private val unlisted = LinkedHashMap<Pair<SectionAsk, String>, Long>()

    /** The page of [ask] at [cursor], kept or else from [fetch], which hands it to [put]. [onOld] is told of a kept one that the source may have changed since. */
    suspend fun page(ask: SectionAsk, cursor: String?, onOld: () -> Unit, fetch: suspend () -> Page<Item>): Page<Item> = lock.withLock { section(ask) }.asking.withLock {
        val kept = kept(ask, cursor)
        if (kept != null && !isFresh(kept.atMillis, clock(), CHANGED_MILLIS)) onOld()
        kept?.page ?: fetch()
    }

    /** Keeps [page], the one of [ask] at [cursor]. A first page that changed starts the section anew, so what a refresh brought is never mixed with older pages. */
    suspend fun put(ask: SectionAsk, cursor: String?, page: Page<Item>): Unit = lock.withLock {
        val section = section(ask)
        val anew = cursor == null && section.pages[null]?.page?.sameAs(page) != true
        section.pages = (if (anew) emptyMap() else section.pages) + (cursor to Kept(page, clock()))
        page.items.forEach { unlisted.remove(ask to it.id) }
    }

    private fun Page<Item>.sameAs(other: Page<Item>) = nextCursor == other.nextCursor && items.map { it.id } == other.items.map { it.id }

    /** Remembers that no page of [ask] lists [id]. */
    suspend fun notListed(ask: SectionAsk, id: String): Unit = lock.withLock {
        val key = ask to id
        unlisted.remove(key)
        unlisted[key] = clock()
        if (unlisted.size > KEPT_UNLISTED) unlisted.remove(unlisted.keys.first())
    }

    /** Whether [ask] was read to its end without [id], as long ago as pages are kept at most, and no page read since lists it. */
    suspend fun isUnlisted(ask: SectionAsk, id: String): Boolean {
        val window = windowMillis()
        return lock.withLock { unlisted[ask to id] }?.let { isFresh(it, clock(), window) } == true
    }

    /** Drops the pages of [ask]. */
    suspend fun forget(ask: SectionAsk): Unit = lock.withLock { section(ask).pages = emptyMap() }

    private suspend fun kept(ask: SectionAsk, cursor: String?): Kept? {
        val window = windowMillis()
        return lock.withLock { section(ask).pages[cursor] }?.takeIf { isFresh(it.atMillis, clock(), if (it.page.nextCursor == null) minOf(window, CHANGED_MILLIS) else window) }
    }

    /** [ask]'s section, now the one used last; the one unused longest goes. */
    private fun section(ask: SectionAsk): Section {
        val section = sections.remove(ask) ?: Section()
        sections[ask] = section
        if (sections.size > KEPT_SECTIONS) sections.remove(sections.keys.first())
        return section
    }
}
