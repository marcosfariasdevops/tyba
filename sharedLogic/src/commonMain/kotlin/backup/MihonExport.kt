package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReadChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/**
 * Why a work is not in an export for another app. Mihon: no import told a Mihon source for its extensions, or nothing tells its address there.
 * MyAnimeList: it has no id there, only an AniList one or none, or another work in the file has the same id.
 */
public enum class NotExportedReason { NO_SOURCE, NO_LINK, NO_MAL_ID, ANILIST_ONLY, SAME_MAL_ID }

/** A work an export left out, with the name of its extension. [blurred]: the content gate blurs it, so a list masks its title. */
public data class NotExported(val title: String, val source: String, val reason: NotExportedReason, val blurred: Boolean = false)

/** A Mihon backup (`.tachibk`) in [bytes], with how many [works] it has and the ones left out, but for those the content gate hides. */
public class MihonExport(public val bytes: ByteArray, public val works: Int, public val notExported: List<NotExported>)

/** One source of a work, and the page of the work there. */
private class WorkPage(val key: WorkKey, val url: String)

private class MihonPlace(val source: MihonSourceLink, val key: WorkKey, val url: String)

/**
 * The saved comics as a Mihon backup (docs/backup.md). [known]: the Mihon sources that imports told. [listNames]: the category that the works of
 * each status go to, beside one for each of their tags. Dates count from the start of the day in [zone].
 * [visibility]: what the content gate does with a comic, which decides how one left out is told and not what is in the file. Runs in the caller's transaction.
 */
internal suspend fun mihonExport(db: TybaDatabase, known: List<MihonSourceLink>, listNames: Map<TrackStatus, String>, zone: TimeZone, visibility: (TrackedWork) -> ContentVisibility): MihonExport {
    val comics = db.tracked().works().filter { it.type == ContentType.COMIC }.sortedBy { it.title.lowercase() }
    val joined = db.workSources().listAll().sortedBy { it.position }.groupBy { WorkKey(it.homeSource, it.homeSeriesId) }
    val extensions = db.extensions().list()
    val marks = ComicMarks(db.history().readChapters(), db.pendingProgress().list())
    val trackers = ComicTrackers(db.externalIds().list(), db.trackerRecords().list(), zone)
    val categories = categoriesOf(comics, listNames)

    val notExported = mutableListOf<NotExported>()
    val placed = mutableListOf<Pair<TrackedWork, MihonPlace>>()
    val pages = HashMap<WorkKey, List<WorkPage>>()
    for (work in comics) {
        val home = WorkKey(work.source, work.seriesId)
        val sources = listOf(WorkPage(home, work.url)) + joined[home].orEmpty().map { WorkPage(WorkKey(it.source, it.seriesId), it.url) }.filter { it.key != home }
        pages[home] = sources
        val linked = sources.mapNotNull { page -> known.ofExtension(page.key.source, page.url)?.let { it to page } }
        val place = linked.firstNotNullOfOrNull { (source, page) -> source.linkOf(page.key.seriesId, page.url)?.let { MihonPlace(source, page.key, it) } }
        if (place == null) {
            val shown = visibility(work)
            val reason = if (linked.isEmpty()) NotExportedReason.NO_SOURCE else NotExportedReason.NO_LINK
            if (shown != ContentVisibility.HIDE) notExported += NotExported(work.title, sourceName(work.source, extensions, rssLabel = "RSS"), reason, blurred = shown == ContentVisibility.BLUR)
        } else {
            placed += work to place
        }
    }

    val used = LinkedHashSet<String>()
    placed.forEach { (work, _) -> used += work.categoryNames(listNames) }
    val order = categories.filter { it in used }.withIndex().associate { (i, name) -> name to i.toLong() }
    val manga = placed.map { (work, place) ->
        val home = WorkKey(work.source, work.seriesId)
        val chapters = marks.of(place, pages.getValue(home).map { it.key })
        MManga(
            source = place.source.id,
            url = withoutUserInfo(place.url),
            title = work.title,
            thumbnailUrl = webAddress(work.poster)?.let(::withoutUserInfo),
            dateAdded = work.addedAtMillis,
            chapters = chapters,
            categories = work.categoryNames(listNames).map { order.getValue(it) }.sorted(),
            tracking = trackers.of(work, chapters),
        )
    }
    val backup = MBackup(
        manga = manga,
        categories = order.map { (name, at) -> MCategory(name, at) },
        sources = placed.map { (_, place) -> place.source }.distinct().map { MSource(it.name, it.id) },
    )
    return MihonExport(encodeMihonBackup(backup), manga.size, notExported)
}

private fun TrackedWork.categoryNames(listNames: Map<TrackStatus, String>): Set<String> = listOfNotNull(listNames[status]).plus(tagList).toSet()

/** Every category [comics] could be in, the statuses in their own order and then the tags. */
private fun categoriesOf(comics: List<TrackedWork>, listNames: Map<TrackStatus, String>): List<String> = (TrackStatus.entries.mapNotNull(listNames::get) + comics.flatMap { it.tagList }.distinct().sortedBy { it.lowercase() }).distinct()

/** The chapters read or begun: [history], and the [waiting] marks of an import whose chapter list has not loaded yet. */
private class ComicMarks(history: List<ReadChapter>, waiting: List<PendingProgress>) {
    private val history = history.groupBy { WorkKey(it.source, it.entry.seriesId) }
    private val waiting = waiting.groupBy { WorkKey(it.source, it.seriesId) }

    /** The marks of a work in [place], and what was read on the other [sources] of it, which count for the chapters of the same number. */
    fun of(place: MihonPlace, sources: List<WorkKey>): List<MChapter> {
        val elsewhere = sources.filter { it != place.key }.flatMap { marks(it, emptySet(), ::chapterPath) }.filter { it.read && it.chapterNumber >= 0 }
        val own = marks(place.key, elsewhere.mapTo(HashSet()) { it.chapterNumber }, place.source::pageOf)
        val known = own.filter { it.read }.mapTo(HashSet()) { it.chapterNumber }
        // why: Mihon has no such chapter, and hands the mark on to its own of that number when the list loads
        return (own + elsewhere.filter { it.chapterNumber !in known }).distinctBy { it.url }.sortedBy { it.chapterNumber }
    }

    private fun marks(series: WorkKey, readElsewhere: Set<Float>, link: (String) -> String?): List<MChapter> {
        fun chapter(url: String, name: String, finished: Boolean, page: Long, number: Double?): MChapter {
            val at = number?.toFloat() ?: UNKNOWN_NUMBER
            val read = finished || at in readElsewhere
            return MChapter(withoutUserInfo(url), name, read, if (read) 0 else page, at)
        }
        return history[series].orEmpty().map { chapter(link(it.url)?.ifEmpty { null } ?: it.itemId, it.title, it.finished, it.page, it.entry.number) } +
            waiting[series].orEmpty().map { chapter(it.chapterUrl, it.title, it.finished, it.page.toLong(), it.number) }
    }

    private companion object {
        const val UNKNOWN_NUMBER = -1f
    }
}

/** The tracker links of the works: the [ids] the user has confirmed, and the [records] an import brought. */
private class ComicTrackers(ids: List<ExternalId>, records: List<TrackerRecord>, private val zone: TimeZone) {
    private val ids = ids.filter { it.confirmed }.groupBy { it.localKey }
    private val records = records.groupBy { WorkKey(it.source, it.seriesId) }

    /** [work]'s entries, which say what Tyba knows now; a record fills in the rest. */
    fun of(work: TrackedWork, chapters: List<MChapter>): List<MTracking> {
        val linked = ids[LocalKeys.tracked(work.source, work.seriesId)].orEmpty().filter { id -> trackerSyncId(id.scheme)?.let(::trackerScheme) != null }.associate { it.scheme to it.id }
        val recorded = records[WorkKey(work.source, work.seriesId)].orEmpty().associateBy { it.service }
        return (linked.keys + recorded.keys).mapNotNull { service ->
            val syncId = trackerSyncId(service) ?: return@mapNotNull null
            // why: a record of another title than the one the work is linked to now says nothing about it
            val record = recorded[service]?.takeIf { service !in linked || it.remoteId == linked[service] }
            entry(syncId, linked[service] ?: record?.remoteId.orEmpty(), work, record, chapters)
        }
    }

    private fun entry(syncId: Int, remoteId: String, work: TrackedWork, record: TrackerRecord?, chapters: List<MChapter>) = MTracking(
        syncId = syncId,
        libraryId = record?.libraryId ?: 0,
        trackingUrl = record?.url?.ifBlank { null }?.let(::withoutUserInfo) ?: trackerPage(syncId, remoteId),
        title = record?.title?.ifBlank { null } ?: work.title,
        lastChapterRead = maxOf(record?.chaptersRead?.toFloat() ?: 0f, chapters.filter { it.read }.maxOfOrNull { it.chapterNumber } ?: 0f),
        totalChapters = record?.totalChapters?.takeIf { it > 0 } ?: work.total ?: 0,
        score = work.score?.takeIf { it > 0 }?.let { trackerPoints(syncId, it) } ?: record?.score?.toFloat() ?: 0f,
        status = trackerCode(syncId, work.status) ?: record?.status ?: 0,
        startedReadingDate = millisOf(work.startedOn ?: record?.startedOn),
        finishedReadingDate = millisOf(work.finishedOn ?: record?.finishedOn),
        mediaId = remoteId.toLongOrNull() ?: 0,
    )

    private fun millisOf(isoDate: String?): Long = isoDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.atStartOfDayIn(zone)?.toEpochMilliseconds() ?: 0
}
