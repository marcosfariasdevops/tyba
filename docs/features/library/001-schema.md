---
id: 001.1
title: Room database, library facade and shared Gradle setup
wave: 001
depends_on: []
---

## Goal
Add Room (KMP, bundled SQLite, KSP) to `:core` with the full library schema (subscriptions, groups, membership, cached feed items, extension repos/installs/grants/store, settings), a `Library` facade every later feature hangs extension functions on, a shared import-merge helper, and every Gradle/version change the batch needs (including FileKit for `:ui`), so no later wave touches Gradle files or the schema.

## Scope
In: version catalog, root/core/ui build files, entities, one DAO file per DAO, `TybaDatabase`, `Library`, `mergeImport`, platform `openLibrary`, test helper `testLibrary`, exported schema `core/schemas/.../1.json`, two tests.
Not in: any feature logic (RSS, groups API, imports, backup, refresh, UI). Do not wire `Library` into `:ui`/`:desktop`/`:android` (plan 002.6 does).

Versions below were checked on 2026-11-17 against Maven Central / Google Maven and built in a scratch copy of this repo (`:core:jvmTest`, `:core:compileAndroidMain`, `:ui:compileKotlinJvm`, `:android:assembleDebug` all green with Kotlin 2.4.21 / AGP 9.5.1): Room `2.8.5` (`androidx.room`, latest stable 2.x; `androidx.room3` 3.x is a package rename, ADR 0001 says Room), `androidx.sqlite:sqlite-bundled` `2.7.1`, KSP `2.3.14` (KSP2 versions are no longer tied to the Kotlin version), FileKit `0.17.0` (`io.github.vinceglb:filekit-dialogs-compose`; uses the XDG portal on Linux, so pickers work inside the Flatpak; auto-initialises on Android via androidx.startup).

## Files
- `gradle/libs.versions.toml`
- `build.gradle.kts`
- `core/build.gradle.kts`
- `ui/build.gradle.kts`
- `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/1.json`
- `core/src/commonMain/kotlin/library/Entities.kt`
- `core/src/commonMain/kotlin/library/SubscriptionDao.kt`
- `core/src/commonMain/kotlin/library/GroupDao.kt`
- `core/src/commonMain/kotlin/library/FeedDao.kt`
- `core/src/commonMain/kotlin/library/ExtensionDao.kt`
- `core/src/commonMain/kotlin/library/SettingsDao.kt`
- `core/src/commonMain/kotlin/library/Database.kt`
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonMain/kotlin/library/Merge.kt`
- `core/src/jvmMain/kotlin/library/OpenLibrary.kt`
- `core/src/androidMain/kotlin/library/OpenLibrary.kt`
- `core/src/commonTest/kotlin/library/TestLibrary.kt`
- `core/src/commonTest/kotlin/library/DatabaseTest.kt`
- `core/src/commonTest/kotlin/library/MergeTest.kt`

## Steps
Repo conventions: source dirs omit the package prefix (`core/src/commonMain/kotlin/library/X.kt` has package `io.gitlab.marcosfariasdev.tyba.core.library`); explicit API style (`public` everywhere in `:core`); `commonMain` may use JVM APIs because both targets are JVM (see `extension/Signing.kt`). Gradle needs the Android SDK: run every gradle command as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...` (worktrees have no `local.properties`).

1. `gradle/libs.versions.toml`: add to `[versions]` `room = "2.8.5"`, `sqlite = "2.7.1"`, `ksp = "2.3.14"`, `filekit = "0.17.0"`. Add to `[libraries]`:
   ```toml
   room-runtime = { module = "androidx.room:room-runtime", version.ref = "room" }
   room-compiler = { module = "androidx.room:room-compiler", version.ref = "room" }
   sqlite-bundled = { module = "androidx.sqlite:sqlite-bundled", version.ref = "sqlite" }
   filekit-dialogs-compose = { module = "io.github.vinceglb:filekit-dialogs-compose", version.ref = "filekit" }
   ```
   Add to `[plugins]`: `ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }` and `room = { id = "androidx.room", version.ref = "room" }`.
2. Root `build.gradle.kts`: add `alias(libs.plugins.ksp) apply false` and `alias(libs.plugins.room) apply false`.
3. `core/build.gradle.kts`: add plugins `alias(libs.plugins.ksp)` and `alias(libs.plugins.room)`; in `commonMain.dependencies` add `implementation(libs.room.runtime)` and `implementation(libs.sqlite.bundled)`; in `commonTest.dependencies` add `implementation(libs.ktor.client.mock)`. Append at the end of the file:
   ```kotlin
   room { schemaDirectory("$projectDir/schemas") }

   dependencies {
       add("kspJvm", libs.room.compiler)
       add("kspAndroid", libs.room.compiler)
   }
   ```
4. `ui/build.gradle.kts`: in `commonMain.dependencies` add `implementation(libs.filekit.dialogs.compose)` (used from wave 3; added now so no UI plan edits Gradle).
5. Create the files below exactly (they compiled and passed in the scratch build). Notes: the table for groups is `user_groups` because `GROUPS` is an SQLite keyword; `source` is an extension id, `"rss"` for feeds (creatorId = feed URL) or `"youtube"` for YouTube imports (creatorId = channel id, grill §4); `Group.allChannels` = true means the group covers every channel and ignores members; false means only its members (none = matches nothing, grill §1); feed items are deduped by their `(source, itemId)` primary key and ordered newest first, undated last (grill assumptions); setting keys starting with `device.` are device-local (used by backup in 002.4).

`core/src/commonMain/kotlin/library/Entities.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

public const val RSS_SOURCE: String = "rss"
public const val YOUTUBE_SOURCE: String = "youtube"

public data class SubKey(val source: String, val creatorId: String)

@Entity(tableName = "subscriptions", primaryKeys = ["source", "creatorId"])
public data class Subscription(
    val source: String,
    val creatorId: String,
    val name: String,
    val url: String? = null,
    val avatar: String? = null,
    val addedAtMillis: Long = 0,
    val lastRefreshMillis: Long? = null,
    val lastError: String? = null,
)

public val Subscription.key: SubKey get() = SubKey(source, creatorId)

@Entity(tableName = "user_groups")
public data class Group(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    val allChannels: Boolean = false,
)

@Entity(
    tableName = "group_members",
    primaryKeys = ["groupId", "source", "creatorId"],
    foreignKeys = [
        ForeignKey(Group::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Subscription::class, ["source", "creatorId"], ["source", "creatorId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("source", "creatorId")],
)
public data class GroupMember(val groupId: Long, val source: String, val creatorId: String)

@Entity(
    tableName = "feed_items",
    primaryKeys = ["source", "itemId"],
    foreignKeys = [ForeignKey(Subscription::class, ["source", "creatorId"], ["source", "creatorId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("source", "creatorId"), Index("publishedAtMillis")],
)
public data class FeedItem(
    val source: String,
    val itemId: String,
    val creatorId: String,
    val creatorName: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    val fetchedAtMillis: Long = 0,
)

@Entity(tableName = "repos")
public data class Repo(@PrimaryKey val url: String, val publicKey: String, val addedAtMillis: Long = 0)

@Entity(
    tableName = "extensions",
    foreignKeys = [ForeignKey(Repo::class, ["url"], ["repoUrl"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("repoUrl")],
)
public data class InstalledExtension(
    @PrimaryKey val id: String,
    val repoUrl: String,
    val name: String,
    val version: String,
    val manifest: String,
    val code: String,
    val signature: String,
    val installedAtMillis: Long = 0,
)

@Entity(tableName = "grants", primaryKeys = ["extensionId", "domain"])
public data class Grant(val extensionId: String, val domain: String)

@Entity(
    tableName = "extension_store",
    primaryKeys = ["extensionId", "key"],
    foreignKeys = [ForeignKey(InstalledExtension::class, ["id"], ["extensionId"], onDelete = ForeignKey.CASCADE)],
)
public data class StoredValue(val extensionId: String, val key: String, val value: String)

@Entity(tableName = "settings")
public data class Setting(@PrimaryKey val key: String, val value: String)

public class Converters {
    @TypeConverter public fun fromTypes(v: Set<ContentType>): String = v.joinToString(",") { it.name }
    @TypeConverter public fun toTypes(v: String): Set<ContentType> = v.split(',').filter { it.isNotEmpty() }.map { ContentType.valueOf(it) }.toSet()
    @TypeConverter public fun fromStrings(v: Set<String>): String = v.joinToString(",")
    @TypeConverter public fun toStrings(v: String): Set<String> = v.split(',').filter { it.isNotEmpty() }.toSet()
}
```
`core/src/commonMain/kotlin/library/SubscriptionDao.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE") public fun observe(): Flow<List<Subscription>>
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE") public suspend fun list(): List<Subscription>
    @Query("SELECT * FROM subscriptions WHERE source = :source AND creatorId = :creatorId") public suspend fun get(source: String, creatorId: String): Subscription?
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun insertIgnore(subs: List<Subscription>): List<Long>
    @Upsert public suspend fun upsert(sub: Subscription)
    @Query("DELETE FROM subscriptions WHERE source = :source AND creatorId = :creatorId") public suspend fun delete(source: String, creatorId: String)
    @Query("UPDATE subscriptions SET lastRefreshMillis = :at, lastError = :error WHERE source = :source AND creatorId = :creatorId")
    public suspend fun setRefreshed(source: String, creatorId: String, at: Long, error: String?)
    @Query("DELETE FROM subscriptions") public suspend fun deleteAll()
}
```
`core/src/commonMain/kotlin/library/GroupDao.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
public interface GroupDao {
    @Query("SELECT * FROM user_groups ORDER BY position, id") public fun observe(): Flow<List<Group>>
    @Query("SELECT * FROM user_groups ORDER BY position, id") public suspend fun list(): List<Group>
    @Query("SELECT * FROM user_groups WHERE id = :id") public suspend fun get(id: Long): Group?
    @Query("SELECT * FROM user_groups WHERE name = :name LIMIT 1") public suspend fun byName(name: String): Group?
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM user_groups") public suspend fun nextPosition(): Int
    @Insert public suspend fun insert(group: Group): Long
    @Update public suspend fun update(groups: List<Group>)
    @Query("DELETE FROM user_groups WHERE id = :id") public suspend fun delete(id: Long)
    @Query("DELETE FROM user_groups") public suspend fun deleteAll()
    @Query("SELECT * FROM group_members") public fun observeMembers(): Flow<List<GroupMember>>
    @Query("SELECT * FROM group_members") public suspend fun listMembers(): List<GroupMember>
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun addMembers(members: List<GroupMember>)
    @Query("DELETE FROM group_members WHERE groupId = :groupId") public suspend fun clearMembers(groupId: Long)
    @Query("DELETE FROM group_members WHERE source = :source AND creatorId = :creatorId") public suspend fun clearGroupsOf(source: String, creatorId: String)
}
```
`core/src/commonMain/kotlin/library/FeedDao.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface FeedDao {
    @Query("SELECT * FROM feed_items ORDER BY publishedAtMillis IS NULL, publishedAtMillis DESC, fetchedAtMillis DESC")
    public fun observe(): Flow<List<FeedItem>>
    @Upsert public suspend fun upsertAll(items: List<FeedItem>)
}
```
`core/src/commonMain/kotlin/library/ExtensionDao.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface ExtensionDao {
    @Query("SELECT * FROM repos ORDER BY url") public fun observeRepos(): Flow<List<Repo>>
    @Query("SELECT * FROM repos ORDER BY url") public suspend fun listRepos(): List<Repo>
    @Query("SELECT * FROM repos WHERE url = :url") public suspend fun repo(url: String): Repo?
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun insertRepos(repos: List<Repo>)
    @Query("DELETE FROM repos WHERE url = :url") public suspend fun deleteRepo(url: String)
    @Query("SELECT * FROM extensions ORDER BY name") public fun observeInstalled(): Flow<List<InstalledExtension>>
    @Query("SELECT * FROM extensions WHERE id = :id") public suspend fun installed(id: String): InstalledExtension?
    @Upsert public suspend fun upsertInstalled(ext: InstalledExtension)
    @Query("DELETE FROM extensions WHERE id = :id") public suspend fun deleteInstalled(id: String)
    @Query("SELECT * FROM grants ORDER BY extensionId, domain") public fun observeGrants(): Flow<List<Grant>>
    @Query("SELECT * FROM grants ORDER BY extensionId, domain") public suspend fun listGrants(): List<Grant>
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun addGrants(grants: List<Grant>)
    @Query("DELETE FROM grants WHERE extensionId = :extensionId AND domain = :domain") public suspend fun removeGrant(extensionId: String, domain: String)
    @Query("DELETE FROM grants") public suspend fun deleteAllGrants()
    @Query("SELECT * FROM extension_store WHERE extensionId = :extensionId") public suspend fun storeOf(extensionId: String): List<StoredValue>
    @Upsert public suspend fun putStore(value: StoredValue)
    @Query("DELETE FROM extension_store WHERE extensionId = :extensionId AND `key` = :key") public suspend fun removeStore(extensionId: String, key: String)
}
```
`core/src/commonMain/kotlin/library/SettingsDao.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
public interface SettingsDao {
    @Query("SELECT value FROM settings WHERE `key` = :key") public suspend fun get(key: String): String?
    @Query("SELECT value FROM settings WHERE `key` = :key") public fun observe(key: String): Flow<String?>
    @Query("SELECT * FROM settings") public suspend fun list(): List<Setting>
    @Upsert public suspend fun put(setting: Setting)
    @Query("DELETE FROM settings WHERE `key` = :key") public suspend fun delete(key: String)
    @Query("DELETE FROM settings") public suspend fun deleteAll()
}
```
`core/src/commonMain/kotlin/library/Database.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

@Database(
    entities = [
        Subscription::class, Group::class, GroupMember::class, FeedItem::class,
        Repo::class, InstalledExtension::class, Grant::class, StoredValue::class, Setting::class,
    ],
    version = 1,
)
@TypeConverters(Converters::class)
@ConstructedBy(TybaDatabaseConstructor::class)
public abstract class TybaDatabase : RoomDatabase() {
    public abstract fun subscriptions(): SubscriptionDao
    public abstract fun groups(): GroupDao
    public abstract fun feed(): FeedDao
    public abstract fun extensions(): ExtensionDao
    public abstract fun settings(): SettingsDao
}

// why: Room's KSP processor generates the actual for each target
@Suppress("KotlinNoActualForExpect")
public expect object TybaDatabaseConstructor : RoomDatabaseConstructor<TybaDatabase> {
    override fun initialize(): TybaDatabase
}

internal fun RoomDatabase.Builder<TybaDatabase>.tyba(): TybaDatabase =
    setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
```
`core/src/commonMain/kotlin/library/Library.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.KtorFetcher
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

public class Library(
    public val db: TybaDatabase,
    public val http: HttpClient = HttpClient {
        expectSuccess = true
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
    },
    public val extensionHttp: HttpFetcher = KtorFetcher(),
    public val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    public val clock: () -> Long = { System.currentTimeMillis() },
)
```
`core/src/commonMain/kotlin/library/Merge.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

public data class ImportResult(val added: Int, val existing: Int, val groups: Int, val skipped: Int = 0)

/** Adds [subs] that are not subscribed yet and puts members into groups by name (creating missing groups at the end). */
public suspend fun Library.mergeImport(
    subs: List<Subscription>,
    groups: List<Pair<String, List<SubKey>>> = emptyList(),
    skipped: Int = 0,
): ImportResult = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val now = clock()
        val unique = subs.distinctBy { it.key }
        val added = db.subscriptions().insertIgnore(unique.map { it.copy(addedAtMillis = now) }).count { it != -1L }
        val subscribed = db.subscriptions().list().map { it.key }.toSet()
        var touched = 0
        for ((name, keys) in groups) {
            val members = keys.filter { it in subscribed }.distinct()
            if (members.isEmpty()) continue
            val id = db.groups().byName(name)?.id ?: db.groups().insert(Group(name = name, position = db.groups().nextPosition()))
            db.groups().addMembers(members.map { GroupMember(id, it.source, it.creatorId) })
            touched++
        }
        ImportResult(added, unique.size - added, touched, skipped)
    }
}
```
`core/src/jvmMain/kotlin/library/OpenLibrary.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Room
import java.io.File

public fun openLibrary(dataDir: File): Library {
    dataDir.mkdirs()
    return Library(Room.databaseBuilder<TybaDatabase>(File(dataDir, "tyba.db").absolutePath).tyba())
}

public fun desktopDataDir(): File =
    File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: "${System.getProperty("user.home")}/.local/share", "tyba")
```
`core/src/androidMain/kotlin/library/OpenLibrary.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import android.content.Context
import androidx.room.Room

public fun openLibrary(context: Context): Library {
    val app = context.applicationContext
    return Library(Room.databaseBuilder<TybaDatabase>(app, app.getDatabasePath("tyba.db").absolutePath).tyba())
}
```
`core/src/commonTest/kotlin/library/TestLibrary.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

internal fun testLibrary(
    http: HttpClient = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) { expectSuccess = true },
    extensionHttp: HttpFetcher = HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") },
    now: Long = 1_000_000L,
): Library = Library(
    Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
    http, extensionHttp, CoroutineScope(Dispatchers.Unconfined), { now },
)
```
`core/src/commonTest/kotlin/library/DatabaseTest.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DatabaseTest {
    @Test fun cascadeAndOrder() = runTest {
        val lib = testLibrary()
        val db = lib.db
        db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://a/feed", "A")))
        val g = db.groups().insert(Group(name = "Pods", position = 0, types = setOf(ContentType.PODCAST), sources = setOf("rss"), allChannels = true))
        db.groups().addMembers(listOf(GroupMember(g, RSS_SOURCE, "https://a/feed")))
        db.feed().upsertAll(listOf(
            FeedItem(RSS_SOURCE, "1", "https://a/feed", "A", ContentType.PODCAST, "old", "u", publishedAtMillis = 1),
            FeedItem(RSS_SOURCE, "2", "https://a/feed", "A", ContentType.PODCAST, "none", "u"),
            FeedItem(RSS_SOURCE, "3", "https://a/feed", "A", ContentType.PODCAST, "new", "u", publishedAtMillis = 5),
        ))
        assertEquals(listOf("new", "old", "none"), db.feed().observe().first().map { it.title })
        assertEquals(setOf(ContentType.PODCAST), db.groups().get(g)!!.types)
        assertEquals(true, db.groups().get(g)!!.allChannels)
        db.subscriptions().delete(RSS_SOURCE, "https://a/feed")
        assertEquals(0, db.groups().listMembers().size)
        assertEquals(0, db.feed().observe().first().size)
        db.close()
    }
}
```
`core/src/commonTest/kotlin/library/MergeTest.kt`:

```kotlin
package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MergeTest {
    @Test fun mergesAndGroups() = runTest {
        val lib = testLibrary()
        val a = Subscription(YOUTUBE_SOURCE, "UCa", "A")
        val b = Subscription(YOUTUBE_SOURCE, "UCb", "B")
        assertEquals(ImportResult(1, 0, 1), lib.mergeImport(listOf(a), listOf("Music" to listOf(a.key))))
        val r = lib.mergeImport(listOf(a, b, b), listOf("Music" to listOf(b.key), "Empty" to listOf(SubKey("x", "y"))))
        assertEquals(ImportResult(1, 1, 1), r)
        assertEquals(listOf("Music"), lib.db.groups().list().map { it.name })
        assertEquals(2, lib.db.groups().listMembers().size)
    }
}
```

6. Run `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest`. KSP generates the `actual object TybaDatabaseConstructor` and Room writes `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/1.json`. Commit the schema JSON (it is the migration baseline).
7. Commit per step (Gradle, schema + DAOs, helper + tests).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain :ui:compileKotlinJvm :ui:compileAndroidMain
test -f core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/1.json
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- Later plans rely on these exact names and signatures; do not rename anything. Adding a query to a DAO is fine only in the plan that owns that DAO file.
- `Library.http` throws on non-2xx (`expectSuccess = true`); callers catch per item.
- Release (R8) builds are not exercised here; Room and sqlite-bundled ship consumer ProGuard rules.
