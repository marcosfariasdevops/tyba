package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

/**
 * A MyAnimeList XML list in [text], of manga when [comics], else of anime, with how many [works] it has and the ones left out, but for
 * those the content gate hides.
 */
public class MalExport(public val text: String, public val comics: Boolean, public val works: Int, public val notExported: List<NotExported>)

/** A saved work and the ids its user confirmed for it: the MyAnimeList one, when it is a number, and whether it has an AniList one. */
private class Linked(val work: TrackedWork, val malId: Long?, val aniList: Boolean)

/** One entry of the file: the [work], its id on MyAnimeList, and what is [known] of it. */
private data class Entry(val work: TrackedWork, val malId: Long, val known: TrackerEntry)

private const val SCORE_STEP = 10.0

/**
 * The saved comics, or videos and lives, as the list that MyAnimeList imports (docs/backup.md). [visibility]: what the content gate does
 * with a work, which decides how one left out is told and not what is in the file. Runs in the caller's transaction.
 */
internal suspend fun malExport(db: TybaDatabase, comics: Boolean, visibility: (TrackedWork) -> ContentVisibility): MalExport {
    val types = if (comics) setOf(ContentType.COMIC) else setOf(ContentType.VIDEO, ContentType.LIVE)
    val ids = db.externalIds().list().filter { it.confirmed }.groupBy { it.localKey }
    val works = db.tracked().works().filter { it.type in types }.sortedBy { it.title.lowercase() }.map { work ->
        val own = ids[LocalKeys.tracked(work.source, work.seriesId)].orEmpty().associate { it.scheme to it.id.trim() }
        Linked(work, own["mal"]?.toLongOrNull()?.takeIf { it > 0 }, "anilist" in own)
    }
    // why: what an import from Mihon brought of the entry on MyAnimeList fills what the work lacks, as in the first push
    val records = db.trackerRecords().list().filter { it.service == TrackerService.MAL.scheme }.associateBy { Triple(it.source, it.seriesId, it.remoteId) }
    // why: an import keeps one entry for an id, whichever comes last, so of the works linked to one the last one changed speaks for it
    val kept = works.filter { it.malId != null }.groupBy { it.malId }.values.map { same -> same.maxBy { it.work.updatedAtMillis } }.toSet()
    val extensions = db.extensions().list()
    val notExported = works.filter { it !in kept }.mapNotNull { linked ->
        val work = linked.work
        // why: a film cannot be linked to a tracker, so there is nothing to tell of one
        if (work.isFilm) return@mapNotNull null
        val shown = visibility(work)
        if (shown == ContentVisibility.HIDE) return@mapNotNull null
        val reason = when {
            linked.malId != null -> NotExportedReason.SAME_MAL_ID
            linked.aniList -> NotExportedReason.ANILIST_ONLY
            else -> NotExportedReason.NO_MAL_ID
        }
        NotExported(work.title, sourceName(work.source, extensions, rssLabel = "RSS"), reason, blurred = shown == ContentVisibility.BLUR)
    }
    val entries = works.filter { it in kept }.map { linked ->
        val id = checkNotNull(linked.malId)
        Entry(linked.work, id, trackerEntry(linked.work, records[Triple(linked.work.source, linked.work.seriesId, id.toString())]))
    }
    return MalExport(malXml(entries, comics), comics, entries.size, notExported)
}

private fun malXml(entries: List<Entry>, comics: Boolean): String = buildString {
    val kind = if (comics) "manga" else "anime"
    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    appendLine("<myanimelist>")
    appendLine("  <myinfo>")
    element("user_export_type", if (comics) 2 else 1)
    element("user_total_$kind", entries.size)
    appendLine("  </myinfo>")
    entries.forEach {
        appendLine("  <$kind>")
        entry(it, comics)
        appendLine("  </$kind>")
    }
    appendLine("</myanimelist>")
}

// why: MyAnimeList's own names and order. An import writes what an element says over the account's entry, so what Tyba does not know
// has no element, and neither have the volumes read, which it does not count
private fun StringBuilder.entry(entry: Entry, comics: Boolean) {
    val (work, id, known) = entry
    element(if (comics) "manga_mangadb_id" else "series_animedb_id", id)
    element(if (comics) "manga_title" else "series_title", cdata(work.title))
    work.total?.takeIf { it > 0 }?.let { element(if (comics) "manga_chapters" else "series_episodes", it) }
    if (known.progress > 0) element(if (comics) "my_read_chapters" else "my_watched_episodes", known.progress)
    date(known.startedOn)?.let { element("my_start_date", it) }
    date(known.finishedOn)?.let { element("my_finish_date", it) }
    tenPoints(known.score)?.let { element("my_score", it) }
    element("my_status", statusName(known.status, comics))
    if (known.repeats > 0) element(if (comics) "my_times_read" else "my_times_watched", known.repeats)
    if (!comics && known.status == TrackStatus.REPEATING) element("my_rewatching", 1)
    // why: 1 changes an entry that is already on the list, which a work with nothing tracked must not
    element("update_on_import", if (known.saysNothing()) 0 else 1)
}

/** Whether the work was only saved: planned or in progress with nothing watched or read, the latter with no score or date either. */
private fun TrackerEntry.saysNothing(): Boolean = progress == 0 && repeats == 0 &&
    (status == TrackStatus.PLANNED || (status == TrackStatus.CURRENT && tenPoints(score) == null && date(startedOn) == null && date(finishedOn) == null))

private fun StringBuilder.element(name: String, value: Any) {
    appendLine("    <$name>$value</$name>")
}

// why: 0 is MyAnimeList's "not rated", so a low score stays a score
private fun tenPoints(score: Int?): Int? = if (score == null || score <= 0) null else (score / SCORE_STEP).roundToInt().coerceIn(1, 10)

private fun date(iso: String?): String? = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.toString()

private fun statusName(status: TrackStatus, comics: Boolean): String = when (status) {
    TrackStatus.CURRENT, TrackStatus.REPEATING -> if (comics) "Reading" else "Watching"
    TrackStatus.PLANNED -> if (comics) "Plan to Read" else "Plan to Watch"
    TrackStatus.COMPLETED -> "Completed"
    TrackStatus.PAUSED -> "On-Hold"
    TrackStatus.DROPPED -> "Dropped"
}

// why: a title is a source's text: XML has no control characters, and "]]>" would end the section early
private fun cdata(text: String): String {
    val legal = text.filter { it == '\t' || it == '\n' || it == '\r' || (it >= ' ' && it != '\uFFFE' && it != '\uFFFF') }
    return "<![CDATA[" + legal.replace("]]>", "]]]]><![CDATA[>") + "]]>"
}
