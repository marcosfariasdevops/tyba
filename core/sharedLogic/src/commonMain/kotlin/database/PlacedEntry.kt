package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Where the user put the entry [itemId] of the series [seriesId] in its work (ADR 0030), over the [section] and [number] its source says; a null
 * [number] keeps the entry apart from every other.
 */
@Entity(tableName = "entry_places", primaryKeys = ["source", "itemId"])
public data class PlacedEntry(
    val source: String,
    val itemId: String,
    val seriesId: String,
    val section: Int?,
    val number: Double?,
    val updatedAtMillis: Long,
)

@Dao
public interface EntryPlaceDao {
    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM entry_places WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<PlacedEntry>

    @Query("SELECT * FROM entry_places WHERE source = :source AND itemId IN (:itemIds)")
    public suspend fun among(source: String, itemIds: List<String>): List<PlacedEntry>

    /** The entries placed by hand of every source of the home's work. */
    @Query("SELECT p.* FROM work_sources w JOIN entry_places p ON p.source = w.source AND p.seriesId = w.seriesId WHERE w.homeSource = :homeSource AND w.homeSeriesId = :homeSeriesId")
    public suspend fun ofWork(homeSource: String, homeSeriesId: String): List<PlacedEntry>

    @Query("SELECT * FROM entry_places")
    public suspend fun listAll(): List<PlacedEntry>

    /** [listAll], observed. */
    @Query("SELECT * FROM entry_places")
    public fun observeAll(): Flow<List<PlacedEntry>>

    @Upsert public suspend fun upsertAll(rows: List<PlacedEntry>)

    @Query("DELETE FROM entry_places WHERE source = :source AND itemId = :itemId")
    public suspend fun delete(source: String, itemId: String)

    @Query("DELETE FROM entry_places")
    public suspend fun deleteAll()
}
