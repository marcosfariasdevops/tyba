package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.effectiveWorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.languageCovers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref

/** The tags calls for this work ask for (docs/library.md); null when the work has no pick and lists no languages, so the runtime's global list applies. [seriesLanguages]: the work's languages when the caller has the series, else read from the cached series. */
public suspend fun Library.workLanguages(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String>? {
    val pick = prefValue(workLanguagesPref(source, seriesId))
    val listed = seriesLanguages ?: read(CacheEntry.series(source, seriesId))?.value?.languages.orEmpty()
    if (pick.isBlank() && listed.isEmpty()) return null
    val global = readingLanguagesFor(prefValue(ReadingLanguagesPref), java.util.Locale.getDefault().toLanguageTag())
    return effectiveWorkLanguages(pick, global, listed)
}

/** Saves [tags] as the work's pick (empty: back to the default) and drops its cached section pages, which were filtered by the old list. */
public suspend fun Library.pickWorkLanguages(source: String, seriesId: String, tags: List<String>) {
    set(workLanguagesPref(source, seriesId), tags.joinToString(","))
    db.channelCache().deleteSections(source, seriesId)
}

/** The languages a work's calls are ordered by (docs/library.md): its effective list, else the global one. */
internal suspend fun Library.languageOrder(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String> = workLanguages(source, seriesId, seriesLanguages) ?: readingLanguagesFor(prefValue(ReadingLanguagesPref), java.util.Locale.getDefault().toLanguageTag())

/** The place of [language] in [languages]: the index of the first tag covering it; [languages]`.size` for a null language or one not listed. */
internal fun languageRank(language: String?, languages: List<String>): Int {
    if (language == null) return languages.size
    val at = languages.indexOfFirst { languageCovers(it, language) }
    return if (at < 0) languages.size else at
}

/**
 * Within each run of consecutive items that are the same entry (same section and number, different language) puts the rows in the
 * order of [languages], the first on top; a row with no language or one not in [languages] goes last. Everything else keeps its place.
 */
public fun List<Item>.inLanguageOrder(languages: List<String>): List<Item> {
    fun rank(item: Item): Int = languageRank(item.language, languages)
    val out = ArrayList<Item>(size)
    var i = 0
    while (i < size) {
        val entry = this[i].entry
        var j = i + 1
        if (entry?.number != null) {
            while (j < size && this[j].entry?.let { it.sectionId == entry.sectionId && it.number == entry.number } == true) j++
        }
        out += if (j - i > 1) subList(i, j).sortedBy(::rank) else subList(i, j)
        i = j
    }
    return out
}
