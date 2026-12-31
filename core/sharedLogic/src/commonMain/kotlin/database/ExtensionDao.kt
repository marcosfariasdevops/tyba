package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface ExtensionDao {
    @Query("SELECT * FROM repos ORDER BY url")
    public fun observeRepos(): Flow<List<Repo>>

    @Query("SELECT * FROM repos ORDER BY url")
    public suspend fun listRepos(): List<Repo>

    @Query("SELECT * FROM repos WHERE url = :url")
    public suspend fun repo(url: String): Repo?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun insertRepos(repos: List<Repo>)

    @Query("DELETE FROM repos WHERE url = :url")
    public suspend fun deleteRepo(url: String)

    @Query("SELECT * FROM extensions ORDER BY name")
    public fun observeInstalled(): Flow<List<InstalledExtension>>

    @Query("SELECT * FROM extensions WHERE id = :id")
    public suspend fun installed(id: String): InstalledExtension?

    @Query("SELECT id FROM extensions ORDER BY installedAtMillis, id")
    public suspend fun idsByInstall(): List<String>

    @Query("SELECT * FROM extensions WHERE repoUrl = :repoUrl")
    public suspend fun installedFrom(repoUrl: String): List<InstalledExtension>

    @Query("UPDATE extensions SET repoUrl = :to WHERE repoUrl = :from")
    public suspend fun moveInstalled(from: String, to: String)

    @Upsert public suspend fun upsertInstalled(ext: InstalledExtension)

    @Query("DELETE FROM extensions WHERE id = :id")
    public suspend fun deleteInstalled(id: String)

    @Query("SELECT * FROM grants ORDER BY extensionId, domain")
    public fun observeGrants(): Flow<List<Grant>>

    @Query("SELECT * FROM grants ORDER BY extensionId, domain")
    public suspend fun listGrants(): List<Grant>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun addGrants(grants: List<Grant>)

    @Query("SELECT domain FROM grants WHERE extensionId = :extensionId ORDER BY domain")
    public suspend fun grantsOf(extensionId: String): List<String>

    @Query("DELETE FROM grants WHERE extensionId = :extensionId AND domain = :domain")
    public suspend fun removeGrant(extensionId: String, domain: String)

    @Query("DELETE FROM grants WHERE extensionId = :extensionId")
    public suspend fun deleteGrantsOf(extensionId: String)

    @Query("DELETE FROM grants")
    public suspend fun deleteAllGrants()

    @Query("SELECT * FROM extension_store WHERE extensionId = :extensionId")
    public suspend fun storeOf(extensionId: String): List<StoredValue>

    @Query("SELECT `key` FROM extension_store WHERE extensionId = :extensionId")
    public suspend fun storeKeys(extensionId: String): List<String>

    @Query("DELETE FROM extension_store WHERE extensionId = :extensionId")
    public suspend fun deleteStoreOf(extensionId: String)

    @Query("SELECT * FROM extensions ORDER BY name")
    public suspend fun list(): List<InstalledExtension>

    @Upsert public suspend fun putStore(value: StoredValue)

    @Query("DELETE FROM extension_store WHERE extensionId = :extensionId AND `key` = :key")
    public suspend fun removeStore(extensionId: String, key: String)
}
