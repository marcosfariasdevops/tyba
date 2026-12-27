package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagsText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractionsNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chaptersAhead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lacksSetUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FirstFetches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.played
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.COMIC_ARCHIVE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicArchives
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.OpenedChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.entries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.work
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.rememberSeriesIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlin.uuid.Uuid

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
     * The entry to carry on with, from the last watched entry of the series in history: that one while unfinished, else the one after it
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

    /** [SectionReads] of each section of series [seriesId] on [source] that has history, by section id; read from history alone, so no section has to be fetched. */
    public fun sectionReads(source: String, seriesId: String): Flow<Map<String, SectionReads>>

    /** Watched and progress of [itemIds] of [source], by item id; an item never played is absent. */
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
     * (docs/network.md, [ReusePagesPref]), else from the source and stored. Throws [PagesUnsupported] for a source without `pages`.
     */
    public suspend fun chapterPages(source: String, itemId: String, forDownload: Boolean = false): Pages

    /**
     * Opens a chapter to read it: the pages of [chapterPages], or those of a source's comic file, which is fetched whole first ([onProgress], in
     * bytes) unless it is downloaded. Throws [ComicRejected] for a file the app refuses.
     */
    public suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit = { _, _ -> }): OpenedChapter

    /** Whether the pages of a chapter may be saved, shared or copied: not where who published it forbids that a copy stays. A source that cannot say now says yes. */
    public suspend fun mayKeepPages(source: String, itemId: String): Boolean

    /** The user's volumes of a series, by position. */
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

    /** The work's own grouping; null when it follows the global setting. */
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
private fun onDevice(source: String) = source == LOCAL_SOURCE || source == TORRENT_SOURCE

/** Whether a work of [source] can be followed: nothing new comes to one that is kept on this device. */
public fun canFollow(source: String): Boolean = !onDevice(source)

/** The entries that [SeriesRepository.entriesAhead] found; [complete] is false when it could not tell what follows them: it stopped before that, or its section does not list the entry it starts from. */
public data class EntriesAhead(val items: List<Item>, val complete: Boolean)

/** The pages a lookup that nobody asked for (a page's Continue, download ahead) asks a source for, in all; it stops there and goes on from them the next time. */
private const val UNASKED_PAGES = 5

/** The section was read just now, and the entry that a lookup starts from is not in it. */
private class EntryNotListedException : Exception("The section does not list the entry")

private fun Subscription.toSeries() = Series(creatorId, name, url.orEmpty(), poster = avatar)

/** How many finished entries the reader's opening passes over for the next one, so a long finished run is walked only when someone goes there. */
private const val SKIP_READ_NEAR_STEPS = 200

/**
 * Series over their tables, with what is not a series row from its own owner: the source calls and their cache, the prefs, the work's languages, the
 * feed store, local books, groups and downloaded pages. Koin builds it in `repositoryModule`.
 */
internal class RoomSeriesRepository(
    private val db: TybaDatabase,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    private val sourceCalls: SourceCalls,
    private val prefs: PrefStore,
    private val languagesOfWork: WorkLanguages,
    private val seriesFeed: SeriesFeed,
    private val feedWrites: FeedWrites,
    private val localBooks: LocalBookRepository,
    private val groups: GroupRepository,
    private val streams: StreamRepository,
    private val comics: ComicArchives,
    private val torrents: AddedTorrents,
    private val firstFetches: FirstFetches,
) : SeriesRepository {
    private val continues = ContinueLookups(clock)
    private val keptPages = KeptPages(clock) { prefs.prefValue(ReusePagesPref).minutes * 60_000 }

    override suspend fun info(source: String, seriesId: String): SeriesInfo {
        if (source == TORRENT_SOURCE) return SeriesInfo(source, torrents.work(seriesId), followed = false)
        if (source == LOCAL_SOURCE) return localBooks.work(seriesId).let { SeriesInfo(source, it.series, followed = false, contents = it.contents) }
        val sub = db.subscriptions().get(source, seriesId)?.takeIf { it.kind == SubscriptionKind.SERIES }
        val entry = CacheEntry.series(source, seriesId)
        val cached = sourceCalls.read(entry)
        if (cached?.fresh == true) return SeriesInfo(source, cached.value, sub != null)
        return runCatchingExceptions {
            val languages = workLanguages(source, seriesId, cached?.value?.languages)
            val s = sourceCalls.callSource(source) { it.series(seriesId, languages) }
            sourceCalls.write(entry, s)
            if (sub != null || db.mediaLinks().membersFor(source, seriesId).any { it.kind == SubscriptionKind.SERIES }) rememberSeriesIds(db, clock, source, s, seriesId)
            SeriesInfo(source, s, sub != null)
        }.getOrElse { e ->
            SeriesInfo(source, cached?.value ?: sub?.toSeries() ?: Series(seriesId, seriesId, ""), sub != null, e.errorText(), e)
        }
    }

    override suspend fun cachedInfo(source: String, seriesId: String): SeriesInfo? = sourceCalls.read(CacheEntry.series(source, seriesId))?.value
        ?.takeIf { it.contentRating != null || !prefs.prefValue(SfwModePref) }
        ?.let { SeriesInfo(source, it, db.subscriptions().get(source, seriesId)?.kind == SubscriptionKind.SERIES) }

    override suspend fun storedRating(source: String, seriesId: String): ContentRating? = sourceCalls.read(CacheEntry.series(source, seriesId))?.value?.contentRating

    override suspend fun cachedSectionEntries(source: String, seriesId: String, sectionId: String, series: Series?): Page<Item>? {
        if (onDevice(source)) return deviceEntries(source, seriesId, sectionId)
        val page = sourceCalls.read(CacheEntry.section(source, seriesId, sectionId))?.value ?: return null
        val work = series ?: sourceCalls.read(CacheEntry.series(source, seriesId))?.value
        val rated = page.withCachedSeriesRating(work?.contentRating, prefs.prefValue(MaxContentRatingPref))
        return rated.copy(items = rated.items.inLanguageOrder(languageOrder(source, seriesId, work?.languages)))
    }

    override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> = if (onDevice(source)) deviceEntries(source, seriesId, sectionId) else fetchPage(askOf(source, seriesId, sectionId, series), cursor)

    private suspend fun askOf(source: String, seriesId: String, sectionId: String, series: Series?): SectionAsk {
        val work = series ?: sourceCalls.read(CacheEntry.series(source, seriesId))?.value
        val listed = work?.languages.orEmpty()
        return SectionAsk(
            source,
            seriesId,
            sectionId,
            workLanguages(source, seriesId, listed),
            languageOrder(source, seriesId, listed),
            work?.contentRating,
            prefs.prefValue(MaxContentRatingPref),
        )
    }

    private suspend fun fetchPage(ask: SectionAsk, cursor: String?): Page<Item> {
        val page = sourceCalls.callSource(ask.source) { it.section(ask.seriesId, ask.sectionId, cursor, ask.languages, seriesRating = ask.seriesRating) }
        if (cursor == null) sourceCalls.write(CacheEntry.section(ask.source, ask.seriesId, ask.sectionId), page)
        seriesFeed.applyPendingSafely(ask.source, ask.seriesId, EntryRef(ask.seriesId, db.tracked().get(ask.source, ask.seriesId)?.title.orEmpty(), ask.sectionId), page.items)
        return page.copy(items = page.items.inLanguageOrder(ask.order)).also { keptPages.put(ask, cursor, it) }
    }

    /**
     * This repository for one lookup of a neighbouring entry: it asks for nothing twice, and takes pages from [keptPages] first. With [requests] it asks the source for
     * that many pages at most, then throws [WalkUnfinishedException]; null when a person waits for the answer, however far it is.
     */
    private class Walked(private val real: RoomSeriesRepository, private val requests: Int? = null) :
        SeriesRepository by real,
        KeptEntries {
        private val began = real.clock()
        private val asks = mutableMapOf<String, SectionAsk>()
        private val read = mutableMapOf<Pair<String, String?>, Page<Item>>()
        private val works = mutableMapOf<String, SeriesInfo>()
        private var asked = 0
        private var usedOld = false

        /** The sections of which a page from before this lookup was read, and those read once more for that. */
        private val usedKept = mutableSetOf<String>()
        private val readAgain = mutableSetOf<String>()

        val unasked: Boolean get() = requests != null

        override suspend fun info(source: String, seriesId: String): SeriesInfo = works.getOrPut(seriesId) { real.info(source, seriesId) }

        suspend fun askOf(source: String, seriesId: String, sectionId: String, series: Series?): SectionAsk = asks.getOrPut(sectionId) { real.askOf(source, seriesId, sectionId, series) }

        override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> {
            if (onDevice(source)) return real.sectionEntries(source, seriesId, sectionId, cursor, series)
            return read.getOrPut(sectionId to cursor) {
                val ask = askOf(source, seriesId, sectionId, series)
                runCatchingExceptions {
                    real.keptPages.page(
                        ask,
                        cursor,
                        onKept = { at ->
                            if (at < began) usedKept += sectionId
                            if (!isFresh(at, real.clock(), CHANGED_MILLIS)) usedOld = true
                        },
                    ) {
                        if (requests != null && asked++ >= requests) throw WalkUnfinishedException()
                        real.fetchPage(ask, cursor)
                    }
                }.onFailure {
                    // why: a source may stop taking the cursor an old page gave, and going on from that page would then fail every time; only a person's own try is worth all the pages
                    if (usedOld && !unasked) forget()
                }.getOrThrow()
            }
        }

        private suspend fun forget() {
            asks.values.forEach { real.keptPages.forget(it) }
            read.clear()
            usedKept.clear()
            usedOld = false
        }

        override suspend fun missed(source: String, ref: EntryRef, id: String): Boolean {
            val sectionId = ref.sectionId
            if (sectionId == null || onDevice(source)) return false
            val ask = askOf(source, ref.seriesId, sectionId, null)
            val kept = sectionId in usedKept
            if (!kept) real.keptPages.notListed(ask, id)
            // why: a page kept from before can lack an entry that is there by now, and only a person's own lookup is worth reading them all again
            if (unasked) throw if (kept) WalkUnfinishedException() else EntryNotListedException()
            if (!kept || real.keptPages.isUnlisted(ask, id) || !readAgain.add(sectionId)) return false
            real.keptPages.forget(ask)
            read.keys.removeAll { it.first == sectionId }
            usedKept -= sectionId
            return true
        }
    }

    /** The entries of a work that no extension gives: a book on this device or a torrent. */
    private suspend fun deviceEntries(source: String, id: String, sectionId: String): Page<Item> = if (source == TORRENT_SOURCE) Page(torrents.entries(id, sectionId)) else localEntries(id)

    private suspend fun localEntries(hash: String): Page<Item> = Page(if (localBooks.hasCopy(hash)) listOf(localBooks.entry(hash)) else emptyList())

    override suspend fun followSeries(source: String, series: Series, groupIds: Set<Long>, newGroups: List<String>, awaitFetch: Boolean): List<Long> {
        require(canFollow(source)) { "a book on this device or a torrent cannot be followed" }
        val row = Subscription(
            source, series.id, series.title, url = series.url, avatar = series.poster, addedAtMillis = clock(),
            description = series.description.orEmpty(), tags = tagsText(series.genres), kind = SubscriptionKind.SERIES,
        )
        val created = groups.addSubscription(row, groupIds, newGroups)
        val sub = db.subscriptions().get(source, series.id) ?: return created
        rememberSeriesIds(db, clock, source, series)
        if (awaitFetch) fetchEntries(sub, series) else firstFetches.start(sub.key) { fetchEntries(sub, series) }
        return created
    }

    private suspend fun fetchEntries(sub: Subscription, series: Series) {
        val source = sub.source
        val now = clock()
        val error = runCatchingExceptions {
            sourceCalls.callSource(source) { rt -> feedWrites.store(seriesFeed.items(rt, sub, now, series), at = now, checked = setOf(sub.key)) }
            null
        }.getOrElse { e ->
            // why: what the app's own source lacks is of this device alone, and the row syncs
            e.takeUnless(::lacksSetUp)?.errorText()
        }
        db.subscriptions().setRefreshed(source, series.id, now, error)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun seriesContinue(source: String, seriesId: String): Flow<SeriesContinue?> = db.history().observeLastOfSeries(source, seriesId)
        .distinctUntilChanged { a, b -> a?.itemId == b?.itemId && a?.finished == b?.finished }
        .mapLatest { last -> last?.let { continues.after(it) { continueAfter(it) } } }

    private suspend fun continueAfter(last: HistoryEntry): SeriesContinue? {
        if (!last.finished) return SeriesContinue(last.toPlayItem(), resume = true)
        val requests = if (continues.stoppedLately(last)) 0 else UNASKED_PAGES
        val next = runCatchingExceptions {
            entryAfter(last, Walked(this, requests))
        }.getOrElse { e ->
            if (e is WalkUnfinishedException) {
                // why: a lookup that could ask for nothing got no further, and counting it as a stop would hold back the next one for as long as the page is opened again
                if (requests > 0) continues.stopped(last)
                // why: what follows is not known, which is not the end
                return SeriesContinue(last.toPlayItem(), resume = true, known = false)
            }
            println("(tyba.series) continue after an entry of ${last.source} failed: ${e.errorText()}")
            null
        }
        return next?.let { SeriesContinue(it, resume = true) }
    }

    private suspend fun entryAfter(last: HistoryEntry, walked: Walked): PlayItem? {
        val ref = last.entry ?: return null
        // why: only a chapter opens in the reader, whose rules pass some over; an episode is stepped to in the player, which has none
        val visit = if (last.type.readable) readerVisit(last.source, ref.seriesId) else ChapterVisit(languageOrder(last.source, ref.seriesId))
        return nextEntry(walked, last.source, ref, last.itemId, visit, WALK_TO_END_MAX_PAGES)?.toPlayItem(last.source)
    }

    override suspend fun entryToContinue(source: String, seriesId: String): PlayItem? {
        val last = db.history().observeLastOfSeries(source, seriesId).first() ?: return null
        return if (last.finished) entryAfter(last, Walked(this)) else last.toPlayItem()
    }

    override suspend fun forgetPages(source: String, seriesId: String): Unit = keptPages.forget(source, seriesId)

    override fun sectionReads(source: String, seriesId: String): Flow<Map<String, SectionReads>> = db.history().observeOfSeries(source, seriesId).map { rows ->
        rows.mapNotNull { r -> r.entry?.sectionId?.let { it to r } }.groupBy({ it.first }, { it.second })
            // why: an entry read in two languages is one finished entry (ADR 0019)
            .mapValues { (_, l) -> SectionReads(l.filter { it.finished }.distinctBy { it.entry?.number ?: it.itemId }.size, l.any { !it.finished }) }
    }

    override fun progress(source: String, itemIds: List<String>): Flow<Map<String, HistoryEntry>> = db.history().observeOf(source, itemIds).map { rows -> rows.associateBy { it.itemId } }

    override suspend fun browsesTags(source: String): Boolean = sourceCalls.callSourceOrNull(source) { it.hasTagged() } ?: false

    override suspend fun tagged(source: String, tagId: String, cursor: String?): Page<Item> = sourceCalls.callSource(source) { it.tagged(tagId, cursor) }

    override suspend fun nextEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit?): Item? = nextEntry(Walked(this), source, ref, currentId, visit, WALK_TO_END_MAX_PAGES)

    private suspend fun nextEntry(walked: Walked, source: String, ref: EntryRef, currentId: String, visit: ChapterVisit?, pages: Int): Item? = walkTo(walked, source, ref, currentId).next(currentId, visit, pages)

    override suspend fun previousEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit?): Item? = previousEntry(source, ref, currentId, visit, WALK_TO_END_MAX_PAGES)

    private suspend fun previousEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit?, pages: Int): Item? = walkTo(Walked(this), source, ref, currentId).previous(currentId, visit, pages)

    private suspend fun walkTo(walked: Walked, source: String, ref: EntryRef, id: String): SectionWalk {
        val section = ref.sectionId.takeIf { walked.unasked && !onDevice(source) }
        if (section != null && keptPages.isUnlisted(walked.askOf(source, ref.seriesId, section, null), id)) throw EntryNotListedException()
        return SectionWalk(walked, source, ref).load(id)
    }

    override fun walk(source: String, ref: EntryRef, items: List<Item>, cursor: String?): SectionWalk = SectionWalk(Walked(this), source, ref, items, cursor)

    override suspend fun entriesAhead(source: String, ref: EntryRef, currentId: String, count: Int, skipRead: Boolean): EntriesAhead {
        val walked = Walked(this, UNASKED_PAGES)
        // why: with no section to look in, what follows the entry is not known either
        var complete = ref.sectionId != null
        val items = chaptersAhead(currentId, ref, count) { at, id ->
            try {
                if (skipRead) nextUnread(walked, source, at, id, null, further = true) else nextEntry(walked, source, at, id, null, WALK_TO_END_MAX_PAGES)
            } catch (_: WalkUnfinishedException) {
                complete = false
                null
            } catch (_: EntryNotListedException) {
                complete = false
                null
            }
        }
        return EntriesAhead(items, complete)
    }

    private suspend fun nextUnread(walked: Walked, source: String, ref: EntryRef, currentId: String, visit: ChapterVisit?, further: Boolean): Item? {
        val passed = mutableSetOf(currentId)
        var at = currentId
        var from = ref
        while (true) {
            val next = nextEntry(walked, source, from, at, visit, pagesOf(further)) ?: return null
            if (db.history().get(source, next.id)?.finished != true) return next
            // why: a source that lists an entry in two sections would be walked round for ever
            if (!passed.add(next.id)) return null
            if (!further && passed.size > SKIP_READ_NEAR_STEPS) throw WalkUnfinishedException()
            at = next.id
            from = next.entry ?: from
        }
    }

    private fun pagesOf(further: Boolean) = if (further) WALK_TO_END_MAX_PAGES else WALK_NEAR_PAGES

    override suspend fun readerVisit(source: String, seriesId: String): ChapterVisit {
        val rules = prefs.distractionsNow()
        return ChapterVisit(languageOrder(source, seriesId)) { rules.hides(Surface.READER, Candidate(source, null, null, it.title, it.type, it.short, it.membersOnly)) }
    }

    override suspend fun readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean, further: Boolean): Item? {
        val visit = readerVisit(source, ref.seriesId)
        return if (skipRead) nextUnread(Walked(this), source, ref, currentId, visit, further) else nextEntry(Walked(this), source, ref, currentId, visit, pagesOf(further))
    }

    override suspend fun readerPrevious(source: String, ref: EntryRef, currentId: String, further: Boolean): Item? = previousEntry(source, ref, currentId, readerVisit(source, ref.seriesId), pagesOf(further))

    override suspend fun chapterPages(source: String, itemId: String, forDownload: Boolean): Pages {
        if (!forDownload) streams.localPages(source, itemId)?.let { return it }
        val pages = sourceCalls.cachedOrFetch(CacheEntry.pages(source, itemId)) {
            sourceCalls.callSource(source) { if (!it.hasPages()) throw PagesUnsupported(source) else it.pages(itemId) }
        }
        // why: merge after the cache so clearing the session never resurrects cookies or a User-Agent from long-lived cached pages
        val headers = sourceCalls.webViewHeaders(source, pages.headers, pages.images.map { it.url })
        return if (headers === pages.headers) pages else pages.copy(headers = headers)
    }

    override suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit): OpenedChapter {
        streams.localPages(source, itemId)?.let { return OpenedChapter(it) }
        val file = sourceCalls.file(source, itemId)
        return if (file?.extension == COMIC_ARCHIVE) comics.open(file, onProgress) else OpenedChapter(chapterPages(source, itemId))
    }

    override suspend fun mayKeepPages(source: String, itemId: String): Boolean = runCatchingExceptions { sourceCalls.file(source, itemId)?.mayBeKept }.getOrNull() != false

    override fun customVolumes(source: String, seriesId: String): Flow<List<CustomVolume>> = db.customVolumes().observe(source, seriesId)

    override suspend fun addCustomVolume(source: String, seriesId: String, title: String, fromNumber: Double?, toNumber: Double?, itemIds: List<String>): CustomVolume {
        val dao = db.customVolumes()
        // why: the read decides the writes (the next position, who loses the moved chapters); two calls at once must not read the same state
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val all = dao.list(source, seriesId)
                val now = clock()
                val moving = itemIds.toSet()
                all.filter { v -> v.itemIds.any { it in moving } }.forEach { dao.upsert(it.copy(itemIds = it.itemIds.filter { id -> id !in moving }, updatedAtMillis = now)) }
                val made = CustomVolume(source, seriesId, Uuid.random().toString(), title, (all.maxOfOrNull { it.position } ?: -1) + 1, fromNumber, toNumber, itemIds.distinct(), now)
                dao.upsert(made)
                made
            }
        }
    }

    override suspend fun updateCustomVolume(volume: CustomVolume): Unit = db.customVolumes().upsert(volume.copy(updatedAtMillis = clock()))

    override suspend fun moveToCustomVolume(source: String, seriesId: String, volumeId: String, itemIds: List<String>) {
        val dao = db.customVolumes()
        val moving = itemIds.toSet()
        val now = clock()
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                for (v in dao.list(source, seriesId)) {
                    val next = if (v.id == volumeId) (v.itemIds + itemIds).distinct() else v.itemIds.filter { it !in moving }
                    if (next != v.itemIds) dao.upsert(v.copy(itemIds = next, updatedAtMillis = now))
                }
            }
        }
    }

    override suspend fun deleteCustomVolume(source: String, seriesId: String, id: String): Unit = db.customVolumes().delete(source, seriesId, id)

    override suspend fun clearCustomVolumes(source: String, seriesId: String): Unit = db.customVolumes().deleteSeries(source, seriesId)

    // why: one transaction, so a page left half way cannot lose the volumes without storing what takes their place
    override suspend fun replaceCustomVolumes(source: String, seriesId: String, blockSize: Int?, overSource: Boolean): Unit = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            if (blockSize == null) clearGrouping(source, seriesId) else setGrouping(source, seriesId, blockSize, overSource)
            clearCustomVolumes(source, seriesId)
        }
    }

    override suspend fun allChapters(source: String, series: Series): List<Item> = series.sections.flatMap { s ->
        SectionWalk(this, source, EntryRef(series.id, series.title, s.id, s.number), series = series).toEnd().items
    }

    override fun grouping(source: String, seriesId: String): Flow<SeriesGrouping?> = db.seriesGrouping().observe(source, seriesId)

    override suspend fun setGrouping(source: String, seriesId: String, blockSize: Int, overSource: Boolean) {
        db.seriesGrouping().upsert(SeriesGrouping(source, seriesId, blockSize.coerceIn(GroupSizeRange), overSource, clock()))
    }

    override suspend fun clearGrouping(source: String, seriesId: String): Unit = db.seriesGrouping().delete(source, seriesId)

    override suspend fun workLanguages(source: String, seriesId: String, seriesLanguages: List<String>?): List<String>? = languagesOfWork.of(source, seriesId, seriesLanguages)

    override suspend fun languageOrder(source: String, seriesId: String, seriesLanguages: List<String>?): List<String> = languagesOfWork.order(source, seriesId, seriesLanguages)

    override suspend fun pickWorkLanguages(source: String, seriesId: String, tags: List<String>) {
        prefs.set(workLanguagesPref(source, seriesId), tags.joinToString(","))
        db.channelCache().deleteSections(source, seriesId)
    }

    override fun sections(scope: CoroutineScope, source: String, seriesId: String, chosenSection: String?, chosenVolume: String?, selectable: Boolean): SeriesSections = SeriesSections(
        scope,
        this,
        source,
        chosenSection,
        chosenVolume,
        cached = { ref -> cachedSectionEntries(source, ref.seriesId, checkNotNull(ref.sectionId))?.let { SectionWalk(this, source, ref, it.items, it.nextCursor) } },
        progressOf = { progress(source, it) },
        shelfOf = { s, series, volume -> shelf(s, source, series, volume, selectable) },
    )

    override fun shelf(scope: CoroutineScope, source: String, series: Series, chosen: String?, selectable: Boolean): SeriesShelf = SeriesShelf(scope, this, prefs, source, series, chosen, selectable)
}
