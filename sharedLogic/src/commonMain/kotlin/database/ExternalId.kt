package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Where an [ExternalId] came from (ADR 0006). */
public enum class ExternalIdOrigin { URL, EXTENSION, USER, SERVICE }

/** An id of a local thing ([localKey]) in another catalogue ([scheme]), such as a series' id on a tracker (ADR 0006). */
@Entity(tableName = "external_ids", primaryKeys = ["localKey", "scheme"])
public data class ExternalId(
    val localKey: String,
    val scheme: String,
    val id: String,
    val origin: ExternalIdOrigin,
    val confirmed: Boolean,
    val updatedAtMillis: Long,
)

@Dao
public interface ExternalIdDao {
    @Query("SELECT * FROM external_ids WHERE localKey = :localKey ORDER BY scheme")
    public fun observe(localKey: String): Flow<List<ExternalId>>

    // why: keep the key in step with LocalKeys.tracked

    /** The ids of the work that the series is a source of. */
    @Query("SELECT * FROM external_ids WHERE localKey = 'tracked|' || $HOME_SOURCE || '|' || $HOME_SERIES ORDER BY scheme")
    public fun observeWork(source: String, seriesId: String): Flow<List<ExternalId>>

    @Query("SELECT * FROM external_ids WHERE localKey = :localKey")
    public suspend fun of(localKey: String): List<ExternalId>

    @Query("SELECT * FROM external_ids WHERE localKey = :localKey AND scheme = :scheme")
    public suspend fun get(localKey: String, scheme: String): ExternalId?

    @Query("SELECT * FROM external_ids WHERE localKey LIKE 'tracked|%'")
    public fun observeTracked(): Flow<List<ExternalId>>

    // why: keep the key in step with LocalKeys.member

    /** The ids that the user's own pick gave a series, without linking the work to a service (`saveImported`). */
    @Query("SELECT * FROM external_ids WHERE localKey LIKE 'member|SERIES|%' AND origin = 'USER'")
    public suspend fun listPicked(): List<ExternalId>

    /** [observeTracked], read once. */
    @Query("SELECT * FROM external_ids WHERE localKey LIKE 'tracked|%'")
    public suspend fun listTracked(): List<ExternalId>

    // why: a url gives the platform's id of a channel, which two series of it share; keep the keys in step with LocalKeys.tracked and LocalKeys.member

    /** The catalogue ids of every series: those of the saved works, and those a source gave for a series. */
    @Query("SELECT * FROM external_ids WHERE (localKey LIKE 'tracked|%' OR localKey LIKE 'member|SERIES|%') AND origin <> 'URL'")
    public fun observeSeries(): Flow<List<ExternalId>>

    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM external_ids WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<ExternalId>

    @Query("SELECT * FROM external_ids ORDER BY localKey, scheme")
    public suspend fun list(): List<ExternalId>

    @Upsert public suspend fun put(row: ExternalId)

    /** Adds the [rows] whose key is new; a stored one stays as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertIgnore(rows: List<ExternalId>)

    @Query("DELETE FROM external_ids WHERE localKey = :localKey AND scheme = :scheme")
    public suspend fun delete(localKey: String, scheme: String)

    @Query("DELETE FROM external_ids")
    public suspend fun deleteAll()
}
