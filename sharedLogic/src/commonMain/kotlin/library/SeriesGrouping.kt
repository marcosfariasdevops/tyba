package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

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
    /** Chapters or episodes per block, in [GroupSizeRange]. */
    val blockSize: Int,
    /** The blocks replace the volumes or seasons the source sends (own volumes still win). */
    val overSource: Boolean = false,
    val updatedAtMillis: Long = 0,
)

@Dao
public interface SeriesGroupingDao {
    @Query("SELECT * FROM series_grouping WHERE source = :source AND seriesId = :seriesId")
    public fun observe(source: String, seriesId: String): Flow<SeriesGrouping?>

    @Query("SELECT * FROM series_grouping")
    public suspend fun listAll(): List<SeriesGrouping>

    @Upsert public suspend fun upsert(grouping: SeriesGrouping)

    @Upsert public suspend fun upsertAll(groupings: List<SeriesGrouping>)

    @Query("DELETE FROM series_grouping WHERE source = :source AND seriesId = :seriesId")
    public suspend fun delete(source: String, seriesId: String)

    @Query("DELETE FROM series_grouping")
    public suspend fun deleteAll()
}

/** The work's own grouping; null when it follows the global setting. */
public fun Library.seriesGrouping(source: String, seriesId: String): Flow<SeriesGrouping?> = db.seriesGrouping().observe(source, seriesId)

/** Sets how the work groups its entries; [blockSize] is coerced into [GroupSizeRange]. */
public suspend fun Library.setSeriesGrouping(source: String, seriesId: String, blockSize: Int, overSource: Boolean) {
    db.seriesGrouping().upsert(SeriesGrouping(source, seriesId, blockSize.coerceIn(GroupSizeRange), overSource, clock()))
}

/** Back to the global setting. */
public suspend fun Library.clearSeriesGrouping(source: String, seriesId: String): Unit = db.seriesGrouping().delete(source, seriesId)
