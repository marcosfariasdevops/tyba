package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow

/**
 * A work an import brought that no source here has yet: a row of Library › To link (docs/library.md). [id] is made from what the other app calls it,
 * so the same file read twice or on two devices is one row. [app] is the other app's own name. [link]: its page there, when the file says.
 * [externalIds]: its ids in other catalogues, as "scheme:id" lines. The rest is as in [TrackedWork], but for [progress], which is what the file
 * counts. [refused]: the series the user said it is not, as "source|seriesId" lines. Marks the file has for single chapters wait in
 * [PendingProgress], and its tracker entries in [TrackerRecord], both under [WAITING_SOURCE].
 */
@Entity(tableName = "pending_works")
public data class PendingWork(
    @PrimaryKey val id: String,
    val app: String,
    val type: ContentType,
    val title: String,
    val link: String? = null,
    val poster: String? = null,
    val externalIds: String = "",
    val status: TrackStatus = TrackStatus.PLANNED,
    val score: Int? = null,
    val progress: Int = 0,
    val total: Int? = null,
    val repeats: Int = 0,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val notes: String = "",
    val tags: String = "",
    val refused: String = "",
    val addedAtMillis: Long,
    val updatedAtMillis: Long,
)

/** The source that the rows of a [PendingWork] in other tables have, with its id as their series; no extension has such an id. */
internal const val WAITING_SOURCE: String = "@waiting"

/**
 * What the source [source] (its `sourceKey`) has for the [PendingWork] [workId], so it is asked once: the series [seriesId], or nothing when that is
 * empty. [evidence]: the scheme of the external id both have, or [SAME_PAGE]. [entries] and [year] as the source says.
 */
@Entity(tableName = "pending_finds", primaryKeys = ["workId", "source"])
public data class PendingFind(
    val workId: String,
    val source: String,
    val seriesId: String = "",
    val title: String = "",
    val url: String = "",
    val poster: String? = null,
    val type: ContentType = ContentType.VIDEO,
    val evidence: String = "",
    val year: Int? = null,
    val entries: Int? = null,
    val contentRating: ContentRating? = null,
)

/** The [PendingFind.evidence] of a series found by the work's own page. */
internal const val SAME_PAGE: String = "page"

/** A [PendingFind]'s key: that a source was asked for a work. */
public data class FindKey(val workId: String, val source: String)

@Dao
public interface PendingWorkDao {
    /** The rows whose rowid is in [first]..[last], in that order, for a reader that takes the table a page at a time. */
    @Query("SELECT * FROM pending_works WHERE rowid BETWEEN :first AND :last ORDER BY rowid")
    public suspend fun page(first: Long, last: Long): List<PendingWork>

    @Query("SELECT * FROM pending_works WHERE id IN (:ids)")
    public suspend fun among(ids: List<String>): List<PendingWork>

    @Query("SELECT * FROM pending_works")
    public suspend fun listAll(): List<PendingWork>

    /** [listAll], observed. */
    @Query("SELECT * FROM pending_works")
    public fun observeAll(): Flow<List<PendingWork>>

    @Query("SELECT id FROM pending_works ORDER BY id")
    public fun observeIds(): Flow<List<String>>

    @Upsert public suspend fun upsertAll(rows: List<PendingWork>)

    @Query("DELETE FROM pending_works WHERE id IN (:ids)")
    public suspend fun delete(ids: List<String>)

    @Query("DELETE FROM pending_works")
    public suspend fun deleteAll()
}

@Dao
public interface PendingFindDao {
    @Query("SELECT * FROM pending_finds WHERE seriesId <> ''")
    public fun observeFound(): Flow<List<PendingFind>>

    @Query("SELECT workId, source FROM pending_finds")
    public suspend fun asked(): List<FindKey>

    @Query("SELECT * FROM pending_finds WHERE workId IN (:workIds)")
    public suspend fun ofWorks(workIds: List<String>): List<PendingFind>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(rows: List<PendingFind>)

    @Query("DELETE FROM pending_finds WHERE workId IN (:workIds)")
    public suspend fun deleteForWorks(workIds: List<String>)

    /** Leaves only the rows of the [sources] given and of works that still wait. */
    @Query("DELETE FROM pending_finds WHERE source NOT IN (:sources) OR workId NOT IN (SELECT id FROM pending_works)")
    public suspend fun keepOnly(sources: List<String>)
}
