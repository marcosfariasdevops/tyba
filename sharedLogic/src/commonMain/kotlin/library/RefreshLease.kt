package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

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

/** [USER]: the user asked (pull to refresh, Refresh all, a new subscription); [BACKGROUND]: start-up and the periodic check. */
public enum class RefreshTrigger { USER, BACKGROUND }

internal const val LEASE_MILLIS: Long = 15 * 60_000L

/** Whether this device runs the round. */
internal fun leaseAllows(lease: RefreshLease?, me: String, now: Long, trigger: RefreshTrigger, onBattery: Boolean, intervalMillis: Long): Boolean {
    if (trigger == RefreshTrigger.USER) return true
    if (lease != null && lease.deviceId != me && lease.untilMillis > now) return false
    val finished = lease?.finishedAtMillis
    if (onBattery && finished != null && now - finished < intervalMillis) return false
    return true
}
