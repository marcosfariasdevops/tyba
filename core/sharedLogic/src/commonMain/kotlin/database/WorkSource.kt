package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.coroutines.flow.Flow

/**
 * One source of a work (ADR 0030): the series [seriesId] of [source], in the work of its home, [homeSource] and [homeSeriesId], whose own row
 * names itself. What is saved of the work is kept under the home's key. The source with the lowest [position] is the preferred one. [name],
 * [url], [poster] and [type] are what the source said when it was added. [homeAtMillis] is when the source last came to this home, so device sync
 * keeps a later home over a row that only changed otherwise. A series with no row is a work with one source.
 */
@Entity(tableName = "work_sources", primaryKeys = ["source", "seriesId"], indices = [Index("homeSource", "homeSeriesId")])
public data class WorkSource(
    val source: String,
    val seriesId: String,
    val homeSource: String,
    val homeSeriesId: String,
    val position: Int,
    val name: String,
    val url: String,
    val poster: String?,
    val type: ContentType,
    val updatedAtMillis: Long,
    val homeAtMillis: Long = 0,
)

/** Where a [WorkSource] points, without what its source said. */
public data class WorkSourceLink(val source: String, val seriesId: String, val homeSource: String, val homeSeriesId: String, val position: Int)

/** SQL for the source of the home of the work that `:seriesId` of `:source` is of: `:source` itself when it was never joined. */
internal const val HOME_SOURCE = "COALESCE((SELECT homeSource FROM work_sources WHERE source = :source AND seriesId = :seriesId), :source)"

/** [HOME_SOURCE]'s series id. */
internal const val HOME_SERIES = "COALESCE((SELECT homeSeriesId FROM work_sources WHERE source = :source AND seriesId = :seriesId), :seriesId)"

/** SQL for the series that are sources of the work that `:seriesId` of `:source` is of, itself alone when it was never joined. */
internal const val WORK_SERIES = "(SELECT source, seriesId FROM work_sources WHERE homeSource = $HOME_SOURCE AND homeSeriesId = $HOME_SERIES UNION SELECT :source AS source, :seriesId AS seriesId)"

@Dao
public interface WorkSourceDao {
    /** The home of the work that the series is a source of; null when it was never joined. */
    @Query("SELECT homeSource AS source, homeSeriesId AS seriesId FROM work_sources WHERE source = :source AND seriesId = :seriesId")
    public suspend fun homeOf(source: String, seriesId: String): WorkKey?

    /** Where the sources of the home's work point, preferred first. */
    @Query("SELECT source, seriesId, homeSource, homeSeriesId, position FROM work_sources WHERE homeSource = :homeSource AND homeSeriesId = :homeSeriesId ORDER BY position, source, seriesId")
    public suspend fun linksOf(homeSource: String, homeSeriesId: String): List<WorkSourceLink>

    /** [links], observed. */
    @Query("SELECT source, seriesId, homeSource, homeSeriesId, position FROM work_sources")
    public fun observeLinks(): Flow<List<WorkSourceLink>>

    /** Every source of the work that the series is a source of, preferred first. */
    @Query("SELECT s.* FROM work_sources s JOIN work_sources m ON s.homeSource = m.homeSource AND s.homeSeriesId = m.homeSeriesId WHERE m.source = :source AND m.seriesId = :seriesId ORDER BY s.position, s.source, s.seriesId")
    public fun observe(source: String, seriesId: String): Flow<List<WorkSource>>

    /** [observe], read once. */
    @Query("SELECT s.* FROM work_sources s JOIN work_sources m ON s.homeSource = m.homeSource AND s.homeSeriesId = m.homeSeriesId WHERE m.source = :source AND m.seriesId = :seriesId ORDER BY s.position, s.source, s.seriesId")
    public suspend fun list(source: String, seriesId: String): List<WorkSource>

    // why: in SQL, since Room's reader throws for a type that a peer with a newer app may have written

    /** Whether the source is of a comic or a book, whose chapter numbers go on from one volume to the next. */
    @Query("SELECT EXISTS(SELECT 1 FROM work_sources WHERE source = :source AND seriesId = :seriesId AND type IN ('COMIC', 'BOOK'))")
    public suspend fun isRead(source: String, seriesId: String): Boolean

    /** Every source of a work that is read and not watched, as [isRead]. */
    @Query("SELECT source, seriesId FROM work_sources WHERE type IN ('COMIC', 'BOOK')")
    public fun observeRead(): Flow<List<WorkKey>>

    @Query("SELECT * FROM work_sources WHERE source = :source AND seriesId = :seriesId")
    public suspend fun get(source: String, seriesId: String): WorkSource?

    // why: without the type, which a peer with a newer app may have written and Room's reader would throw for
    @Query("SELECT source, seriesId, homeSource, homeSeriesId, position FROM work_sources")
    public suspend fun links(): List<WorkSourceLink>

    @Query("UPDATE work_sources SET homeSource = :homeSource, homeSeriesId = :homeSeriesId WHERE source = :source AND seriesId = :seriesId")
    public suspend fun setHome(source: String, seriesId: String, homeSource: String, homeSeriesId: String)

    /** [setHome] with the time the source came to it, unless it came to another later. */
    @Query("UPDATE work_sources SET homeSource = :homeSource, homeSeriesId = :homeSeriesId, homeAtMillis = :homeAtMillis WHERE source = :source AND seriesId = :seriesId AND homeAtMillis < :homeAtMillis")
    public suspend fun setLaterHome(source: String, seriesId: String, homeSource: String, homeSeriesId: String, homeAtMillis: Long)

    /** The latest time a source came to its home; null without rows. */
    @Query("SELECT MAX(homeAtMillis) FROM work_sources")
    public suspend fun lastHomeAt(): Long?

    @Query("UPDATE work_sources SET homeAtMillis = :homeAtMillis")
    public suspend fun setHomesAt(homeAtMillis: Long)

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM work_sources WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<WorkSource>

    @Query("SELECT * FROM work_sources WHERE source = :source AND seriesId IN (:seriesIds)")
    public suspend fun among(source: String, seriesIds: List<String>): List<WorkSource>

    @Query("SELECT * FROM work_sources")
    public suspend fun listAll(): List<WorkSource>

    /** [listAll], observed. */
    @Query("SELECT * FROM work_sources")
    public fun observeAll(): Flow<List<WorkSource>>

    @Upsert public suspend fun upsertAll(rows: List<WorkSource>)

    @Query("DELETE FROM work_sources WHERE source = :source AND seriesId = :seriesId")
    public suspend fun delete(source: String, seriesId: String)

    @Query("DELETE FROM work_sources")
    public suspend fun deleteAll()
}
