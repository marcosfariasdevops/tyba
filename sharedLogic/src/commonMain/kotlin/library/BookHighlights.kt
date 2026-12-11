package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import java.util.UUID

/** A saved passage anchored to the document belonging to [source] and [itemId]. [endOffset] is exclusive. */
@Serializable
@Entity(tableName = "book_highlights", indices = [Index("source", "itemId", "startOffset", "id")])
public data class BookHighlight(
    @PrimaryKey val id: String,
    val source: String,
    val itemId: String,
    val startOffset: Int,
    val endOffset: Int,
    val quote: String,
    val color: BookHighlightColor,
    val note: String? = null,
)

/** The names are stored in the database and in backups. */
@Serializable
public enum class BookHighlightColor { YELLOW, GREEN, BLUE, PINK }

@Dao
public interface BookHighlightDao {
    @Insert public suspend fun insert(row: BookHighlight)

    @Insert public suspend fun insertAll(rows: List<BookHighlight>)

    @Query("UPDATE book_highlights SET color = :color WHERE id = :id")
    public suspend fun setColor(id: String, color: BookHighlightColor)

    @Query("UPDATE book_highlights SET note = :note WHERE id = :id")
    public suspend fun setNote(id: String, note: String?)

    @Query("DELETE FROM book_highlights WHERE id = :id")
    public suspend fun delete(id: String)

    @Query("DELETE FROM book_highlights")
    public suspend fun deleteAll()

    @Query("SELECT * FROM book_highlights")
    public suspend fun list(): List<BookHighlight>

    @Query("SELECT * FROM book_highlights WHERE source = :source AND itemId = :itemId ORDER BY startOffset, id")
    public fun observeFor(source: String, itemId: String): Flow<List<BookHighlight>>
}

/** Watches the highlights of the item's document in reading order. */
public fun Library.bookHighlightsOf(item: PlayItem): Flow<List<BookHighlight>> = db.bookHighlights().observeFor(item.source, item.itemId)

/** Stores the passage at the given document offsets and returns its stable id. */
public suspend fun Library.addBookHighlight(
    item: PlayItem,
    startOffset: Int,
    endOffset: Int,
    quote: String,
    color: BookHighlightColor,
): String {
    val id = UUID.randomUUID().toString()
    db.bookHighlights().insert(BookHighlight(id, item.source, item.itemId, startOffset, endOffset, quote, color))
    return id
}

public suspend fun Library.setBookHighlightColor(id: String, color: BookHighlightColor): Unit = db.bookHighlights().setColor(id, color)

/** Saves a margin note. Blank text removes the note while keeping its highlight. */
public suspend fun Library.setBookHighlightNote(id: String, note: String?): Unit =
    db.bookHighlights().setNote(id, note?.trim()?.takeIf { it.isNotEmpty() })

public suspend fun Library.deleteBookHighlight(id: String): Unit = db.bookHighlights().delete(id)
