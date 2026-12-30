package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.longOrNull
import kotlin.math.ceil

private const val FAVOURITES = "favourites"
private const val HISTORY = "history"
private const val CATEGORIES = "categories"

/** The longest list a place is worked out for; a longer one is a damaged count. */
private const val MAX_CHAPTERS = 10_000

// why: the percent was rounded to a 32-bit float, so a place at the end of a chapter can come out a little after it, in the next one
private const val ROUNDING = 1e-3

/** Whether [file] is a Kotatsu backup: a zip whose entries, JSON arrays without a file ending, are named after what they hold. */
internal fun looksLikeKotatsu(file: ImportFile): Boolean = FAVOURITES in file.entries || (HISTORY in file.entries && "index" in file.entries)

/**
 * The favourites of a Kotatsu backup with their categories and how far each was read. The fields are those that
 * https://github.com/galpt/mk-bkconv and https://github.com/RodrigoT/kotatsu2mihon (both MIT) document. The backup names a chapter only by an
 * id of Kotatsu's own, so a bookmark cannot be placed, and the place in a work is its position in the list of chapters ([placeOf]).
 */
internal fun readKotatsu(file: ImportFile): WorksBackup {
    if (FAVOURITES !in file.entries) throw BackupRejected("This Kotatsu backup has no favourites")
    val places = HashMap<Long, ListPlace>()
    for (row in file.rows(HISTORY)) {
        val id = row.long("manga_id") ?: continue
        placeOf(row)?.let { places[id] = it }
    }
    val sources = LinkedHashMap<String, MSource>()
    val works = file.rows(FAVOURITES).mapNotNull { row -> favouriteOf(row) }.groupBy { it.id }.map { (id, rows) ->
        val first = rows.first()
        val source = sources.getOrPut(first.source) { MSource(first.source, sources.size + 1L) }
        val entry = MManga(source.sourceId, first.link, first.title, first.cover, rows.mapNotNull { it.addedAt }.minOrNull() ?: 0)
        BackupWork(ContentType.COMIC, entry, rows.mapNotNullTo(LinkedHashSet()) { it.category }, places[id])
    }
    val categories = file.rows(CATEGORIES).sortedBy { it.long("sort_key") ?: 0 }.mapNotNull { row ->
        val id = row.long("category_id")
        val title = row.text("title")
        if (id == null || title == null) null else MCategory(title, id)
    }
    return WorksBackup(ForeignApp.KOTATSU, works, categories, sources.values.toList())
}

/** A row of the favourites: a manga in one category, so a manga in several has several rows. */
private class Favourite(val id: Long, val link: String, val title: String, val cover: String?, val source: String, val category: Long?, val addedAt: Long?)

private fun favouriteOf(row: JsonObject): Favourite? {
    val manga = row["manga"] as? JsonObject ?: return null
    val id = manga.long("id") ?: row.long("manga_id") ?: return null
    val link = manga.text("public_url") ?: manga.text("url") ?: return null
    return Favourite(
        id,
        link,
        manga.text("title").orEmpty(),
        webAddress(manga.text("large_cover_url")) ?: webAddress(manga.text("cover_url")),
        manga.text("source") ?: ForeignApp.KOTATSU.label,
        row.long("category_id"),
        row.long("created_at")?.takeIf { it > 0 },
    )
}

/**
 * How far the work of a history [row] was read: `ceil(percent * chapters)` is the position of its current chapter, as
 * https://github.com/TripShuti/kotatsu-syncserver documents. That chapter stays in progress even at its end: the position is an estimate, and a
 * wrong read mark is worse than a missing one. Null when the row does not tell.
 */
private fun placeOf(row: JsonObject): ListPlace? {
    val chapters = (row["chapters"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..MAX_CHAPTERS } ?: return null
    val percent = (row["percent"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it in 0.0..1.0 } ?: return null
    val position = ceil(percent * chapters - ROUNDING).toInt().coerceIn(1, chapters)
    return ListPlace(position, row.long("page")?.coerceAtLeast(0) ?: 0)
}

/** The rows of the entry [name] that were not deleted in the app; none when the backup was made without it. */
private fun ImportFile.rows(name: String): List<JsonObject> {
    if (name !in entries) return emptyList()
    val rows: JsonArray = runCatching { Json.parseToJsonElement(text(name).removePrefix(BOM)).jsonArray }.getOrElse { e ->
        if (e is BackupRejected) throw e
        throw IllegalArgumentException("not a Kotatsu backup", e)
    }
    return rows.mapNotNull { it as? JsonObject }.filter { (it.long("deleted_at") ?: 0) <= 0 }
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
