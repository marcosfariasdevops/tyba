package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** Who refreshes the group's feed (docs/sync.md): one row, synced last-writer-wins. [untilMillis]: the round's claim ends then; [finishedAtMillis]: when the group's last complete round ended. */
@Entity(tableName = "refresh_lease")
public data class RefreshLease(
    @PrimaryKey val id: Int = 0,
    val deviceId: String,
    val startedAtMillis: Long,
    val untilMillis: Long,
    val finishedAtMillis: Long? = null,
)

@Dao
public interface RefreshLeaseDao {
    @Query("SELECT * FROM refresh_lease WHERE id = 0")
    public suspend fun get(): RefreshLease?

    @Upsert public suspend fun put(l: RefreshLease)
}
