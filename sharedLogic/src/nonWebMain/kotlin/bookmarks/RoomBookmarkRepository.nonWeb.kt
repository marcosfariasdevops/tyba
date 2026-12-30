package io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookmarkDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlin.uuid.Uuid

/** [BookmarkRepository] over the Room bookmark and book highlight tables. */
internal class RoomBookmarkRepository(
    private val bookmarks: BookmarkDao,
    private val highlights: BookHighlightDao,
    private val gatekeeper: ContentGatekeeper,
    /** [Clock]. */
    private val clock: () -> Long,
) : BookmarkRepository {

    override suspend fun add(item: PlayItem, positionMillis: Long, note: String?): Long = bookmarks.insert(
        Bookmark(
            source = item.source, itemId = item.itemId, type = item.type, title = item.title, url = item.url,
            creatorId = item.creatorId, creatorName = item.creatorName, thumbnail = item.thumbnail, durationSeconds = item.durationSeconds,
            positionMillis = positionMillis.coerceAtLeast(0), note = cleanNote(note), createdAtMillis = clock(),
            entry = item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating,
        ),
    )

    override suspend fun toggleChapter(item: PlayItem, pageIndex: Int): Boolean {
        val existing = bookmarks.observeFor(item.source, item.itemId).first().filter { it.positionMillis == pageIndex.toLong() }
        if (existing.isNotEmpty()) {
            existing.forEach { bookmarks.delete(it.id) }
            return false
        }
        return add(item, pageIndex.toLong()) >= 0
    }

    override suspend fun toggleBook(item: PlayItem, offset: Int, length: Int): Boolean {
        val page = offset.toLong() until offset.toLong() + BOOK_BOOKMARK_SPAN
        val existing = bookmarks.observeFor(item.source, item.itemId).first().filter { it.positionMillis in page }
        if (existing.isNotEmpty()) {
            existing.forEach { bookmarks.delete(it.id) }
            return false
        }
        return add(item.copy(durationSeconds = length.toLong()), offset.toLong()) >= 0
    }

    override suspend fun setNote(id: Long, note: String?): Unit = bookmarks.setNote(id, cleanNote(note))

    override suspend fun delete(id: Long): Unit = bookmarks.delete(id)

    override fun of(item: PlayItem): Flow<List<Bookmark>> = bookmarks.observeFor(item.source, item.itemId)

    override fun all(): Flow<List<Bookmark>> = gatekeeper.gated(bookmarks.observeAll())

    override fun highlightsOf(item: PlayItem): Flow<List<BookHighlight>> = highlights.observeFor(item.source, item.itemId)

    override suspend fun addHighlight(item: PlayItem, startOffset: Int, endOffset: Int, quote: String, color: BookHighlightColor): String {
        val id = Uuid.random().toString()
        highlights.insert(BookHighlight(id, item.source, item.itemId, startOffset, endOffset, quote, color))
        return id
    }

    override suspend fun setHighlightColor(id: String, color: BookHighlightColor): Unit = highlights.setColor(id, color)

    override suspend fun setHighlightNote(id: String, note: String?): Unit = highlights.setNote(id, note?.trim()?.takeIf { it.isNotEmpty() })

    override suspend fun deleteHighlight(id: String): Unit = highlights.delete(id)
}
