package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.matchPending
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookContentsEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagsText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.toFeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.recordsHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.consumeInbox
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.paged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.rememberSeriesIds

/**
 * A series page's header (ADR 0019). [followed]: a SERIES subscription exists for it. [error]: series() failed and [series] is the
 * cached copy or, failing that, what the subscription knows (no sections).
 */
public data class SeriesInfo(
    val source: String,
    val series: Series,
    val followed: Boolean,
    val error: String? = null,
    /** Typed cause of [error] while in memory; cleared on success and retry. */
    val errorCause: Throwable? = null,
    /** A local book's table of contents; empty for any other series, and for a book without one. */
    val contents: List<BookContentsEntry> = emptyList(),
)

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
 * The feed read of a followed series and the imported progress its entries settle (docs/library.md, docs/backup.md). The feed refresh and
 * [SeriesRepository] share it, so it is an internal collaborator, built by Koin in `repositoryModule`, rather than a repository member.
 */
internal class SeriesFeed(
    private val db: TybaDatabase,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    private val sourceCalls: SourceCalls,
    private val languages: WorkLanguages,
    private val thisDevice: ThisDevice,
    private val copies: Copies,
    private val tracking: TrackingRepository,
) {
    /**
     * The feed items of a followed series: the first page of its last section (in [Series.sections] order), or none when it has no sections.
     * [known]: the series when the caller has just read it, saving the call. Every item carries an [EntryRef], filled from the section when the source left it out.
     */
    suspend fun items(rt: ExtensionRuntime, sub: Subscription, now: Long, known: Series? = null): List<FeedItem> {
        val series = known ?: rt.series(sub.creatorId, languages.of(sub.source, sub.creatorId)).also { keepSeriesDetails(sub, it) }
        val section = series.sections.lastOrNull() ?: return emptyList()
        // why: the feed and its notifications only carry what can open; the series page still lists an unavailable chapter (API 1.29.0)
        val page = rt.section(series.id, section.id, languages = languages.of(sub.source, series.id, series.languages), seriesRating = series.contentRating)
        applyPendingSafely(sub.source, series.id, EntryRef(series.id, series.title, section.id, section.number), page.items)
        return page.items.filter { it.unavailable == null }.map {
            it.withEntry(EntryRef(series.id, series.title, section.id, section.number)).toFeedItem(sub, now).copy(creatorName = series.title)
        }
    }

    // why: a failure of the import's leftovers must never fail the page that happens to load the chapters
    suspend fun applyPendingSafely(source: String, seriesId: String, ref: EntryRef, items: List<Item>) {
        runCatchingExceptions {
            applyPendingProgress(source, seriesId, ref, items)
        }.onFailure { e ->
            println("(tyba.import) applying pending progress of $seriesId failed: ${e.errorText()}")
        }
    }

    /** Stores what a refresh read of a followed series: its title, poster, link, description and genres on the subscription, and the series in the cache. A blank field keeps the old value. */
    private suspend fun keepSeriesDetails(sub: Subscription, series: Series) {
        sourceCalls.write(CacheEntry.series(sub.source, sub.creatorId), series)
        rememberSeriesIds(db, clock, sub.source, series, sub.creatorId)
        val next = sub.copy(
            name = series.title.ifBlank { sub.name },
            avatar = series.poster?.takeIf { it.isNotBlank() } ?: sub.avatar,
            url = series.url.ifBlank { null } ?: sub.url,
            description = series.description?.takeIf { it.isNotBlank() } ?: sub.description,
            tags = if (series.genres.isEmpty()) sub.tags else tagsText(series.genres),
        )
        if (next != sub) db.subscriptions().setSeriesDetails(sub.source, sub.creatorId, next.name, next.avatar, next.url, next.description, next.tags)
    }

    /**
     * Turns the pending marks of a work that [items] name into history (docs/backup.md) and drops them. A chapter already finished stays as it is, and
     * a part read one keeps its own page.
     */
    private suspend fun applyPendingProgress(source: String, seriesId: String, ref: EntryRef, items: List<Item>) {
        if (!db.pendingProgress().hasAny(source, seriesId)) return
        val sections = sourceCalls.read(CacheEntry.series(source, seriesId))?.value?.sections.orEmpty()
        val number = ref.section ?: sections.firstOrNull { it.id == ref.sectionId }?.number
        val placed = items.associateBy { item -> item.entry?.let { e -> if (e.section == null) item.copy(entry = e.copy(section = number)) else item } ?: item }
        val matches = matchPending(db.pendingProgress().forWork(source, seriesId), placed.keys.toList(), seasons = sections.size > 1).map { (p, item) -> p to placed.getValue(item) }
        if (matches.isEmpty()) return
        val (deviceId, deviceName) = thisDevice.idAndName()
        val written = mutableListOf<HistoryEntry>()
        // why: applying ignores recordsHistory(source), as markWatched does: the user asked for these marks
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                for ((p, item) in matches) {
                    val row = db.history().get(source, item.id)
                    val comic = item.type.paged
                    val base = row ?: HistoryEntry(
                        source, item.id, item.type, item.title, item.url, item.creator?.id, item.creator?.name, item.thumbnail,
                        lastWatchedAtMillis = p.addedAtMillis, entry = item.entry ?: ref, thumbnails = item.thumbnails, contentRating = item.contentRating, kind = item.kind,
                    )
                    val next = when {
                        p.finished && row?.finished != true -> {
                            // why: a comic's duration column is its page count (docs/reader.md), never a length in seconds, and its position is the last page
                            val duration = base.durationMillis ?: if (comic) null else item.durationSeconds?.let { it * 1000 }
                            val position = if (comic) (duration?.minus(1) ?: 0).coerceAtLeast(0) else duration ?: 0
                            base.copy(positionMillis = position, durationMillis = duration, finished = true, lastWatchedAtMillis = p.addedAtMillis, deviceId = deviceId, deviceName = deviceName)
                        }

                        !p.finished && p.page > 0 && row == null ->
                            base.copy(positionMillis = p.page.toLong(), durationMillis = null, finished = false, deviceId = deviceId, deviceName = deviceName)

                        else -> null
                    }
                    if (next != null) {
                        db.history().upsert(next)
                        consumeInbox(db, next.source, next.itemId, item.entry ?: next.entry ?: ref, next.lastWatchedAtMillis)
                        written += next
                    }
                }
                db.pendingProgress().delete(matches.map { it.first })
            }
        }
        written.forEach { copies.shareWithCopies(it) }
        // why: no trackAfterHistory: applying an import must not move the status (docs/backup.md)
        tracking.recountTracked(source, seriesId)
    }
}

/**
 * What a series page's Continue shows (ADR 0019): [item], and [resume] when it carries on from history rather than starting the series. Not [known], [item] is the entry
 * finished last, as what follows it is more pages away than a lookup nobody asked for reads: a press looks for it with [SeriesRepository.entryToContinue].
 */
public data class SeriesContinue(val item: PlayItem, val resume: Boolean, val known: Boolean = true)

/** How far the user is in one section of a series: its entries finished and whether one is part read. */
public data class SectionReads(val finished: Int, val started: Boolean)
