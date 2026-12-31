package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

private const val ROOT = "myanimelist"
private const val SCORE_STEP = 10
private const val BEST_SCORE = 10

/** The names of what one kind of list says in its own words; the rest is the same in both. [page]: where its entries are on the site. */
private enum class MalKind(val tag: String, val type: ContentType, val id: String, val title: String, val total: String, val done: String, val repeats: String, val repeating: String) {
    ANIME("anime", ContentType.VIDEO, "series_animedb_id", "series_title", "series_episodes", "my_watched_episodes", "my_times_watched", "my_rewatching"),
    MANGA("manga", ContentType.COMIC, "manga_mangadb_id", "manga_title", "manga_chapters", "my_read_chapters", "my_times_read", "my_rereading"),
    ;

    val page: String get() = "https://myanimelist.net/$tag/"
}

/** Whether [file] is a list of MyAnimeList, of its export or of a service that writes the same. */
internal fun looksLikeMal(file: ImportFile): Boolean = file.head.contains("<$ROOT", ignoreCase = true)

/** The anime and manga in a MyAnimeList XML list (docs/backup.md). An entry without its id there says nothing that could find it again, so it is only counted. */
internal fun readMal(xml: String): ForeignLibrary {
    // why: a list cut short would lose entries without a word, and the last id left could be half of one
    require(xml.contains("</$ROOT", ignoreCase = true)) { "the list is cut short" }
    val root = Ksoup.parse(xml, parser = Parser.xmlParser()).children().firstOrNull()
    require(root != null && root.tagName().equals(ROOT, ignoreCase = true)) { "not a MyAnimeList list" }
    var unreadable = 0
    val works = root.children().mapNotNull { entry ->
        val kind = MalKind.entries.firstOrNull { entry.tagName().equals(it.tag, ignoreCase = true) } ?: return@mapNotNull null
        MalEntry(kind, entry).work().also { if (it == null) unreadable++ }
    }
    return ForeignLibrary(works = works, unreadable = unreadable)
}

/** One entry of the list; each of its values is an element of its own. */
private class MalEntry(private val kind: MalKind, element: Element) {
    private val values = element.children().associate { it.tagName().lowercase() to it.wholeText().trim() }

    private fun text(name: String): String? = values[name]?.takeIf { it.isNotEmpty() }

    private fun count(name: String): Int? = text(name)?.toIntOrNull()?.takeIf { it > 0 }

    // why: some tools write the flag as a word
    private fun flag(name: String): Boolean = count(name) != null || text(name).equals("yes", ignoreCase = true)

    // why: a score out of the 10 points says nothing of what was meant
    private fun score(): Int? = text("my_score")?.toDoubleOrNull()?.takeIf { it > 0 && it <= BEST_SCORE }?.let { (it * SCORE_STEP).roundToInt() }

    // why: a day MyAnimeList does not know is 0000-00-00, and one it knows in part has 00 for the rest
    private fun date(name: String): String? = text(name)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.toString()

    fun work(): ForeignWork? {
        val id = text(kind.id)?.toLongOrNull()?.takeIf { it > 0 }?.toString() ?: return null
        return ForeignWork(
            ref = id,
            work = ImportedWork(
                kind.type, text(kind.title) ?: id, "", null, status(),
                score = score(),
                tags = emptyList(),
                startedOn = date("my_start_date"), finishedOn = date("my_finish_date"),
                // why: the file does not say, and a work is added when it is linked
                addedAtMillis = 0,
                total = count(kind.total), repeats = count(kind.repeats) ?: 0, notes = text("my_comments").orEmpty(), progress = count(kind.done) ?: 0,
                ids = mapOf(TrackerService.MAL.scheme to id),
            ),
            link = kind.page + id,
        )
    }

    // why: the export writes the names, and MyAnimeList's import also takes the numbers that other tools write
    private fun status(): TrackStatus = when {
        flag(kind.repeating) -> TrackStatus.REPEATING

        else -> when (text("my_status")?.lowercase()) {
            "watching", "reading", "1" -> TrackStatus.CURRENT
            "completed", "2" -> TrackStatus.COMPLETED
            "on-hold", "3" -> TrackStatus.PAUSED
            "dropped", "4" -> TrackStatus.DROPPED
            else -> TrackStatus.PLANNED
        }
    }
}
