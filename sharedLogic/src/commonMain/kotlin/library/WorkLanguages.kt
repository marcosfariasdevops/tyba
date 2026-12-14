package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.languageCovers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository

// why: a work's own language list and reading order (workLanguages, pickWorkLanguages, languageOrder) live on SeriesRepository; this file keeps the ranking helpers they use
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
