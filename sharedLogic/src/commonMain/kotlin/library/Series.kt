package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException

/**
 * A series page's header (ADR 0019). [followed]: a SERIES subscription exists for it. [error]: series() failed and [series] is the
 * cached copy or, failing that, what the subscription knows (no sections).
 */
public data class SeriesInfo(val source: String, val series: Series, val followed: Boolean, val error: String? = null)

// why: cached section pages written before inheritance can still hold unrated entries
internal fun Page<Item>.withCachedSeriesRating(rating: ContentRating?, max: ContentRating): Page<Item> {
    if (rating == null) return this
    return copy(
        items = items.mapNotNull {
            if (it.contentRating != null) {
                it
            } else if (rating <= max) {
                it.copy(contentRating = rating)
            } else {
                null
            }
        },
    )
}

/**
 * The feed items of a followed series: the first page of its last section (in [Series.sections] order), or none when it has no sections.
 * [known]: the series when the caller has just read it, saving the call. Every item carries an [EntryRef], filled from the section when the source left it out.
 */
internal suspend fun Library.seriesFeed(rt: ExtensionRuntime, sub: Subscription, now: Long, known: Series? = null): List<FeedItem> {
    val series = known ?: rt.series(sub.creatorId, seriesRepository.workLanguages(sub.source, sub.creatorId)).also { keepSeriesDetails(sub, it) }
    val section = series.sections.lastOrNull() ?: return emptyList()
    // why: the feed and its notifications only carry what can open; the series page still lists an unavailable chapter (API 1.29.0)
    val page = rt.section(series.id, section.id, languages = seriesRepository.workLanguages(sub.source, series.id, series.languages), seriesRating = series.contentRating)
    applyPendingSafely(sub.source, series.id, EntryRef(series.id, series.title, section.id, section.number), page.items)
    return page.items.filter { it.unavailable == null }.map {
        it.withEntry(EntryRef(series.id, series.title, section.id, section.number)).toFeedItem(sub, now).copy(creatorName = series.title)
    }
}

// why: a failure of the import's leftovers must never fail the page that happens to load the chapters
internal suspend fun Library.applyPendingSafely(source: String, seriesId: String, ref: EntryRef, items: List<Item>) {
    try {
        applyPendingProgress(source, seriesId, ref, items)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        println("(tyba.import) applying pending progress of $seriesId failed: ${e.errorText()}")
    }
}

/** Stores what a refresh read of a followed series: its title, poster, link, description and genres on the subscription, and the series in the cache. A blank field keeps the old value. */
private suspend fun Library.keepSeriesDetails(sub: Subscription, series: Series) {
    write(CacheEntry.series(sub.source, sub.creatorId), series)
    db.rememberSeriesIds(clock, sub.source, series, sub.creatorId)
    val next = sub.copy(
        name = series.title.ifBlank { sub.name },
        avatar = series.poster?.takeIf { it.isNotBlank() } ?: sub.avatar,
        url = series.url.ifBlank { null } ?: sub.url,
        description = series.description?.takeIf { it.isNotBlank() } ?: sub.description,
        tags = if (series.genres.isEmpty()) sub.tags else tagsText(series.genres),
    )
    if (next != sub) db.subscriptions().setSeriesDetails(sub.source, sub.creatorId, next.name, next.avatar, next.url, next.description, next.tags)
}

/** What a series page's Continue plays (ADR 0019): [item], and [resume] when it carries on from history rather than starting the series. */
public data class SeriesContinue(val item: PlayItem, val resume: Boolean)

/** How far the user is in one section of a series: its entries finished and whether one is part read. */
public data class SectionReads(val finished: Int, val started: Boolean)
