package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stringPref
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The highest age rating the user allows (docs/library.md). Adult sources show only from [ContentRating.EROTICA] up. */
public val MaxContentRatingPref: Pref<ContentRating> = enumPref("content.maxRating", PrefScope.SYNCED, ContentRating.SUGGESTIVE)

/** The languages the user reads, as comma-separated tags in their order (docs/library.md); empty: the app's language, then English. */
public val ReadingLanguagesPref: Pref<String> = stringPref("content.readingLanguages", PrefScope.SYNCED)

/** The reading languages extensions read as `readingLanguages`: the picked tags, or the app's primary language and English when none is picked. */
public fun readingLanguagesFor(pick: String, appTag: String): List<String> = pick.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    .ifEmpty { listOf(appTag.substringBefore('-').substringBefore('_').lowercase(), "en") }
    .distinct()

/**
 * Whether a source shows content tagged [tag] to someone who reads [pick]: the same tag, or [pick] without a region covers its regions (pt covers pt-BR).
 * es-la, as MangaDex tags Latin American Spanish, is es-419.
 */
public fun languageCovers(pick: String, tag: String): Boolean {
    val p = languageKey(pick)
    val t = languageKey(tag)
    return t == p || t.startsWith("$p-")
}

private fun languageKey(tag: String): String = tag.replace('_', '-').lowercase().let { if (it == "es-la") "es-419" else it }

/** The languages picked for one work (docs/library.md): comma-separated tags from its Series.languages; empty follows ReadingLanguagesPref. */
public fun workLanguagesPref(source: String, seriesId: String): Pref<String> = stringPref("content.work.$source.$seriesId.languages", PrefScope.SYNCED)

/**
 * The languages to ask for a work in (docs/library.md). [pick] (the stored value) when it names tags the work lists, in the pick's order (all of it when the work
 * lists none); else the tags of [seriesLanguages] that [global] covers ([languageCovers]), in [global]'s order; none covered: the
 * work's first language. A work that lists no languages and has no pick gets [global].
 */
public fun effectiveWorkLanguages(pick: String, global: List<String>, seriesLanguages: List<String>): List<String> {
    val picked = pick.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (seriesLanguages.isEmpty()) return picked.ifEmpty { global }
    val named = picked.mapNotNull { p -> seriesLanguages.firstOrNull { it.equals(p, ignoreCase = true) } }.distinct()
    if (named.isNotEmpty()) return named
    val covered = global.flatMap { g -> seriesLanguages.filter { languageCovers(g, it) } }.distinct()
    return covered.ifEmpty { listOf(seriesLanguages.first()) }
}

/** The ratings up to this one, least adult first: what extensions read as `contentRatings`. */
public fun ContentRating.andBelow(): List<ContentRating> = ContentRating.entries.filter { it <= this }

/** Whether the source is adult: its own flag, else the manifest's. */
public fun Manifest.isAdult(sourceId: String?): Boolean = sources.firstOrNull { it.id == sourceId }?.nsfw ?: nsfw

/** The languages the source publishes in: its own list, else the manifest's. */
public fun Manifest.languagesOf(sourceId: String?): List<String> = sources.firstOrNull { it.id == sourceId }?.languages ?: languages

/** Whether an adult source shows under [max]. */
public fun adultSourcesShown(max: ContentRating): Boolean = max >= ContentRating.EROTICA

/**
 * What the host keeps of what a source lists (docs/library.md). [maxRating]: items rated above it are dropped. [adultSource]: an unrated item
 * counts as [ContentRating.EROTICA] instead of [ContentRating.SAFE]. [readingLanguages]: an entry of a series in another language is
 * dropped; empty keeps every language. The default keeps everything.
 */
public data class ContentFilter(
    val maxRating: ContentRating = ContentRating.PORNOGRAPHIC,
    val adultSource: Boolean = false,
    val readingLanguages: List<String> = emptyList(),
) {
    internal fun ratingOf(item: JsonObject): ContentRating {
        val raw = (item["contentRating"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: return if (adultSource) ContentRating.EROTICA else ContentRating.SAFE
        return ContentRating.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ContentRating.PORNOGRAPHIC
    }

    internal fun keeps(item: JsonObject): Boolean {
        if (ratingOf(item) > maxRating) return false
        val isEntry = item["entry"].let { it != null && it !is JsonNull } || item["episode"].let { it != null && it !is JsonNull }
        val language = (item["language"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (isEntry && language != null && readingLanguages.isNotEmpty()) return readingLanguages.any { languageCovers(it, language) }
        return true
    }
}

// why: an item is the only listed object with all of id, type, title and url; sections, comments and streams lack one of them
private fun JsonObject.isItem(): Boolean = "id" in this && "type" in this && "title" in this && "url" in this

/** Drops, from every list in the result, the items [filter] does not keep. A single item (a detail, a series) is left alone: it was asked for. */
internal fun JsonElement.filteredBy(filter: ContentFilter): JsonElement = when (this) {
    is JsonArray -> JsonArray(filter { e -> e !is JsonObject || !e.isItem() || filter.keeps(e) }.map { it.filteredBy(filter) })
    is JsonObject -> JsonObject(mapValues { (_, v) -> v.filteredBy(filter) })
    else -> this
}
