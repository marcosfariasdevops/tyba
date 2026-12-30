package io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.Flow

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
