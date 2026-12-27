package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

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

    /** Adds the [rows] whose ID is new; a stored one stays as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertAll(rows: List<BookHighlight>)

    @Query("UPDATE book_highlights SET color = :color WHERE id = :id")
    public suspend fun setColor(id: String, color: BookHighlightColor)

    @Query("UPDATE book_highlights SET note = :note WHERE id = :id")
    public suspend fun setNote(id: String, note: String?)

    @Query("DELETE FROM book_highlights WHERE id = :id")
    public suspend fun delete(id: String)

    @Query("DELETE FROM book_highlights")
    public suspend fun deleteAll()

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM book_highlights WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<BookHighlight>

    @Query("SELECT * FROM book_highlights")
    public suspend fun list(): List<BookHighlight>

    @Query("SELECT * FROM book_highlights WHERE source = :source AND itemId = :itemId ORDER BY startOffset, id")
    public fun observeFor(source: String, itemId: String): Flow<List<BookHighlight>>
}
