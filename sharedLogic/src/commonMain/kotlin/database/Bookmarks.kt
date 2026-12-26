package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import kotlinx.coroutines.flow.Flow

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

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM bookmarks WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<Bookmark>

    @Query("SELECT * FROM bookmarks WHERE source = :source AND itemId IN (:itemIds)")
    public suspend fun among(source: String, itemIds: List<String>): List<Bookmark>

    @Query("SELECT * FROM bookmarks")
    public suspend fun list(): List<Bookmark>

    @Query("SELECT * FROM bookmarks WHERE source = :source AND itemId = :itemId ORDER BY positionMillis, id")
    public fun observeFor(source: String, itemId: String): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAtMillis DESC, id DESC")
    public fun observeAll(): Flow<List<Bookmark>>
}
