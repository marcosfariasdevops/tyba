package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * When a follow released something, kept after its feed item is gone so that a monthly series still has a rhythm (docs/library.md): one row per UTC day,
 * for the item [itemId], with the [number] and [section] it has in its series. A time after now is a date the source announced.
 * [io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.keptReleases] says which rows a follow keeps.
 */
@Entity(
    tableName = "release_dates",
    primaryKeys = ["source", "creatorId", "itemId"],
    foreignKeys = [ForeignKey(Subscription::class, ["source", "creatorId"], ["source", "creatorId"], onDelete = ForeignKey.CASCADE)],
)
public data class ReleaseDate(
    val source: String,
    val creatorId: String,
    val itemId: String,
    val publishedAtMillis: Long,
    val number: Double? = null,
    val section: Int? = null,
)

// why: the order is the one keptReleases picks a day's release by, so a refresh and a read of the feed never disagree on it

/** SQL for the [ReleaseDate] of each UTC day that a follow has feed items of, up to `:now`: its furthest entry, else its newest item. */
internal const val FEED_RELEASES: String = "SELECT source, creatorId, itemId, publishedAtMillis, number, section FROM (" +
    "SELECT *, ROW_NUMBER() OVER (PARTITION BY source, creatorId, publishedAtMillis / 86400000 ORDER BY section DESC, number DESC, publishedAtMillis DESC, itemId DESC) AS dayPlace FROM (" +
    "SELECT source, creatorId, itemId, publishedAtMillis, json_extract(episode, '$.number') AS number, json_extract(episode, '$.section') AS section " +
    "FROM feed_items WHERE publishedAtMillis BETWEEN 0 AND :now)) WHERE dayPlace = 1"

@Dao
public interface ReleaseDateDao {
    @Query("SELECT * FROM release_dates")
    public suspend fun list(): List<ReleaseDate>

    @Query("SELECT * FROM release_dates WHERE source = :source AND creatorId = :creatorId")
    public suspend fun of(source: String, creatorId: String): List<ReleaseDate>

    /** What the feed itself knows up to [now]. */
    @Query(FEED_RELEASES)
    public suspend fun inFeed(now: Long): List<ReleaseDate>

    @Upsert public suspend fun upsertAll(rows: List<ReleaseDate>)

    @Delete public suspend fun deleteAll(rows: List<ReleaseDate>)
}
