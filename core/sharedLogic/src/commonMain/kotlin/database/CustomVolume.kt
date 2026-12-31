package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A volume the user made (docs/library.md), keyed by [source], [seriesId] and [id]. */
@Entity(tableName = "custom_volumes", primaryKeys = ["source", "seriesId", "id"])
public data class CustomVolume(
    val source: String,
    val seriesId: String,
    val id: String,
    val title: String,
    val position: Int,
    val fromNumber: Double? = null,
    val toNumber: Double? = null,
    /** Chapters moved here by hand; they win over any range. */
    val itemIds: List<String> = emptyList(),
    val updatedAtMillis: Long = 0,
)

/** The `refId` its cover has in `custom_covers`, under [CustomVolume.source]. */
public val CustomVolume.coverRef: String get() = "$seriesId#volume:$id"

@Dao
public interface CustomVolumeDao {
    /** The volumes of the work that the series is a source of. */
    @Query("SELECT * FROM custom_volumes WHERE source = $HOME_SOURCE AND seriesId = $HOME_SERIES ORDER BY position")
    public fun observeWork(source: String, seriesId: String): Flow<List<CustomVolume>>

    @Query("SELECT * FROM custom_volumes WHERE source = :source AND seriesId = :seriesId ORDER BY position")
    public suspend fun list(source: String, seriesId: String): List<CustomVolume>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM custom_volumes WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<CustomVolume>

    @Query("SELECT * FROM custom_volumes WHERE source = :source AND seriesId IN (:seriesIds)")
    public suspend fun among(source: String, seriesIds: List<String>): List<CustomVolume>

    @Query("SELECT * FROM custom_volumes")
    public suspend fun listAll(): List<CustomVolume>

    @Upsert public suspend fun upsert(volume: CustomVolume)

    @Upsert public suspend fun upsertAll(volumes: List<CustomVolume>)

    @Query("DELETE FROM custom_volumes WHERE source = :source AND seriesId = :seriesId AND id = :id")
    public suspend fun delete(source: String, seriesId: String, id: String)

    @Query("DELETE FROM custom_volumes WHERE source = :source AND seriesId = :seriesId")
    public suspend fun deleteSeries(source: String, seriesId: String)

    @Query("DELETE FROM custom_volumes")
    public suspend fun deleteAll()
}
