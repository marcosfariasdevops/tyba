package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.core.extension.callSource
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

/**
 * A series page's header (ADR 0066). [followed]: a SERIES subscription exists for it. [error]: series() failed and [series] is the
 * cached copy or, failing that, what the subscription knows (no sections).
 */
public data class SeriesInfo(val source: String, val series: Series, val followed: Boolean, val error: String? = null)

private fun Subscription.toSeries() = Series(creatorId, name, url.orEmpty(), poster = avatar)

/** The series' header, from the cache while fresh (ADR 0062), else from the source and stored. A failed call never throws: see [SeriesInfo.error]. */
public suspend fun Library.seriesInfo(source: String, seriesId: String): SeriesInfo {
    val sub = db.subscriptions().get(source, seriesId)?.takeIf { it.kind == SubscriptionKind.SERIES }
    val entry = CacheEntry.series(source, seriesId)
    val cached = read(entry)
    if (cached?.fresh == true) return SeriesInfo(source, cached.value, sub != null)
    return try {
        val s = callSource(source) { it.series(seriesId) }
        write(entry, s)
        SeriesInfo(source, s, sub != null)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SeriesInfo(source, cached?.value ?: sub?.toSeries() ?: Series(seriesId, seriesId, ""), sub != null, e.errorText())
    }
}

/** The cached first page of a section's entries, or null. */
public suspend fun Library.cachedSectionEntries(source: String, seriesId: String, sectionId: String): Page<Item>? =
    read(CacheEntry.section(source, seriesId, sectionId))?.value

/** One page of a section's entries in order; with [cursor] null the result replaces the cached first page. */
public suspend fun Library.sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String? = null): Page<Item> {
    val page = callSource(source) { it.section(seriesId, sectionId, cursor) }
    if (cursor == null) write(CacheEntry.section(source, seriesId, sectionId), page)
    return page
}

/** Follows [series] as a SERIES subscription, ticks [groupIds] and [newGroups] like subscribe does, and stores its latest section's first page in the feed at once. Returns the created group ids. */
public suspend fun Library.followSeries(source: String, series: Series, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long> {
    val row = Subscription(
        source, series.id, series.title, url = series.url, avatar = series.poster, addedAtMillis = clock(),
        description = series.description.orEmpty(), tags = tagsText(series.genres), kind = SubscriptionKind.SERIES,
    )
    val created = subscriptions.add(row, groupIds, newGroups)
    val sub = db.subscriptions().get(source, series.id) ?: return created
    val now = clock()
    val error = try {
        callSource(source) { rt -> storeFeed(seriesFeed(rt, sub, now, series)) }
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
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
    val series = known ?: rt.series(sub.creatorId).also { keepSeriesDetails(sub, it) }
    val section = series.sections.lastOrNull() ?: return emptyList()
    return rt.section(series.id, section.id).items.map {
        val ref = it.entry ?: EntryRef(series.id, series.title, section.id, section.number)
        it.copy(entry = ref).toFeedItem(sub, now).copy(creatorName = series.title)
    }
}

/** Stores what a refresh read of a followed series: its title, poster, link, description and genres on the subscription, and the series in the cache. A blank field keeps the old value. */
private suspend fun Library.keepSeriesDetails(sub: Subscription, series: Series) {
    write(CacheEntry.series(sub.source, sub.creatorId), series)
    val next = sub.copy(
        name = series.title.ifBlank { sub.name },
        avatar = series.poster?.takeIf { it.isNotBlank() } ?: sub.avatar,
        url = series.url.ifBlank { null } ?: sub.url,
        description = series.description?.takeIf { it.isNotBlank() } ?: sub.description,
        tags = if (series.genres.isEmpty()) sub.tags else tagsText(series.genres),
    )
    if (next != sub) db.subscriptions().setSeriesDetails(sub.source, sub.creatorId, next.name, next.avatar, next.url, next.description, next.tags)
}

/** What a series page's Continue plays (ADR 0066): [item], and [resume] when it carries on from history rather than starting the series. */
public data class SeriesContinue(val item: PlayItem, val resume: Boolean)

/**
 * The entry to carry on with, from the last watched entry of the series in history: that one while unfinished, else the one after it
 * ([nextEntry], across pages and sections). Null when nothing of the series was watched, when the last watched was the very last entry,
 * or when the source fails: the page then offers to play the first entry. Emits again when the series' history changes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun Library.seriesContinue(source: String, seriesId: String): Flow<SeriesContinue?> =
    db.history().observeLastOfSeries(source, seriesId)
        .distinctUntilChanged { a, b -> a?.itemId == b?.itemId && a?.finished == b?.finished }
        .mapLatest { last -> last?.let { continueAfter(it) } }

private suspend fun Library.continueAfter(last: HistoryEntry): SeriesContinue? {
    if (!last.finished) return SeriesContinue(last.toPlayItem(), resume = true)
    val ref = last.entry ?: return null
    val next = try {
        nextEntry(last.source, ref, last.itemId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        println("(tyba.series) continue after ${last.itemId} failed: ${e.errorText()}")
        null
    }
    return next?.let { SeriesContinue(it.toPlayItem(last.source), resume = true) }
}

/** Watched and progress of [itemIds] of [source], by item id; an item never played is absent. */
public fun Library.seriesProgress(source: String, itemIds: List<String>): Flow<Map<String, HistoryEntry>> =
    db.history().observeOf(source, itemIds).map { rows -> rows.associateBy { it.itemId } }

// why: a section is a few dozen entries; a source that never ends its pages must not hold the player
private const val NEXT_ENTRY_MAX_PAGES = 5

/**
 * The entry after [currentId] in the section [ref] names, else the first entry of the next section in [Series.sections] order
 * (an empty section is skipped); null at the very end, when [ref] has no section or [currentId] is not in its first pages. Source errors propagate.
 */
public suspend fun Library.nextEntry(source: String, ref: EntryRef, currentId: String): Item? {
    val sectionId = ref.sectionId ?: return null
    var found = false
    var cursor: String? = null
    var pages = 0
    do {
        val page = sectionEntries(source, ref.seriesId, sectionId, cursor)
        for (item in page.items) {
            if (found) return item.copy(entry = item.entry ?: ref)
            if (item.id == currentId) found = true
        }
        cursor = page.nextCursor
    } while (cursor != null && ++pages < NEXT_ENTRY_MAX_PAGES)
    // why: the current entry ended the last page read, so the next one is first on the page after it, not in the next section
    if (found && cursor != null) return sectionEntries(source, ref.seriesId, sectionId, cursor).items.firstOrNull()?.let { it.copy(entry = it.entry ?: ref) }
    return nextSectionFirst(source, ref, sectionId, found)
}

private suspend fun Library.nextSectionFirst(source: String, ref: EntryRef, sectionId: String, found: Boolean): Item? {
    if (!found) return null
    val sections = seriesInfo(source, ref.seriesId).series.sections
    val at = sections.indexOfFirst { it.id == sectionId }
    if (at < 0) return null
    for (next in sections.drop(at + 1)) {
        sectionEntries(source, ref.seriesId, next.id).items.firstOrNull()?.let { return it.copy(entry = it.entry ?: ref.copy(sectionId = next.id, section = next.number, number = null)) }
    }
    return null
}

/**
 * The entry before [currentId] in the section [ref] names, else the last entry of the section before it in [Series.sections] order
 * (an empty section is skipped, a section is read up to its first few pages); null at the very start, when [ref] has no section or
 * [currentId] is not in its first pages. Source errors propagate.
 */
public suspend fun Library.previousEntry(source: String, ref: EntryRef, currentId: String): Item? {
    val sectionId = ref.sectionId ?: return null
    val entries = sectionList(source, ref.seriesId, sectionId)
    val at = entries.indexOfFirst { it.id == currentId }
    if (at < 0) return null
    if (at > 0) return entries[at - 1].let { it.copy(entry = it.entry ?: ref) }
    val sections = seriesInfo(source, ref.seriesId).series.sections
    val here = sections.indexOfFirst { it.id == sectionId }
    if (here < 0) return null
    for (prev in sections.take(here).asReversed()) {
        sectionList(source, ref.seriesId, prev.id).lastOrNull()?.let { return it.copy(entry = it.entry ?: ref.copy(sectionId = prev.id, section = prev.number, number = null)) }
    }
    return null
}

private suspend fun Library.sectionList(source: String, seriesId: String, sectionId: String): List<Item> {
    val all = mutableListOf<Item>()
    var cursor: String? = null
    var pages = 0
    do {
        val page = sectionEntries(source, seriesId, sectionId, cursor)
        all += page.items
        cursor = page.nextCursor
    } while (cursor != null && ++pages < NEXT_ENTRY_MAX_PAGES)
    return all
}
