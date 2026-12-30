package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.effectiveWorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read

/**
 * A work's reading languages and the order its entries are listed in (docs/library.md). [SeriesRepository] and [SeriesFeed] both read them,
 * so they live here rather than on the repository, which would make the two need each other.
 */
internal class WorkLanguages(private val prefs: PrefStore, private val sourceCalls: SourceCalls) {
    /** See [SeriesRepository.workLanguages]. */
    suspend fun of(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String>? {
        val pick = prefs.prefValue(workLanguagesPref(source, seriesId))
        val listed = seriesLanguages ?: sourceCalls.read(CacheEntry.series(source, seriesId))?.value?.languages.orEmpty()
        if (pick.isBlank() && listed.isEmpty()) return null
        return effectiveWorkLanguages(pick, global(), listed)
    }

    /** See [SeriesRepository.languageOrder]. */
    suspend fun order(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String> = of(source, seriesId, seriesLanguages) ?: global()

    private suspend fun global(): List<String> = readingLanguagesFor(prefs.prefValue(ReadingLanguagesPref), deviceLanguageTag())
}
