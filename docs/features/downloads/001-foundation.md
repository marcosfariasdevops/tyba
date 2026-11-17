---
id: 001.1
title: Downloads foundation - Gradle deps, schema v3 (downloads table, always-archive flag), settings, host interface
wave: 001
depends_on: []
---

## Goal
Every shared change the downloads batch needs, so later waves never touch Gradle files, the schema, the settings keys or the platform contract: WorkManager and Media3 muxer dependencies, Room schema v3 with a `downloads` table and `subscriptions.alwaysArchiveSinceMillis` (grill §5, §6, §12) plus an auto-migration, `DownloadDao`, the download settings (grill §2, §4, §6, §7, §8, §11), the JSON codecs for stored metadata (grill §9), and the `DownloadHost` interface each app module implements (assumptions: platform download/mux code behind an interface in `:core`).

## Scope
In: version catalog, `android/build.gradle.kts`, entities/DAOs/database v3 + exported `3.json`, `PlayItem` conversions, `download/Host.kt`, `download/DownloadSettings.kt`, `download/Metadata.kt`, migration test, settings test.
Not in: any download logic (stream choice, fetching, queue, eviction, trigger), platform hosts, UI, backup changes, controller changes. Do not touch `Backup.kt`, `Controller.kt`, `App.kt`.

## Files
- `gradle/libs.versions.toml`
- `android/build.gradle.kts`
- `core/src/commonMain/kotlin/library/Entities.kt`
- `core/src/commonMain/kotlin/library/Database.kt`
- `core/src/commonMain/kotlin/library/DownloadDao.kt`
- `core/src/commonMain/kotlin/library/SubscriptionDao.kt`
- `core/src/commonMain/kotlin/library/PlayItem.kt`
- `core/src/commonMain/kotlin/download/Host.kt`
- `core/src/commonMain/kotlin/download/DownloadSettings.kt`
- `core/src/commonMain/kotlin/download/Metadata.kt`
- `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/3.json` (generated)
- `core/src/commonTest/kotlin/library/MigrationTest.kt`
- `core/src/commonTest/kotlin/download/DownloadSettingsTest.kt`

## Steps
Repo conventions: source dirs omit the package prefix (`core/src/commonMain/kotlin/download/Host.kt` has package `io.gitlab.marcosfariasdev.tyba.core.download`; `library/` is `io.gitlab.marcosfariasdev.tyba.core.library`); explicit `public` everywhere in `:core`. `:core` is JVM + Android only, so `java.io.File` is fine in `commonMain` (see `Backup.kt`). Run every gradle command as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...` (worktrees have no `local.properties`); after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `gradle/libs.versions.toml`: add to `[versions]` after `coil`: `work = "2.12.0"`. Add to `[libraries]` after `media3-session`:
   ```toml
   media3-muxer = { module = "androidx.media3:media3-muxer", version.ref = "media3" }
   work-runtime = { module = "androidx.work:work-runtime", version.ref = "work" }
   ```
   (`media3-muxer` 1.11.1 has `androidx.media3.muxer.MediaMuxerCompat`; `work-runtime` 2.12.0 contains `CoroutineWorker`. Both are on Google Maven.)
2. `android/build.gradle.kts` `dependencies`: after `implementation(libs.media3.session)` add `implementation(libs.media3.muxer)` and `implementation(libs.work.runtime)`.
3. `core/src/commonMain/kotlin/library/Entities.kt`:
   - `Subscription`: add a last field `val alwaysArchiveSinceMillis: Long? = null,` (null = not "always archive"; else when the flag was set, grill §5).
   - Insert before `public class Converters`:
   ```kotlin
   public enum class DownloadKind { MANUAL, ARCHIVE }

   /** QUEUED -> RUNNING -> DONE; PAUSED and FAILED wait for the user; MISSING = the row survived (backup restore) but the file did not. */
   public enum class DownloadStatus { QUEUED, RUNNING, PAUSED, DONE, FAILED, MISSING }

   @Entity(tableName = "downloads", primaryKeys = ["source", "itemId"])
   public data class DownloadEntry(
       val source: String,
       val itemId: String,
       val type: ContentType,
       val title: String,
       val url: String,
       val creatorId: String? = null,
       val creatorName: String? = null,
       val thumbnail: String? = null,
       val durationSeconds: Long? = null,
       val kind: DownloadKind,
       val status: DownloadStatus = DownloadStatus.QUEUED,
       val audioOnly: Boolean = false,
       /** Video height cap to fetch; null = best available. */
       val height: Int? = null,
       val pinned: Boolean = false,
       /** Absolute path of the finished file; null until DONE. */
       val path: String? = null,
       val sizeBytes: Long = 0,
       val downloadedBytes: Long = 0,
       val totalBytes: Long? = null,
       /** Failed attempts so far (retries use backoff). */
       val attempts: Int = 0,
       val retryAtMillis: Long = 0,
       val error: String? = null,
       /** extensionapi.Detail as JSON (title, description, chapters); see download/Metadata.kt. */
       val detailJson: String? = null,
       /** Sidecar subtitles as JSON List<extensionapi.Subtitle> whose url is a local path. */
       val subtitlesJson: String? = null,
       val createdAtMillis: Long,
       val completedAtMillis: Long? = null,
   )
   ```
   Rows carry their own display fields (no foreign key): deleting a subscription or clearing history keeps downloads (assumptions). Room stores the enums by name, like `ContentType` in `history`.
4. `core/src/commonMain/kotlin/library/Database.kt`: add `DownloadEntry::class` to `entities`; `version = 3`; `autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)]`; add `public abstract fun downloads(): DownloadDao`.
5. Create `core/src/commonMain/kotlin/library/DownloadDao.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.library

   import androidx.room.Dao
   import androidx.room.Insert
   import androidx.room.OnConflictStrategy
   import androidx.room.Query
   import androidx.room.Upsert
   import kotlinx.coroutines.flow.Flow

   @Dao
   public interface DownloadDao {
       @Query("SELECT * FROM downloads ORDER BY createdAtMillis DESC") public fun observe(): Flow<List<DownloadEntry>>
       @Query("SELECT * FROM downloads ORDER BY createdAtMillis") public suspend fun list(): List<DownloadEntry>
       @Query("SELECT * FROM downloads WHERE source = :source AND itemId = :itemId") public suspend fun get(source: String, itemId: String): DownloadEntry?
       @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun insertIgnore(entry: DownloadEntry): Long
       @Insert(onConflict = OnConflictStrategy.REPLACE) public suspend fun insertAll(entries: List<DownloadEntry>)
       @Upsert public suspend fun upsert(entry: DownloadEntry)
       @Query("UPDATE downloads SET downloadedBytes = :done, totalBytes = :total WHERE source = :source AND itemId = :itemId")
       public suspend fun setProgress(source: String, itemId: String, done: Long, total: Long?)
       @Query("DELETE FROM downloads WHERE source = :source AND itemId = :itemId") public suspend fun delete(source: String, itemId: String)
       @Query("DELETE FROM downloads") public suspend fun deleteAll()
   }
   ```
6. `core/src/commonMain/kotlin/library/SubscriptionDao.kt`: add
   ```kotlin
   @Query("UPDATE subscriptions SET alwaysArchiveSinceMillis = :since WHERE source = :source AND creatorId = :creatorId")
   public suspend fun setAlwaysArchive(source: String, creatorId: String, since: Long?)
   ```
7. `core/src/commonMain/kotlin/library/PlayItem.kt`: append
   ```kotlin
   public fun DownloadEntry.toPlayItem(): PlayItem =
       PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds)

   public fun PlayItem.toDownloadEntry(kind: DownloadKind, audioOnly: Boolean, height: Int?, nowMillis: Long): DownloadEntry =
       DownloadEntry(
           source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds,
           kind = kind, audioOnly = audioOnly, height = height, createdAtMillis = nowMillis,
       )
   ```
8. Create `core/src/commonMain/kotlin/download/Host.kt` exactly:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.download

   import java.io.File

   /** A folder downloads can live in. [label] is the platform's name for the volume (null: show the path). */
   public data class DownloadLocation(val path: String, val label: String? = null)

   /** What each app module gives the downloader: storage, network state and muxing (ffmpeg on desktop, Media3 muxer on Android). */
   public interface DownloadHost {
       /** Folders the user can pick; the first is the default (app storage). Never empty. */
       public fun locations(): List<DownloadLocation>

       /** True on an unmetered network (Wi-Fi, Ethernet). Archive downloads wait for it by default. */
       public fun unmetered(): Boolean

       /** Container of muxed and manifest downloads, without the dot: "mkv" (desktop) or "mp4" (Android). */
       public val muxExtension: String

       /** Joins a video-only and an audio-only file into [out] without re-encoding. [out] may have any extension (it is a temp name). */
       public suspend fun mux(video: File, audio: File, out: File)

       /** True when [fetchManifest] works (desktop, ffmpeg). Android: false, manifest-only items are "Download unavailable". */
       public val supportsManifests: Boolean

       /**
        * Saves the HLS/DASH manifest at [url] into [out] ([muxExtension] container, any file name), sending [headers],
        * video capped at [maxHeight] (null: best), no video when [audioOnly]. Reports bytes written so far.
        * Cancelling the coroutine stops the work.
        */
       public suspend fun fetchManifest(
           url: String,
           headers: Map<String, String>,
           maxHeight: Int?,
           audioOnly: Boolean,
           out: File,
           onProgress: (bytes: Long) -> Unit,
       )
   }
   ```
9. Create `core/src/commonMain/kotlin/download/DownloadSettings.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.download

   // imports: Library, Setting, SubKey (core.library); Quality, decodeQuality, encode, defaultQuality (core.player); Flow, combine, map

   /** Unset = follow the playback default ("player.quality"), grill §2. */
   public const val DOWNLOAD_QUALITY_SETTING: String = "downloads.quality"
   /** "true" = archive as you go (grill §4); off by default. */
   public const val ARCHIVE_SETTING: String = "downloads.archive"
   public const val ARCHIVE_CAP_SETTING: String = "downloads.capBytes"
   /** "false" lets archive downloads use metered networks; default Wi-Fi only (grill §8). */
   public const val ARCHIVE_WIFI_ONLY_SETTING: String = "downloads.archiveWifiOnly"
   /** "true" once the feed's one-time "Archive what you watch?" card was answered (grill §11). */
   public const val ARCHIVE_CARD_SETTING: String = "downloads.archiveCardDone"
   /** Path of the chosen DownloadLocation; device-only (the `device.` prefix keeps it out of backups). */
   public const val DOWNLOAD_LOCATION_SETTING: String = "device.downloads.location"
   public const val DEFAULT_ARCHIVE_CAP_BYTES: Long = 10_000_000_000L

   public fun Library.downloadQuality(): Flow<Quality> =
       combine(db.settings().observe(DOWNLOAD_QUALITY_SETTING), defaultQuality()) { d, p -> if (d == null) p else decodeQuality(d) }
   public fun Library.downloadQualityFollowsPlayback(): Flow<Boolean> = db.settings().observe(DOWNLOAD_QUALITY_SETTING).map { it == null }
   /** null = follow the playback default. */
   public suspend fun Library.setDownloadQuality(q: Quality?) {
       if (q == null) db.settings().delete(DOWNLOAD_QUALITY_SETTING) else db.settings().put(Setting(DOWNLOAD_QUALITY_SETTING, q.encode()))
   }

   public fun Library.archiveEnabled(): Flow<Boolean> = db.settings().observe(ARCHIVE_SETTING).map { it == "true" }
   public suspend fun Library.setArchiveEnabled(on: Boolean): Unit = db.settings().put(Setting(ARCHIVE_SETTING, on.toString()))

   public fun Library.archiveCapBytes(): Flow<Long> =
       db.settings().observe(ARCHIVE_CAP_SETTING).map { v -> v?.toLongOrNull()?.takeIf { it > 0 } ?: DEFAULT_ARCHIVE_CAP_BYTES }
   public suspend fun Library.setArchiveCapBytes(bytes: Long): Unit = db.settings().put(Setting(ARCHIVE_CAP_SETTING, bytes.toString()))

   public fun Library.archiveWifiOnly(): Flow<Boolean> = db.settings().observe(ARCHIVE_WIFI_ONLY_SETTING).map { it != "false" }
   public suspend fun Library.setArchiveWifiOnly(on: Boolean): Unit = db.settings().put(Setting(ARCHIVE_WIFI_ONLY_SETTING, on.toString()))

   public fun Library.archiveCardDone(): Flow<Boolean> = db.settings().observe(ARCHIVE_CARD_SETTING).map { it == "true" }
   public suspend fun Library.setArchiveCardDone(): Unit = db.settings().put(Setting(ARCHIVE_CARD_SETTING, "true"))

   /** Sets or clears "always archive" for a subscription; only items published after now are archived (grill §5). */
   public suspend fun Library.setAlwaysArchive(key: SubKey, on: Boolean): Unit =
       db.subscriptions().setAlwaysArchive(key.source, key.creatorId, if (on) clock() else null)
   ```
   (`encode()` and `decodeQuality` are in `core/src/commonMain/kotlin/player/Selection.kt`.)
10. Create `core/src/commonMain/kotlin/download/Metadata.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.download

   import io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry
   import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
   import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
   import kotlinx.serialization.builtins.ListSerializer
   import kotlinx.serialization.json.Json

   private val json = Json { ignoreUnknownKeys = true }

   public fun downloadKey(source: String, itemId: String): String = "$source/$itemId"
   public val DownloadEntry.key: String get() = downloadKey(source, itemId)

   public fun encodeDetail(d: Detail?): String? = d?.let { json.encodeToString(Detail.serializer(), it) }
   public fun decodeDetail(s: String?): Detail? = s?.let { runCatching { json.decodeFromString(Detail.serializer(), it) }.getOrNull() }
   public fun encodeSubtitles(l: List<Subtitle>): String? = if (l.isEmpty()) null else json.encodeToString(ListSerializer(Subtitle.serializer()), l)
   public fun decodeSubtitles(s: String?): List<Subtitle> =
       s?.let { runCatching { json.decodeFromString(ListSerializer(Subtitle.serializer()), it) }.getOrNull() }.orEmpty()
   ```
11. `core/src/commonTest/kotlin/library/MigrationTest.kt`: extract the file-building part of `v1To2KeepsData` into a helper and add a 2 → 3 test. Keep `v1To2KeepsData`'s assertions (it now migrates 1 → 2 → 3).
   ```kotlin
   // add imports: androidx.sqlite.SQLiteConnection
   private fun fileAt(version: Int, seed: SQLiteConnection.() -> Unit): File {
       val schema = Json.parseToJsonElement(File("schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/$version.json").readText())
           .jsonObject.getValue("database").jsonObject
       val file = File.createTempFile("tyba-v$version", ".db").also { it.delete() }
       BundledSQLiteDriver().open(file.path).apply {
           for (e in schema.getValue("entities").jsonArray) {
               val o = e.jsonObject
               val table = o.getValue("tableName").jsonPrimitive.content
               execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
               o["indices"]?.jsonArray?.forEach { execSQL(it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
           }
           schema.getValue("setupQueries").jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
           seed()
           execSQL("PRAGMA user_version = $version")
           close()
       }
       return file
   }

   @Test fun v2To3KeepsData() = runBlocking<Unit> {
       val file = fileAt(2) {
           execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'https://a/feed', 'A', 1)")
           execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('rss', 'i', 'PODCAST', 't', 'u', 5, 2, 0)")
       }
       val db = Room.databaseBuilder<TybaDatabase>(file.path).setDriver(BundledSQLiteDriver()).build()
       assertEquals(listOf<Long?>(null), db.subscriptions().list().map { it.alwaysArchiveSinceMillis })
       assertEquals(1, db.history().list().size)
       db.downloads().upsert(DownloadEntry("rss", "i", ContentType.PODCAST, "t", "u", kind = DownloadKind.ARCHIVE, createdAtMillis = 3))
       assertEquals(DownloadStatus.QUEUED, db.downloads().get("rss", "i")?.status)
       db.close()
       file.delete()
   }
   ```
   `v1To2KeepsData` becomes `fileAt(1) { execSQL("INSERT INTO subscriptions ...") }` followed by its existing open/assert lines.
12. Create `core/src/commonTest/kotlin/download/DownloadSettingsTest.kt` (package `io.gitlab.marcosfariasdev.tyba.core.download`, `runTest`, `testLibrary()` from `core/src/commonTest/kotlin/library/TestLibrary.kt`, `first()` on the flows):
   - `downloadQuality()` follows `setDefaultQuality(Quality.Max(720))` while unset, and `downloadQualityFollowsPlayback()` is true; after `setDownloadQuality(Quality.Auto)` it is `Auto` and follows = false; `setDownloadQuality(null)` follows again.
   - `archiveEnabled()` false by default, true after `setArchiveEnabled(true)`; `archiveCapBytes()` is `DEFAULT_ARCHIVE_CAP_BYTES` by default, then 5_000_000_000 after setting it; `archiveWifiOnly()` true by default, false after `setArchiveWifiOnly(false)`; `archiveCardDone()` false then true.
   - `setAlwaysArchive(SubKey("rss", "f"), true)` on an inserted subscription stores `clock()` (testLibrary's `now` = 1_000_000) in `alwaysArchiveSinceMillis`; `false` clears it.
   - `encodeDetail`/`decodeDetail` and `encodeSubtitles`/`decodeSubtitles` round-trip; `decodeDetail("garbage")` is null; `encodeSubtitles(emptyList())` is null.
13. Run `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest`. Room writes `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/3.json`; commit it (the next migration baseline). Do not edit `1.json` or `2.json`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :harness:test
test -f core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/3.json
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*MigrationTest*' --tests '*DownloadSettingsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :desktop:compileKotlinJvm :core:compileAndroidMain :ui:compileAndroidMain
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- Later plans rely on these exact names and signatures (`DownloadEntry`, `DownloadKind`, `DownloadStatus`, `DownloadDao`, `setAlwaysArchive`, `DownloadHost`, `DownloadLocation`, the settings accessors, `downloadKey`/`key`, the codecs); do not rename. Adding a query to `DownloadDao` later belongs to the plan that owns the matching logic and must not change the schema.
- `Subscription` gets a new last constructor parameter with a default, so positional calls in `Rss.kt`, `Imports.kt`, `Opml.kt`, `Backup.kt` keep compiling; check with the compile commands.
- WorkManager pulls `room-runtime` 2.7.0; Gradle resolves it to our 2.8.5. If `:android:assembleDebug` reports a duplicate-class or version clash, report it instead of pinning around it.
- `media3-muxer` and `work-runtime` are unused until 002.4 and 004.5; R8 is not exercised (debug only).
