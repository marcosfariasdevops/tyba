package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlin.uuid.Uuid

/**
 * Bookmarks and book highlights (docs/library.md, docs/reader.md): the bookmark rows, saved spots inside an item, and the highlight rows,
 * passages saved in a book's text with their colour and margin note.
 */
public interface BookmarkRepository {
    /**
     * Saves the spot [positionMillis] of [item]; a blank [note] is stored as none. Several bookmarks may share a position. A comic chapter
     * holds its page index there, as its history row does ([HistoryEntry.pageIndex]); a book holds a text offset (docs/reader.md).
     */
    public suspend fun add(item: PlayItem, positionMillis: Long, note: String? = null): Long

    /** Bookmarks [item] at page [pageIndex] when that page has none, else drops the ones on it and keeps the chapter's others; true when one was added (the bookmark of the comic reader, docs/reader.md). */
    public suspend fun toggleChapter(item: PlayItem, pageIndex: Int): Boolean

    /**
     * Bookmarks the book [item] at text [offset] when the page shown (from [offset] for [BOOK_BOOKMARK_SPAN] characters) has none, else drops the ones on it
     * and keeps the others; true when one was added. The bookmark keeps the book's [length] where a video keeps its duration, so the Library can show a percent.
     */
    public suspend fun toggleBook(item: PlayItem, offset: Int, length: Int): Boolean

    public suspend fun setNote(id: Long, note: String?)

    public suspend fun delete(id: Long)

    /** The bookmarks of one item by position. */
    public fun of(item: PlayItem): Flow<List<Bookmark>>

    /** Every bookmark, newest first. */
    public fun all(): Flow<List<Bookmark>>

    /** Watches the highlights of the item's document in reading order. */
    public fun highlightsOf(item: PlayItem): Flow<List<BookHighlight>>

    /** Stores the passage at the given document offsets and returns its stable id. */
    public suspend fun addHighlight(item: PlayItem, startOffset: Int, endOffset: Int, quote: String, color: BookHighlightColor): String

    public suspend fun setHighlightColor(id: String, color: BookHighlightColor)

    /** Saves a margin note. Blank text removes the note while keeping its highlight. */
    public suspend fun setHighlightNote(id: String, note: String?)

    public suspend fun deleteHighlight(id: String)
}

/** [BookmarkRepository] over the Room bookmark and book highlight tables of [library]. */
// why: takes Library for its clock and the content gate, which are not bookmark rows
internal class RoomBookmarkRepository(private val library: Library) : BookmarkRepository {
    private val db get() = library.db

    override suspend fun add(item: PlayItem, positionMillis: Long, note: String?): Long = db.bookmarks().insert(
        Bookmark(
            source = item.source, itemId = item.itemId, type = item.type, title = item.title, url = item.url,
            creatorId = item.creatorId, creatorName = item.creatorName, thumbnail = item.thumbnail, durationSeconds = item.durationSeconds,
            positionMillis = positionMillis.coerceAtLeast(0), note = cleanNote(note), createdAtMillis = library.clock(),
            entry = item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating,
        ),
    )

    override suspend fun toggleChapter(item: PlayItem, pageIndex: Int): Boolean {
        val existing = db.bookmarks().observeFor(item.source, item.itemId).first().filter { it.positionMillis == pageIndex.toLong() }
        if (existing.isNotEmpty()) {
            existing.forEach { db.bookmarks().delete(it.id) }
            return false
        }
        return add(item, pageIndex.toLong()) >= 0
    }

    override suspend fun toggleBook(item: PlayItem, offset: Int, length: Int): Boolean {
        val page = offset.toLong() until offset.toLong() + BOOK_BOOKMARK_SPAN
        val existing = db.bookmarks().observeFor(item.source, item.itemId).first().filter { it.positionMillis in page }
        if (existing.isNotEmpty()) {
            existing.forEach { db.bookmarks().delete(it.id) }
            return false
        }
        return add(item.copy(durationSeconds = length.toLong()), offset.toLong()) >= 0
    }

    override suspend fun setNote(id: Long, note: String?): Unit = db.bookmarks().setNote(id, cleanNote(note))

    override suspend fun delete(id: Long): Unit = db.bookmarks().delete(id)

    override fun of(item: PlayItem): Flow<List<Bookmark>> = db.bookmarks().observeFor(item.source, item.itemId)

    override fun all(): Flow<List<Bookmark>> = library.gatekeeper.gated(db.bookmarks().observeAll())

    override fun highlightsOf(item: PlayItem): Flow<List<BookHighlight>> = db.bookHighlights().observeFor(item.source, item.itemId)

    override suspend fun addHighlight(item: PlayItem, startOffset: Int, endOffset: Int, quote: String, color: BookHighlightColor): String {
        val id = Uuid.random().toString()
        db.bookHighlights().insert(BookHighlight(id, item.source, item.itemId, startOffset, endOffset, quote, color))
        return id
    }

    override suspend fun setHighlightColor(id: String, color: BookHighlightColor): Unit = db.bookHighlights().setColor(id, color)

    override suspend fun setHighlightNote(id: String, note: String?): Unit = db.bookHighlights().setNote(id, note?.trim()?.takeIf { it.isNotEmpty() })

    override suspend fun deleteHighlight(id: String): Unit = db.bookHighlights().delete(id)
}
