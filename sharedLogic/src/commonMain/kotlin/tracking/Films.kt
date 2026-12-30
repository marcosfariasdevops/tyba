package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.serialization.Serializable

// why: the ids of a source's series are its own, and one can start with "film:", so the app's prefix carries its name
internal const val FILM_PREFIX = "tyba.film:"

private const val FACTS_PREFIX = "library.film:"

/** The series id of the row that stands for the film [itemId] in the library (docs/library.md). */
public fun filmId(itemId: String): String = FILM_PREFIX + itemId

/** A video of no series, which can be a work of the library by itself. A torrent's files are the entries of the torrent, and a live has no end. */
public val PlayItem.isFilm: Boolean get() = type == ContentType.VIDEO && entry == null && kind != ItemKind.SERIES && source != TORRENT_SOURCE

/** This work is a film: one video, with no page of its own. */
public val TrackedWork.isFilm: Boolean get() = filmItemId != null

/** The id of the video this work is; null for a series. */
public val TrackedWork.filmItemId: String? get() = filmOf(seriesId)

/** This is the key of a film's row, which is a work by itself: never one of several sources (ADR 0030). */
internal val WorkKey.isFilm: Boolean get() = filmOf(seriesId) != null

/** The id of the video a row with [seriesId] stands for; null for a series'. */
internal fun filmOf(seriesId: String): String? = if (seriesId.startsWith(FILM_PREFIX)) seriesId.removePrefix(FILM_PREFIX) else null

/**
 * What the content gate needs to know of a saved film: the strictest [rating] the film was ever seen with, null being the default of its source, and who made it.
 * A film with no facts is unknown, which is not the same as unrated.
 */
public data class FilmFacts(val rating: ContentRating? = null, val creatorId: String? = null, val creatorName: String? = null)

/** The facts of the film [itemId] of [source], a synced row beside its tracked one, so they outlive the history that tells them too; null for a film not saved. */
internal fun filmFactsPref(source: String, itemId: String): Pref<FilmFacts?> = Pref("$FACTS_PREFIX$source/$itemId", PrefScope.SYNCED, null, ::factsText, ::factsOf)

internal fun isFilmFactsKey(key: String): Boolean = key.startsWith(FACTS_PREFIX)

// why: the rating is text here, since one added by a later version has to read as strict and not fail the whole value
@Serializable
private data class StoredFacts(val rating: String? = null, val creatorId: String? = null, val creatorName: String? = null)

private fun factsText(facts: FilmFacts?): String = lenientJson.encodeToString(StoredFacts.serializer(), StoredFacts(facts?.rating?.name, facts?.creatorId, facts?.creatorName))

private fun factsOf(text: String): FilmFacts {
    val stored = runCatching { lenientJson.decodeFromString(StoredFacts.serializer(), text) }.getOrNull() ?: return FilmFacts(ContentRating.PORNOGRAPHIC)
    val rating = stored.rating?.let { name -> ContentRating.entries.firstOrNull { it.name == name } ?: ContentRating.PORNOGRAPHIC }
    return FilmFacts(rating, stored.creatorId, stored.creatorName)
}

/** The stricter rating of the two, and whoever is known to have made the film. */
internal fun FilmFacts.strictest(other: FilmFacts?): FilmFacts = if (other == null) this else FilmFacts(listOfNotNull(rating, other.rating).maxOrNull(), creatorId ?: other.creatorId, creatorName ?: other.creatorName)

/** Two values of one row of [filmFactsPref] as one, for a backup merged over what is there. */
internal fun strictestFacts(a: String, b: String): String = factsText(factsOf(a).strictest(factsOf(b)))

internal val PlayItem.filmFacts: FilmFacts get() = FilmFacts(contentRating, creatorId, creatorName)

internal val HistoryEntry.filmFacts: FilmFacts get() = FilmFacts(contentRating, creatorId, creatorName)

/** The facts of the films among [works], from the [settings] rows and from the [watched] films of history; a film neither knows is left out. */
internal fun filmFacts(works: List<TrackedWork>, settings: Map<String, String>, watched: List<HistoryEntry>): Map<SubKey, FilmFacts> {
    val seen = watched.associateBy { SubKey(it.source, filmId(it.itemId)) }
    return works.mapNotNull { w ->
        val pref = filmFactsPref(w.source, w.filmItemId ?: return@mapNotNull null)
        val key = SubKey(w.source, w.seriesId)
        val history = seen[key]?.filmFacts
        (settings[pref.key]?.let(::factsOf)?.strictest(history) ?: history)?.let { key to it }
    }.toMap()
}
