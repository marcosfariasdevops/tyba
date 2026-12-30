package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.OpenedChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * Series and their entries (docs/library.md, ADR 0019): a series' header and its sections' entries from the source, following a series,
 * the walk to the next and previous entry, the reader's next and previous chapter, chapter pages, what a series page's Continue plays and how
 * far each section is read, the user's own volumes and grouping, the work's reading languages, and the sections and shelf a series page holds.
 */
public interface SeriesRepository {
    /** The series' header, from the cache while fresh (docs/network.md), else from the source and stored. A failed call never throws: see [SeriesInfo.error]. */
    public suspend fun info(source: String, seriesId: String): SeriesInfo

    /**
     * The series' header as last stored, however old, for a page to draw while [info] loads; null when none is, and in SFW mode when it has no
     * rating, so that the page stays masked until the source answers.
     */
    public suspend fun cachedInfo(source: String, seriesId: String): SeriesInfo?

    /** The rating of the series' cached header, however old, for the content gate to go by while [info] loads; null when it has none or was never loaded. */
    public suspend fun storedRating(source: String, seriesId: String): ContentRating?

    /** The cached first page of a section's entries, translations of a chapter in the reading-language order, or null. */
    public suspend fun cachedSectionEntries(source: String, seriesId: String, sectionId: String, series: Series? = null): Page<Item>?

    /** One page of a section's entries in order; with [cursor] null the result replaces the cached first page. */
    public suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String? = null, series: Series? = null): Page<Item>

    /** Follows [series] as a SERIES subscription, ticks [groupIds] and [newGroups] like subscribe does, and stores its latest section's first page in the feed at once; [awaitFetch] as in subscribe. Returns the created group ids. */
    public suspend fun followSeries(source: String, series: Series, groupIds: Set<Long>, newGroups: List<String> = emptyList(), awaitFetch: Boolean = true): List<Long>

    /**
     * The entry to carry on with, from the entry of the work last watched on any of its sources (ADR 0030): that one while unfinished, else the one after it
     * as this source lists them. What this source does not list, or a chapter begun on another, whose page is known there only, is the other source's own
     * ([nextEntry], across pages and sections), a few pages away at most ([SeriesContinue.known]). Null when nothing of the series was watched, when the last watched
     * was the very last entry or is no longer listed, or when the source fails: the page then offers to play the first entry. Emits again when the series' history changes.
     */
    public fun seriesContinue(source: String, seriesId: String): Flow<SeriesContinue?>

    /**
     * The entry that a press on Continue opens: as [seriesContinue] has it now, but with the one after a finished entry looked for however far it is. Null when nothing
     * of the series was watched or no entry follows. Source errors propagate.
     */
    public suspend fun entryToContinue(source: String, seriesId: String): PlayItem?

    /** Drops the pages of [seriesId] kept from the last walks, so what a person's refresh is for (docs/library.md) is seen on every one of them. */
    public suspend fun forgetPages(source: String, seriesId: String)

    /** [SectionReads] of each section of series [seriesId] on [source] that has history on any source of its work, by section id; read from history alone, so no section has to be fetched. */
    public fun sectionReads(source: String, seriesId: String): Flow<Map<String, SectionReads>>

    /** Watched and progress of [itemIds] of [source], by item id, with what the other sources of its work have of the entries listed (ADR 0030); an item never played is absent. */
    public fun progress(source: String, itemIds: List<String>): Flow<Map<String, HistoryEntry>>

    /** Whether [source] lists works by tag (API 1.30.0), so a series' tags can open them. */
    public suspend fun browsesTags(source: String): Boolean

    /** The works [source] lists under tag [tagId], a page at a time (API 1.30.0). */
    public suspend fun tagged(source: String, tagId: String, cursor: String? = null): Page<Item>

    /**
     * The entry after [currentId] in the section [ref] names, else the first entry of the next section in [Series.sections]
     * order (an empty section is skipped); null at the very end, when [ref] has no section or [currentId] is not in it. The pages of the section up to
     * [currentId] are walked however many they are, from the ones kept from the last walks where they are. Source errors propagate.
     */
    public suspend fun nextEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit? = null): Item?

    /**
     * The entry before [currentId] in the section [ref] names, else the last entry of the section before it, walked to its end (an empty section is
     * skipped); null at the very start, when [ref] has no section or [currentId] is not in it. Source errors propagate.
     */
    public suspend fun previousEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit? = null): Item?

    /**
     * Up to [count] entries after [currentId], one after another as [nextEntry] finds them, with [skipRead] passing over those finished in history (download ahead,
     * docs/downloads.md). One walk for all of them, that nobody asked for: it asks the source for a few pages at most, besides the ones kept.
     */
    public suspend fun entriesAhead(source: String, ref: EntryRef, currentId: String, count: Int, skipRead: Boolean = false): EntriesAhead

    /** A walk over the section [ref] names with nothing loaded, or [items] up to [cursor], that reads the pages kept from the last walks before it asks the source. */
    public fun walk(source: String, ref: EntryRef, items: List<Item> = emptyList(), cursor: String? = null): SectionWalk

    /**
     * The chapter the reader opens after [currentId] (docs/reader.md): [nextEntry] over entries, one release each, passing over what the Distractions
     * rules hide, and with [skipRead] over entries whose release is already finished. Null at the end. Without [further] it reads only a few pages past
     * [currentId] and throws [WalkUnfinishedException] when they do not tell. Source errors propagate.
     */
    public suspend fun readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean = false, further: Boolean = true): Item?

    /** The chapter the reader opens before [currentId]: the mirror of [readerNext] without skipping read chapters. */
    public suspend fun readerPrevious(source: String, ref: EntryRef, currentId: String, further: Boolean = true): Item?

    /** What the reader visits of [seriesId]: the work's reading order and the Distractions rules as they are now, matched on a chapter's title and nothing else (docs/reader.md). */
    public suspend fun readerVisit(source: String, seriesId: String): ChapterVisit

    /**
     * A chapter's page images: the downloaded pages first (file URIs, ADR 0010) unless [forDownload], else from the cache while fresh
     * (docs/network.md, [ReusePagesPref]), else from the source and stored. [fresh] and [forDownload] skip the cache and replace it, since a
     * source's image addresses may have expired (docs/reader.md). Throws [PagesUnsupported] for a source without `pages`.
     */
    public suspend fun chapterPages(source: String, itemId: String, forDownload: Boolean = false, fresh: Boolean = false): Pages

    /**
     * Opens a chapter to read it: the pages of [chapterPages], or those of a source's comic file, which is fetched whole first ([onProgress], in
     * bytes) unless it is downloaded. Throws [ComicRejected] for a file the app refuses.
     */
    public suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit = { _, _ -> }): OpenedChapter

    /** Whether the pages of a chapter may be saved, shared or copied: not where who published it forbids that a copy stays. A source that cannot say now says yes. */
    public suspend fun mayKeepPages(source: String, itemId: String): Boolean

    /** The user's volumes of the work that the series is a source of (ADR 0030), by position; a change through any source is one to the work. */
    public fun customVolumes(source: String, seriesId: String): Flow<List<CustomVolume>>

    /** Adds a volume at the end; [itemIds] are moved here (removed from the series' other volumes). Returns it, with a new unique id. */
    public suspend fun addCustomVolume(source: String, seriesId: String, title: String, fromNumber: Double? = null, toNumber: Double? = null, itemIds: List<String> = emptyList()): CustomVolume

    /** Saves a changed title or range (matched by source, seriesId, id). */
    public suspend fun updateCustomVolume(volume: CustomVolume)

    /** Moves [itemIds] into volume [volumeId] (appended, no repeats) and out of the series' other volumes. */
    public suspend fun moveToCustomVolume(source: String, seriesId: String, volumeId: String, itemIds: List<String>)

    public suspend fun deleteCustomVolume(source: String, seriesId: String, id: String)

    /** Deletes every own volume of the series ("Restore source volumes"). */
    public suspend fun clearCustomVolumes(source: String, seriesId: String)

    /** Deletes every own volume of the series for groups of [blockSize] ([setGrouping]), or for the source's or automatic ones when null ([clearGrouping]): both or neither. */
    public suspend fun replaceCustomVolumes(source: String, seriesId: String, blockSize: Int?, overSource: Boolean)

    /** Every chapter of [series]: each section in order, walked to its end ([SectionWalk.toEnd]). Source errors propagate. */
    public suspend fun allChapters(source: String, series: Series): List<Item>

    /** The own grouping of the work that the series is a source of; null when it follows the global setting. */
    public fun grouping(source: String, seriesId: String): Flow<SeriesGrouping?>

    /** Sets how the work groups its entries; [blockSize] is coerced into [GroupSizeRange]. */
    public suspend fun setGrouping(source: String, seriesId: String, blockSize: Int, overSource: Boolean)

    /** Back to the global setting. */
    public suspend fun clearGrouping(source: String, seriesId: String)

    /** The tags calls for this work ask for (docs/library.md); null when the work has no pick and lists no languages, so the runtime's global list applies. [seriesLanguages]: the work's languages when the caller has the series, else read from the cached series. */
    public suspend fun workLanguages(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String>?

    /** The languages a work's calls are ordered by (docs/library.md): its effective list ([workLanguages]), else the global one. */
    public suspend fun languageOrder(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String>

    /** Saves [tags] as the work's pick (empty: back to the default) and drops its cached section pages, which were filtered by the old list. */
    public suspend fun pickWorkLanguages(source: String, seriesId: String, tags: List<String>)

    /** The sections holder of series [seriesId] on [source]; it does nothing until [SeriesSections.show] gives it the series. */
    public fun sections(
        scope: CoroutineScope,
        source: String,
        seriesId: String,
        chosenSection: String? = null,
        chosenVolume: String? = null,
        selectable: Boolean = false,
    ): SeriesSections

    /**
     * The shelf of [series] (a comic or a video series) on [source], living in [scope]. [chosen]: a volume the user picked before (a saved id); [selectable]: the page
     * can act on picked chapters (the series page can, a media link's tab cannot).
     */
    public fun shelf(scope: CoroutineScope, source: String, series: Series, chosen: String? = null, selectable: Boolean = false): SeriesShelf
}

/** Whether the works of [source] are kept on this device, with no extension to ask. */
internal fun onDevice(source: String) = source == LOCAL_SOURCE || source == TORRENT_SOURCE

/** Whether a work of [source] can be followed: nothing new comes to one that is kept on this device. */
public fun canFollow(source: String): Boolean = !onDevice(source)

/** The entries that [SeriesRepository.entriesAhead] found; [complete] is false when it could not tell what follows them: it stopped before that, or its section does not list the entry it starts from. */
public data class EntriesAhead(val items: List<Item>, val complete: Boolean)
