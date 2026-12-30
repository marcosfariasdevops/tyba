package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

/**
 * A MyAnimeList XML list in [text], of manga when [comics], else of anime, with how many [works] it has and the ones left out, but for
 * those the content gate hides.
 */
public class MalExport(public val text: String, public val comics: Boolean, public val works: Int, public val notExported: List<NotExported>)

/** A saved work and the ids its user confirmed for it: the MyAnimeList one, when it is a number, and whether it has an AniList one. */
private class Linked(val work: TrackedWork, val malId: Long?, val aniList: Boolean)

private const val SCORE_STEP = 10.0
private const val NO_DATE = "0000-00-00"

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
    // why: an import keeps one entry for an id, whichever comes last, so of the works linked to one the last one changed speaks for it
    val kept = works.filter { it.malId != null }.groupBy { it.malId }.values.map { same -> same.maxBy { it.work.updatedAtMillis } }.toSet()
    val extensions = db.extensions().list()
    val notExported = works.filter { it !in kept }.mapNotNull { linked ->
        val work = linked.work
        val shown = visibility(work)
        if (shown == ContentVisibility.HIDE) return@mapNotNull null
        val reason = when {
            linked.malId != null -> NotExportedReason.SAME_MAL_ID
            linked.aniList -> NotExportedReason.ANILIST_ONLY
            else -> NotExportedReason.NO_MAL_ID
        }
        NotExported(work.title, sourceName(work.source, extensions, rssLabel = "RSS"), reason, blurred = shown == ContentVisibility.BLUR)
    }
    val entries = works.filter { it in kept }
    return MalExport(malXml(entries, comics), comics, entries.size, notExported)
}

private fun malXml(entries: List<Linked>, comics: Boolean): String = buildString {
    val kind = if (comics) "manga" else "anime"
    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    appendLine("<myanimelist>")
    appendLine("  <myinfo>")
    element("user_export_type", if (comics) 2 else 1)
    element("user_total_$kind", entries.size)
    appendLine("  </myinfo>")
    entries.forEach { linked ->
        appendLine("  <$kind>")
        entry(linked.work, checkNotNull(linked.malId), comics)
        appendLine("  </$kind>")
    }
    appendLine("</myanimelist>")
}

// why: MyAnimeList's own names and order; the volumes read are not written, as Tyba does not count them
private fun StringBuilder.entry(work: TrackedWork, id: Long, comics: Boolean) {
    element(if (comics) "manga_mangadb_id" else "series_animedb_id", id)
    element(if (comics) "manga_title" else "series_title", cdata(work.title))
    element(if (comics) "manga_chapters" else "series_episodes", work.total ?: 0)
    element(if (comics) "my_read_chapters" else "my_watched_episodes", work.progress)
    element("my_start_date", date(work.startedOn))
    element("my_finish_date", date(work.finishedOn))
    element("my_score", tenPoints(work.score))
    element("my_status", statusName(work.status, comics))
    element(if (comics) "my_times_read" else "my_times_watched", work.repeats)
    if (!comics) element("my_rewatching", if (work.status == TrackStatus.REPEATING) 1 else 0)
    // why: without it an import leaves alone what is already on the list
    element("update_on_import", 1)
}

private fun StringBuilder.element(name: String, value: Any) {
    appendLine("    <$name>$value</$name>")
}

// why: 0 is MyAnimeList's "not rated", so a low score stays a score
private fun tenPoints(score: Int?): Int = if (score == null || score <= 0) 0 else (score / SCORE_STEP).roundToInt().coerceIn(1, 10)

private fun date(iso: String?): String = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.toString() ?: NO_DATE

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
