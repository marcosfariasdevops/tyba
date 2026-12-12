package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** A saved spot inside an item. The item's display fields travel with it, so the Library lists it without the feed. */
@Entity(tableName = "bookmarks", indices = [Index("source", "itemId", "positionMillis"), Index("createdAtMillis")])
public data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = newRowId(),
    override val source: String,
    override val itemId: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val creatorId: String? = null,
    override val creatorName: String? = null,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    val positionMillis: Long,
    val note: String? = null,
    val createdAtMillis: Long,
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    /** The item's age rating when the source gave one (docs/library.md); the lists apply the limit and SFW mode to it. */
    override val contentRating: ContentRating? = null,
) : ItemRow

@Dao
public interface BookmarkDao {
    @Insert public suspend fun insert(row: Bookmark): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(rows: List<Bookmark>)

    @Query("UPDATE bookmarks SET note = :note WHERE id = :id")
    public suspend fun setNote(id: Long, note: String?)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    public suspend fun delete(id: Long)

    @Query("DELETE FROM bookmarks")
    public suspend fun deleteAll()

    @Query("SELECT * FROM bookmarks")
    public suspend fun list(): List<Bookmark>

    @Query("SELECT * FROM bookmarks WHERE source = :source AND itemId = :itemId ORDER BY positionMillis, id")
    public fun observeFor(source: String, itemId: String): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAtMillis DESC, id DESC")
    public fun observeAll(): Flow<List<Bookmark>>
}

/** Longest note kept; a longer one is cut. */
public const val BOOKMARK_NOTE_MAX: Int = 200

internal fun cleanNote(note: String?): String? = note?.trim()?.take(BOOKMARK_NOTE_MAX)?.takeIf { it.isNotEmpty() }

/**
 * Saves the spot [positionMillis] of [item]; a blank [note] is stored as none. Several bookmarks may share a position. A comic chapter
 * holds its page index there, as its history row does ([HistoryEntry.pageIndex]); a book holds a text offset (docs/reader.md).
 */
public suspend fun Library.addBookmark(item: PlayItem, positionMillis: Long, note: String? = null): Long = db.bookmarks().insert(
    Bookmark(
        source = item.source, itemId = item.itemId, type = item.type, title = item.title, url = item.url,
        creatorId = item.creatorId, creatorName = item.creatorName, thumbnail = item.thumbnail, durationSeconds = item.durationSeconds,
        positionMillis = positionMillis.coerceAtLeast(0), note = cleanNote(note), createdAtMillis = clock(),
        entry = item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating,
    ),
)

/** Bookmarks [item] at page [pageIndex] when that page has none, else drops the ones on it and keeps the chapter's others; true when one was added (the bookmark of the comic reader, docs/reader.md). */
public suspend fun Library.toggleChapterBookmark(item: PlayItem, pageIndex: Int): Boolean {
    val existing = db.bookmarks().observeFor(item.source, item.itemId).first().filter { it.positionMillis == pageIndex.toLong() }
    if (existing.isNotEmpty()) {
        existing.forEach { db.bookmarks().delete(it.id) }
        return false
    }
    return addBookmark(item, pageIndex.toLong()) >= 0
}

public suspend fun Library.setBookmarkNote(id: Long, note: String?): Unit = db.bookmarks().setNote(id, cleanNote(note))

public suspend fun Library.deleteBookmark(id: Long): Unit = db.bookmarks().delete(id)

/** The bookmarks of one item by position. */
public fun Library.bookmarksOf(item: PlayItem): Flow<List<Bookmark>> = db.bookmarks().observeFor(item.source, item.itemId)

/** Every bookmark, newest first. */
public fun Library.bookmarks(): Flow<List<Bookmark>> = gated(db.bookmarks().observeAll())

/** The bookmarks of one item; [bookmarks] holds at least one, by position. */
public data class BookmarkGroup(val item: PlayItem, val bookmarks: List<Bookmark>)

/** Groups [all] by item: the item with the newest bookmark first, each item's bookmarks by position. The item shown is the one of its newest bookmark. */
public fun groupBookmarks(all: List<Bookmark>): List<BookmarkGroup> = all.groupBy { it.source to it.itemId }.values
    .map { rows -> rows.sortedWith(compareByDescending<Bookmark> { it.createdAtMillis }.thenByDescending { it.id }) }
    .sortedWith(compareByDescending<List<Bookmark>> { it.first().createdAtMillis }.thenByDescending { it.first().id })
    .map { rows -> BookmarkGroup(rows.first().toPlayItem().forList(), rows.sortedWith(compareBy<Bookmark> { it.positionMillis }.thenBy { it.id })) }

/** The bookmarks of one channel: its source and creator id (the name stands in when an item had no id), its items as [groupBookmarks] orders them. */
public data class BookmarkChannel(val source: String, val creatorId: String?, val name: String?, val items: List<BookmarkGroup>) {
    val count: Int get() = items.sumOf { it.bookmarks.size }

    /** Names this channel among the others, for navigation state. */
    val key: String get() = listOf(source, creatorId.orEmpty(), if (creatorId == null) name.orEmpty() else "").joinToString("\n")
}

/** Groups [all] by the channel stored with each bookmark: the channel with the newest bookmark first; its name is the one of that bookmark. */
public fun groupBookmarksByChannel(all: List<Bookmark>): List<BookmarkChannel> = groupBookmarks(all).groupBy { g -> Triple(g.item.source, g.item.creatorId, if (g.item.creatorId == null) g.item.creatorName else null) }.values
    .map { items -> items.first().item.let { BookmarkChannel(it.source, it.creatorId, it.creatorName, items) } }

/**
 * How long the item's bookmark timeline runs: its duration, or a tenth past its last bookmark when the duration is unknown (live) or shorter.
 * A comic chapter's bookmarks hold page indexes, so its timeline runs to the last bookmarked page (at least 1).
 */
public val BookmarkGroup.spanMillis: Long
    get() {
        val last = bookmarks.maxOf { it.positionMillis }
        if (item.type.opensIn == OpensIn.BOOK) return maxOf(last, bookmarks.maxOf { it.durationSeconds ?: 0L }, 1L)
        if (item.type.readable) return maxOf(last, 1L)
        val duration = (item.durationSeconds ?: 0L) * 1000
        return if (duration > 0 && duration >= last) duration else maxOf(last + last / 10, 60_000L)
    }
