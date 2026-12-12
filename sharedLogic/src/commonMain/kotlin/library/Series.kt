package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.hasLocalCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.localBookEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.localBookSeries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

/**
 * A series page's header (ADR 0019). [followed]: a SERIES subscription exists for it. [error]: series() failed and [series] is the
 * cached copy or, failing that, what the subscription knows (no sections).
 */
public data class SeriesInfo(val source: String, val series: Series, val followed: Boolean, val error: String? = null)

private fun Subscription.toSeries() = Series(creatorId, name, url.orEmpty(), poster = avatar)

/** The series' header, from the cache while fresh (docs/network.md), else from the source and stored. A failed call never throws: see [SeriesInfo.error]. */
public suspend fun Library.seriesInfo(source: String, seriesId: String): SeriesInfo {
    if (source == LOCAL_SOURCE) return SeriesInfo(source, localBookSeries(seriesId), followed = false)
    val sub = db.subscriptions().get(source, seriesId)?.takeIf { it.kind == SubscriptionKind.SERIES }
    val entry = CacheEntry.series(source, seriesId)
    val cached = read(entry)
    if (cached?.fresh == true) return SeriesInfo(source, cached.value, sub != null)
    return try {
        val languages = workLanguages(source, seriesId, cached?.value?.languages)
        val s = callSource(source) { it.series(seriesId, languages) }
        write(entry, s)
        if (sub != null || db.mediaLinks().membersFor(source, seriesId).any { it.kind == SubscriptionKind.SERIES }) rememberSeriesIds(source, s, seriesId)
        SeriesInfo(source, s, sub != null)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        SeriesInfo(source, cached?.value ?: sub?.toSeries() ?: Series(seriesId, seriesId, ""), sub != null, e.errorText())
    }
}

/** The cached first page of a section's entries, translations of a chapter in the reading-language order, or null. */
public suspend fun Library.cachedSectionEntries(source: String, seriesId: String, sectionId: String, series: Series? = null): Page<Item>? {
    if (source == LOCAL_SOURCE) return localEntries(seriesId)
    val page = read(CacheEntry.section(source, seriesId, sectionId))?.value ?: return null
    val work = series ?: read(CacheEntry.series(source, seriesId))?.value
    val rated = page.withCachedSeriesRating(work?.contentRating, prefValue(MaxContentRatingPref))
    return rated.copy(items = rated.items.inLanguageOrder(languageOrder(source, seriesId, work?.languages)))
}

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

/** One page of a section's entries in order; with [cursor] null the result replaces the cached first page. */
public suspend fun Library.sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String? = null, series: Series? = null): Page<Item> {
    if (source == LOCAL_SOURCE) return localEntries(seriesId)
    val work = series ?: read(CacheEntry.series(source, seriesId))?.value
    val languages = workLanguages(source, seriesId, work?.languages.orEmpty())
    val page = callSource(source) { it.section(seriesId, sectionId, cursor, languages, seriesRating = work?.contentRating) }
    if (cursor == null) write(CacheEntry.section(source, seriesId, sectionId), page)
    applyPendingSafely(source, seriesId, EntryRef(seriesId, db.tracked().get(source, seriesId)?.title.orEmpty(), sectionId), page.items)
    return page.copy(items = page.items.inLanguageOrder(languageOrder(source, seriesId, work?.languages.orEmpty())))
}

private suspend fun Library.localEntries(hash: String): Page<Item> = Page(if (hasLocalCopy(hash)) listOf(localBookEntry(hash)) else emptyList())

/** Follows [series] as a SERIES subscription, ticks [groupIds] and [newGroups] like subscribe does, and stores its latest section's first page in the feed at once. Returns the created group ids. */
public suspend fun Library.followSeries(source: String, series: Series, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long> {
    require(source != LOCAL_SOURCE) { "a book on this device cannot be followed" }
    val row = Subscription(
        source, series.id, series.title, url = series.url, avatar = series.poster, addedAtMillis = clock(),
        description = series.description.orEmpty(), tags = tagsText(series.genres), kind = SubscriptionKind.SERIES,
    )
    val created = subscriptions.add(row, groupIds, newGroups)
    val sub = db.subscriptions().get(source, series.id) ?: return created
    rememberSeriesIds(source, series)
    val now = clock()
    val error = try {
        callSource(source) { rt -> storeFeed(seriesFeed(rt, sub, now, series)) }
        null
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        e.errorText()
    }
    db.subscriptions().setRefreshed(source, series.id, now, error)
    return created
}

/**
 * The feed items of a followed series: the first page of its last section (in [Series.sections] order), or none when it has no sections.
 * [known]: the series when the caller has just read it, saving the call. Every item carries an [EntryRef], filled from the section when the source left it out.
 */
internal suspend fun Library.seriesFeed(rt: ExtensionRuntime, sub: Subscription, now: Long, known: Series? = null): List<FeedItem> {
    val series = known ?: rt.series(sub.creatorId, workLanguages(sub.source, sub.creatorId)).also { keepSeriesDetails(sub, it) }
    val section = series.sections.lastOrNull() ?: return emptyList()
    // why: the feed and its notifications only carry what can open; the series page still lists an unavailable chapter (API 1.29.0)
    val page = rt.section(series.id, section.id, languages = workLanguages(sub.source, series.id, series.languages), seriesRating = series.contentRating)
    applyPendingSafely(sub.source, series.id, EntryRef(series.id, series.title, section.id, section.number), page.items)
    return page.items.filter { it.unavailable == null }.map {
        it.withEntry(EntryRef(series.id, series.title, section.id, section.number)).toFeedItem(sub, now).copy(creatorName = series.title)
    }
}

// why: a failure of the import's leftovers must never fail the page that happens to load the chapters
private suspend fun Library.applyPendingSafely(source: String, seriesId: String, ref: EntryRef, items: List<Item>) {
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
    rememberSeriesIds(sub.source, series, sub.creatorId)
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

/**
 * The entry to carry on with, from the last watched entry of the series in history: that one while unfinished, else the one after it
 * ([nextEntry], across pages and sections). Null when nothing of the series was watched, when the last watched was the very last entry,
 * or when the source fails: the page then offers to play the first entry. Emits again when the series' history changes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun Library.seriesContinue(source: String, seriesId: String): Flow<SeriesContinue?> = db.history().observeLastOfSeries(source, seriesId)
    .distinctUntilChanged { a, b -> a?.itemId == b?.itemId && a?.finished == b?.finished }
    .mapLatest { last -> last?.let { continueAfter(it) } }

private suspend fun Library.continueAfter(last: HistoryEntry): SeriesContinue? {
    if (!last.finished) return SeriesContinue(last.toPlayItem(), resume = true)
    val ref = last.entry ?: return null
    val next = try {
        nextEntry(last.source, ref, last.itemId)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        println("(tyba.series) continue after ${last.itemId} failed: ${e.errorText()}")
        null
    }
    return next?.let { SeriesContinue(it.toPlayItem(last.source), resume = true) }
}

/** How far the user is in one section of a series: its entries finished and whether one is part read. */
public data class SectionReads(val finished: Int, val started: Boolean)

/** [SectionReads] of each section of series [seriesId] on [source] that has history, by section id; read from history alone, so no section has to be fetched. */
public fun Library.sectionReads(source: String, seriesId: String): Flow<Map<String, SectionReads>> = db.history().observeOfSeries(source, seriesId).map { rows ->
    rows.mapNotNull { r -> r.entry?.sectionId?.let { it to r } }.groupBy({ it.first }, { it.second })
        // why: an entry read in two languages is one finished entry (ADR 0019)
        .mapValues { (_, l) -> SectionReads(l.filter { it.finished }.distinctBy { it.entry?.number ?: it.itemId }.size, l.any { !it.finished }) }
}

/** Watched and progress of [itemIds] of [source], by item id; an item never played is absent. */
public fun Library.seriesProgress(source: String, itemIds: List<String>): Flow<Map<String, HistoryEntry>> = db.history().observeOf(source, itemIds).map { rows -> rows.associateBy { it.itemId } }

/** Whether [source] lists works by tag (API 1.30.0), so a series' tags can open them. */
public suspend fun Library.browsesTags(source: String): Boolean = callSourceOrNull(source) { it.hasTagged() } ?: false

/** The works [source] lists under tag [tagId], a page at a time (API 1.30.0). */
public suspend fun Library.tagged(source: String, tagId: String, cursor: String? = null): Page<Item> = callSource(source) { it.tagged(tagId, cursor) }
