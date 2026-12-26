package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import kotlinx.coroutines.flow.Flow

@Dao
public interface SettingsDao {
    @Query("SELECT value FROM settings WHERE `key` = :key")
    public suspend fun get(key: String): String?

    @Query("SELECT value FROM settings WHERE `key` = :key")
    public fun observe(key: String): Flow<String?>

    @Query("SELECT * FROM settings WHERE `key` LIKE :prefix || '%'")
    public fun observePrefix(prefix: String): Flow<List<Setting>>

    @Query("SELECT * FROM settings")
    public fun observeAll(): Flow<List<Setting>>

    @Query("SELECT * FROM settings")
    public suspend fun list(): List<Setting>

    @Upsert public suspend fun put(setting: Setting)

    @Query("DELETE FROM settings WHERE `key` = :key")
    public suspend fun delete(key: String)

    @Query("DELETE FROM settings WHERE `key` LIKE :prefix || '%'")
    public suspend fun deletePrefix(prefix: String)

    @Query("DELETE FROM settings")
    public suspend fun deleteAll()

    @Query("DELETE FROM settings WHERE `key` NOT LIKE '$DEVICE_PREFIX%'")
    public suspend fun deleteSynced()
}
