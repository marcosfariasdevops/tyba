package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Query
import androidx.room.Transaction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUse
import kotlinx.coroutines.flow.Flow

/** How often the extension [extensionId] used [kind] at [host] on one local [day] (`2026-05-18`), and when it last did. */
@Entity(
    tableName = "extension_usage",
    primaryKeys = ["extensionId", "day", "kind", "host"],
    foreignKeys = [ForeignKey(InstalledExtension::class, ["id"], ["extensionId"], onDelete = ForeignKey.CASCADE)],
)
public data class ExtensionUsageDay(val extensionId: String, val day: String, val kind: ExtensionUse, val host: String, val count: Int, val lastAtMillis: Long)

/** The uses of one [kind] at one [host] over some days. */
public data class ExtensionUsageTotal(val kind: ExtensionUse, val host: String, val count: Int, val lastAtMillis: Long)

@Dao
public interface ExtensionUsageDao {
    /** Counts one more of each of [kinds] at [host], and drops the extension's days before [firstDay]. */
    @Transaction
    public suspend fun record(extensionId: String, day: String, kinds: Set<ExtensionUse>, host: String, atMillis: Long, firstDay: String) {
        for (kind in kinds) count(extensionId, day, kind, host, atMillis)
        deleteBefore(extensionId, firstDay)
    }

    // why: a write can come after the uninstall, and a row without its extension would break the foreign key
    @Query(
        "INSERT INTO extension_usage (extensionId, day, kind, host, count, lastAtMillis) " +
            "SELECT :extensionId, :day, :kind, :host, 1, :atMillis WHERE EXISTS (SELECT 1 FROM extensions WHERE id = :extensionId) " +
            "ON CONFLICT(extensionId, day, kind, host) DO UPDATE SET count = count + 1, lastAtMillis = MAX(lastAtMillis, excluded.lastAtMillis)",
    )
    public suspend fun count(extensionId: String, day: String, kind: ExtensionUse, host: String, atMillis: Long)

    /** What [extensionId] used from [day] on, by kind and host, the most used host first. */
    @Query(
        "SELECT kind, host, SUM(count) AS count, MAX(lastAtMillis) AS lastAtMillis FROM extension_usage " +
            "WHERE extensionId = :extensionId AND day >= :day GROUP BY kind, host ORDER BY SUM(count) DESC, host",
    )
    public fun since(extensionId: String, day: String): Flow<List<ExtensionUsageTotal>>

    @Query("DELETE FROM extension_usage WHERE extensionId = :extensionId AND day < :day")
    public suspend fun deleteBefore(extensionId: String, day: String)

    @Query("DELETE FROM extension_usage WHERE day < :day")
    public suspend fun deleteAllBefore(day: String)
}
