package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.effectiveWorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref

/** The tags calls for this work ask for (ADR 0089); null when the work has no pick and lists no languages, so the runtime's global list applies. [seriesLanguages]: the work's languages when the caller has the series, else read from the cached series. */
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
