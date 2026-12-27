package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** How a work groups its chapters or episodes, set on its page (ADR 0019); no row means the global per-group setting. */
@Entity(tableName = "series_grouping", primaryKeys = ["source", "seriesId"])
public data class SeriesGrouping(
    val source: String,
    val seriesId: String,
    /** Chapters or episodes per block, in [io.gitlab.marcosfariasdev.tyba.sharedlogic.series.GroupSizeRange]. */
    val blockSize: Int,
    /** The blocks replace the volumes or seasons the source sends (own volumes still win). */
    val overSource: Boolean = false,
    val updatedAtMillis: Long = 0,
)

@Dao
public interface SeriesGroupingDao {
    /** The grouping of the work that the series is a source of. */
    @Query("SELECT * FROM series_grouping WHERE source = $HOME_SOURCE AND seriesId = $HOME_SERIES")
    public fun observeWork(source: String, seriesId: String): Flow<SeriesGrouping?>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM series_grouping WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<SeriesGrouping>

    @Query("SELECT * FROM series_grouping WHERE source = :source AND seriesId IN (:seriesIds)")
    public suspend fun among(source: String, seriesIds: List<String>): List<SeriesGrouping>

    @Query("SELECT * FROM series_grouping")
    public suspend fun listAll(): List<SeriesGrouping>

    @Upsert public suspend fun upsert(grouping: SeriesGrouping)

    @Upsert public suspend fun upsertAll(groupings: List<SeriesGrouping>)

    @Query("DELETE FROM series_grouping WHERE source = :source AND seriesId = :seriesId")
    public suspend fun delete(source: String, seriesId: String)

    @Query("DELETE FROM series_grouping")
    public suspend fun deleteAll()
}
