---
id: 001.1
title: Player foundation - Gradle deps, segments API 1.1.0, history/queue schema v2, engine interface
wave: 001
depends_on: []
---

## Goal
Every shared change the player batch needs, so later waves never touch Gradle files, the extension API, the schema or the engine contract: Media3/mpv_kmp/Coil/BackHandler dependencies, extension API 1.1.0 with the `segments` capability (grill §5), Room schema v2 with `history` and `queue` tables (grill §2, §4) and an auto-migration, the `PlayItem` model, the `PlayerEngine` interface in `:core` and the `PlayerPlatform` interface in `:ui`.

## Scope
In: version catalog and module build files, `extension-api` models, `ExtensionRuntime.segments`, manifest check for `segmentSources`, harness `segments` call, entities/DAOs/database v2 + exported `2.json`, `PlayItem`, `Engine.kt`, `PlayerPlatform.kt`, test fake engine, tests, ADR 0002 addendum.
Not in: any player logic (selection, history rules, queue ops, segment fetching), engines, UI screens, wiring into `App`/`Main.kt`/`MainActivity.kt`. Do not change `App.kt`.

Checked on 2026-11-17 in a scratch copy of this repo with exactly the code below: `:core:jvmTest`, `:harness:test`, `:ui:compileKotlinJvm`, `:desktop:compileKotlinJvm`, `:ui:compileAndroidMain`, `:android:assembleDebug` green (plus throwaway probes using `ExoPlayer`, `MergingMediaSource`, `MediaSessionService`, `AndroidView`+`SurfaceView`, `LocalMpvPlayer`, `MpvComposeView`, `AsyncImage` and `androidx.compose.ui.backhandler.BackHandler`, which are not part of this plan). Versions: Media3 `1.11.1` (latest stable on Google Maven), mpv_kmp `0.1.0` (what the spike proved), JNA `5.19.1` (spike), Coil `3.6.3` (latest stable, KMP, `coil-network-ktor3` matches our Ktor 3), `org.jetbrains.compose.ui:ui-backhandler` at the Compose version (common `BackHandler` is not on `:ui`'s classpath without it).

## Files
- `gradle/libs.versions.toml`
- `android/build.gradle.kts`
- `desktop/build.gradle.kts`
- `ui/build.gradle.kts`
- `extension-api/src/commonMain/kotlin/Api.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonMain/kotlin/extension/Compat.kt`
- `harness/src/main/kotlin/Harness.kt`
- `harness/src/test/kotlin/HarnessTest.kt`
- `core/src/commonMain/kotlin/library/Entities.kt`
- `core/src/commonMain/kotlin/library/Database.kt`
- `core/src/commonMain/kotlin/library/HistoryDao.kt`
- `core/src/commonMain/kotlin/library/QueueDao.kt`
- `core/src/commonMain/kotlin/library/PlayItem.kt`
- `core/src/commonMain/kotlin/player/Engine.kt`
- `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/2.json` (generated)
- `core/src/commonTest/kotlin/player/FakeEngine.kt`
- `core/src/commonTest/kotlin/library/MigrationTest.kt`
- `core/src/commonTest/kotlin/extension/SegmentsApiTest.kt`
- `ui/src/commonMain/kotlin/player/PlayerPlatform.kt`
- `docs/adr/0002-extension-format.md`

## Steps
Repo conventions: source dirs omit the package prefix (`core/src/commonMain/kotlin/player/Engine.kt` has package `io.gitlab.marcosfariasdev.tyba.core.player`; `ui/src/commonMain/kotlin/player/X.kt` has package `io.gitlab.marcosfariasdev.tyba.ui.player`); explicit `public` everywhere in `:core` and `:extension-api`; `:ui` does not use explicit API. Run every gradle command as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...` (worktrees have no `local.properties`). Commit per step.

1. `gradle/libs.versions.toml`: add to `[versions]` (after `filekit`):
   ```toml
   media3 = "1.11.1"
   mpv-kmp = "0.1.0"
   jna = "5.19.1"
   coil = "3.6.3"
   ```
   Add to `[libraries]` (before `kotlin-test`):
   ```toml
   media3-exoplayer = { module = "androidx.media3:media3-exoplayer", version.ref = "media3" }
   media3-exoplayer-dash = { module = "androidx.media3:media3-exoplayer-dash", version.ref = "media3" }
   media3-exoplayer-hls = { module = "androidx.media3:media3-exoplayer-hls", version.ref = "media3" }
   media3-session = { module = "androidx.media3:media3-session", version.ref = "media3" }
   mpv-kmp-core = { module = "com.guyuuan.kmp.mpv:core", version.ref = "mpv-kmp" }
   mpv-kmp-compose = { module = "com.guyuuan.kmp.mpv:compose", version.ref = "mpv-kmp" }
   jna = { module = "net.java.dev.jna:jna", version.ref = "jna" }
   coil-compose = { module = "io.coil-kt.coil3:coil-compose", version.ref = "coil" }
   coil-network-ktor3 = { module = "io.coil-kt.coil3:coil-network-ktor3", version.ref = "coil" }
   compose-ui-backhandler = { module = "org.jetbrains.compose.ui:ui-backhandler", version.ref = "compose" }
   ```
2. `android/build.gradle.kts` `dependencies`: after `implementation(libs.androidx.activity.compose)` add `implementation(libs.media3.exoplayer)`, `implementation(libs.media3.exoplayer.dash)`, `implementation(libs.media3.exoplayer.hls)`, `implementation(libs.media3.session)`.
3. `desktop/build.gradle.kts` `sourceSets`: `jvmMain.dependencies` becomes
   ```kotlin
   jvmMain.dependencies {
       implementation(project(":ui"))
       implementation(compose.desktop.currentOs)
       // why: mpv_kmp's Gradle plugin only bundles host libmpv; the Flatpak builds libmpv into /app/lib instead.
       implementation(libs.mpv.kmp.core)
       implementation(libs.mpv.kmp.compose)
       implementation(libs.jna)
   }
   jvmTest.dependencies { implementation(libs.kotlin.test) }
   ```
   Leave the existing `jvmArgs(... "-Dmpv.kmp.native.dir=/app/lib")` and its comment as they are.
4. `ui/build.gradle.kts` `commonMain.dependencies`: add `implementation(libs.coil.compose)`, `implementation(libs.coil.network.ktor3)`, `implementation(libs.compose.ui.backhandler)`, and change `implementation(compose.foundation)` to `api(compose.foundation)` (why: `:android` and `:desktop` draw the video surface with `Box`/`Modifier` helpers and have no Compose foundation of their own; without it `:android` fails with "Unresolved reference 'foundation'").
5. `extension-api/src/commonMain/kotlin/Api.kt`:
   - `API_VERSION` becomes `"1.1.0"`.
   - `Capability`: add `@SerialName("segments") SEGMENTS,` after `LIVE`.
   - `Manifest`: add a last field `val segmentSources: List<String> = emptyList(),` (source ids whose items this extension has segments for).
   - Append:
   ```kotlin
   @Serializable
   public enum class SegmentCategory {
       @SerialName("sponsor") SPONSOR,
       @SerialName("intro") INTRO,
       @SerialName("outro") OUTRO,
       @SerialName("selfpromo") SELFPROMO,
       @SerialName("interaction") INTERACTION,
       @SerialName("preview") PREVIEW,
       @SerialName("filler") FILLER,
   }

   @Serializable
   public data class Segment(val startSeconds: Double, val endSeconds: Double, val category: SegmentCategory)
   ```
6. `core/src/commonMain/kotlin/extension/Runtime.kt`: import `io.gitlab.marcosfariasdev.tyba.extensionapi.Segment`; after `streams(...)` add
   ```kotlin
   public suspend fun segments(source: String, itemId: String, url: String): List<Segment> =
       call("segments", JsonPrimitive(source), JsonPrimitive(itemId), JsonPrimitive(url))
   ```
7. `core/src/commonMain/kotlin/extension/Compat.kt`: import `io.gitlab.marcosfariasdev.tyba.extensionapi.Capability`; at the end of `requireLoadable` add
   `if (Capability.SEGMENTS in m.capabilities && m.segmentSources.isEmpty()) throw ExtensionRejected("${m.id} lists no segmentSources")`.
8. `harness/src/main/kotlin/Harness.kt` `invoke`: after the `"streams"` branch add `"segments" -> json.encodeToJsonElement(segments(arg(0), arg(1), arg(2)))`.
9. `harness/src/test/kotlin/HarnessTest.kt`: add this test before `indexIsSignedAndVerifiable` (all imports already exist):
   ```kotlin
   @Test fun segmentsFixtureRecordsAndReplays() = runTest {
       val seg = VerifiedExtension(
           Manifest("test.segments", "Segments", "1.0.0", "1.1.0", listOf("example.org"), setOf(Capability.SEGMENTS), segmentSources = listOf("youtube")),
           """globalThis.extension = { async segments(source, itemId, url) {
               const r = await http.get("https://example.org/segments/" + itemId);
               return JSON.parse(r.body);
           } };""",
       )
       val body = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "[{\"startSeconds\":0,\"endSeconds\":12.5,\"category\":\"intro\"}]") }
       val rec = record(seg, "segments", listOf("youtube", "abc", "https://youtube.com/watch?v=abc"), body)
       assertEquals(1, rec.exchanges.size)
       replay(seg, json.decodeFromString(json.encodeToString(rec)))
   }
   ```
10. `core/src/commonMain/kotlin/library/Entities.kt`: insert before `public class Converters`:
   ```kotlin
   @Entity(tableName = "history", primaryKeys = ["source", "itemId"], indices = [Index("lastWatchedAtMillis")])
   public data class HistoryEntry(
       val source: String,
       val itemId: String,
       val type: ContentType,
       val title: String,
       val url: String,
       val creatorId: String? = null,
       val creatorName: String? = null,
       val thumbnail: String? = null,
       val positionMillis: Long = 0,
       val durationMillis: Long? = null,
       val lastWatchedAtMillis: Long,
       val finished: Boolean = false,
   )

   @Entity(tableName = "queue", indices = [Index("position")])
   public data class QueueEntry(
       @PrimaryKey(autoGenerate = true) val id: Long = 0,
       val position: Int,
       val source: String,
       val itemId: String,
       val type: ContentType,
       val title: String,
       val url: String,
       val creatorId: String? = null,
       val creatorName: String? = null,
       val thumbnail: String? = null,
       val durationSeconds: Long? = null,
   )
   ```
   History and queue rows carry their own display fields (no foreign key to `feed_items`): items stay playable after a feed refresh or an unsubscribe.
11. `core/src/commonMain/kotlin/library/Database.kt`: import `androidx.room.AutoMigration`; add `HistoryEntry::class, QueueEntry::class` to `entities`; `version = 2`; add `autoMigrations = [AutoMigration(from = 1, to = 2)]`; add DAO accessors `public abstract fun history(): HistoryDao` and `public abstract fun queue(): QueueDao`.
12. Create `core/src/commonMain/kotlin/library/HistoryDao.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.library

   import androidx.room.Dao
   import androidx.room.Insert
   import androidx.room.OnConflictStrategy
   import androidx.room.Query
   import androidx.room.Upsert
   import kotlinx.coroutines.flow.Flow

   @Dao
   public interface HistoryDao {
       @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC") public fun observe(): Flow<List<HistoryEntry>>
       @Query("SELECT * FROM history ORDER BY lastWatchedAtMillis DESC") public suspend fun list(): List<HistoryEntry>
       @Query("SELECT * FROM history WHERE source = :source AND itemId = :itemId") public suspend fun get(source: String, itemId: String): HistoryEntry?
       @Upsert public suspend fun upsert(entry: HistoryEntry)
       @Insert(onConflict = OnConflictStrategy.REPLACE) public suspend fun insertAll(entries: List<HistoryEntry>)
       @Query("DELETE FROM history WHERE source = :source AND itemId = :itemId") public suspend fun delete(source: String, itemId: String)
       @Query("DELETE FROM history") public suspend fun deleteAll()
   }
   ```
13. Create `core/src/commonMain/kotlin/library/QueueDao.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.library

   import androidx.room.Dao
   import androidx.room.Insert
   import androidx.room.Query
   import androidx.room.Update
   import kotlinx.coroutines.flow.Flow

   @Dao
   public interface QueueDao {
       @Query("SELECT * FROM queue ORDER BY position, id") public fun observe(): Flow<List<QueueEntry>>
       @Query("SELECT * FROM queue ORDER BY position, id") public suspend fun list(): List<QueueEntry>
       @Insert public suspend fun insert(entry: QueueEntry): Long
       @Update public suspend fun update(entries: List<QueueEntry>)
       @Query("DELETE FROM queue WHERE id = :id") public suspend fun delete(id: Long)
       @Query("DELETE FROM queue") public suspend fun deleteAll()
   }
   ```
14. Create `core/src/commonMain/kotlin/library/PlayItem.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.library

   import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

   /** What the player, history and queue pass around: enough to resolve streams and to draw a row. */
   public data class PlayItem(
       val source: String,
       val itemId: String,
       val type: ContentType,
       val title: String,
       val url: String,
       val creatorId: String? = null,
       val creatorName: String? = null,
       val thumbnail: String? = null,
       val durationSeconds: Long? = null,
   )

   public fun FeedItem.toPlayItem(): PlayItem =
       PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds)

   public fun HistoryEntry.toPlayItem(): PlayItem =
       PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationMillis?.let { it / 1000 })

   public fun QueueEntry.toPlayItem(): PlayItem =
       PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds)

   public fun PlayItem.toQueueEntry(position: Int): QueueEntry =
       QueueEntry(0, position, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds)
   ```
   For RSS items, `url` is the enclosure URL (see `Rss.kt`), so a podcast plays `url` directly.
15. Create `core/src/commonMain/kotlin/player/Engine.kt` exactly:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.player

   import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
   import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
   import kotlinx.coroutines.flow.Flow
   import kotlinx.coroutines.flow.StateFlow

   /** One thing to play. Built by the controller from an item's streams; engines only play it. */
   public data class MediaSource(
       /** Progressive file, HLS/DASH manifest, or the video-only stream when [audioUrl] is set. */
       val url: String,
       val kind: StreamKind,
       /** Separate audio stream joined with [url] (mpv: EDL, Media3: MergingMediaSource). */
       val audioUrl: String? = null,
       val headers: Map<String, String> = emptyMap(),
       /** Side-loaded subtitles; the engine adds them as selectable tracks, none selected. */
       val subtitles: List<Subtitle> = emptyList(),
       val live: Boolean = false,
       /** Cap for adaptive (HLS/DASH) renditions; null = Auto. */
       val maxHeight: Int? = null,
       /** Preferred audio language (BCP 47 primary tag) for manifests with several audio tracks. */
       val audioLanguage: String? = null,
       /** Play without video (the controller already picked an audio-only stream when there is one). */
       val audioOnly: Boolean = false,
       val startMillis: Long = 0,
       /** For the media notification and lock screen. */
       val title: String,
       val artist: String? = null,
       val artworkUrl: String? = null,
   )

   /** An audio or subtitle track the engine can select. [id] is engine-specific. */
   public data class Track(val id: String, val label: String?, val language: String?)

   public data class PlaybackStats(
       val width: Int? = null,
       val height: Int? = null,
       val videoCodec: String? = null,
       val audioCodec: String? = null,
       val fps: Double? = null,
       val droppedFrames: Long? = null,
       val bufferMillis: Long? = null,
       val bitrate: Long? = null,
       /** e.g. "dash", "hls", "progressive", "video+audio". */
       val streamKind: String? = null,
   )

   public data class EngineState(
       val loaded: Boolean = false,
       val positionMillis: Long = 0,
       /** For live: the end of the seekable window. */
       val durationMillis: Long? = null,
       val bufferedMillis: Long = 0,
       val playing: Boolean = false,
       val buffering: Boolean = false,
       val ended: Boolean = false,
       val error: String? = null,
       val speed: Float = 1f,
       /** 0..1 */
       val volume: Float = 1f,
       val muted: Boolean = false,
       val live: Boolean = false,
       /** Start of the seekable window for live (DVR); 0 for on-demand. */
       val seekableStartMillis: Long = 0,
       val atLiveEdge: Boolean = false,
       /** Heights of the adaptive renditions the engine found (empty for non-adaptive sources). */
       val videoHeights: List<Int> = emptyList(),
       val audioTracks: List<Track> = emptyList(),
       val selectedAudio: String? = null,
       val subtitleTracks: List<Track> = emptyList(),
       val selectedSubtitle: String? = null,
       val stats: PlaybackStats = PlaybackStats(),
   )

   public sealed interface EngineEvent {
       /** Playback reached the end of an on-demand source. */
       public data object Ended : EngineEvent
       /** Next/previous pressed outside the app (notification, lock screen, media keys). */
       public data object NextRequested : EngineEvent
       public data object PreviousRequested : EngineEvent
   }

   /** The platform player: Media3 on Android, libmpv on desktop. All calls are made from the main thread. */
   public interface PlayerEngine {
       public val state: StateFlow<EngineState>
       public val events: Flow<EngineEvent>
       public fun load(source: MediaSource)
       public fun play()
       public fun pause()
       /** Unloads the source; state goes back to `EngineState()`. */
       public fun stop()
       public fun seekTo(millis: Long)
       public fun seekToLiveEdge()
       public fun setSpeed(speed: Float)
       public fun setVolume(volume: Float)
       public fun setMuted(muted: Boolean)
       /** Changes the adaptive cap without reloading; null = Auto. */
       public fun setMaxHeight(height: Int?)
       public fun selectAudio(trackId: String)
       /** null turns subtitles off. */
       public fun selectSubtitle(trackId: String?)
       /** One frame forward or back; only while paused. */
       public fun frameStep(forward: Boolean)
       /** Enables the notification's next/previous buttons. */
       public fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean)
       public fun release()
   }
   ```
16. Create `core/src/commonTest/kotlin/player/FakeEngine.kt` (later plans' tests use it; note the property is `cap`, because a `var maxHeight` clashes with `setMaxHeight` on the JVM):
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.player

   import kotlinx.coroutines.flow.MutableSharedFlow
   import kotlinx.coroutines.flow.MutableStateFlow
   import kotlinx.coroutines.flow.update

   /** Records calls and lets tests drive [state] and [events]. */
   internal class FakeEngine : PlayerEngine {
       override val state = MutableStateFlow(EngineState())
       override val events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 16)
       val loaded = mutableListOf<MediaSource>()
       val seeks = mutableListOf<Long>()
       var cap: Int? = null
       var navigation: Pair<Boolean, Boolean> = false to false

       override fun load(source: MediaSource) {
           loaded += source
           state.value = EngineState(loaded = true, positionMillis = source.startMillis, live = source.live)
       }
       override fun play() = state.update { it.copy(playing = true) }
       override fun pause() = state.update { it.copy(playing = false) }
       override fun stop() { state.value = EngineState() }
       override fun seekTo(millis: Long) { seeks += millis; state.update { it.copy(positionMillis = millis) } }
       override fun seekToLiveEdge() = state.update { it.copy(atLiveEdge = true) }
       override fun setSpeed(speed: Float) = state.update { it.copy(speed = speed) }
       override fun setVolume(volume: Float) = state.update { it.copy(volume = volume) }
       override fun setMuted(muted: Boolean) = state.update { it.copy(muted = muted) }
       override fun setMaxHeight(height: Int?) { cap = height }
       override fun selectAudio(trackId: String) = state.update { it.copy(selectedAudio = trackId) }
       override fun selectSubtitle(trackId: String?) = state.update { it.copy(selectedSubtitle = trackId) }
       override fun frameStep(forward: Boolean) {}
       override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) { navigation = hasPrevious to hasNext }
       override fun release() {}
   }
   ```
17. Create `core/src/commonTest/kotlin/library/MigrationTest.kt` (builds a real v1 file from the exported `1.json`, then opens it with the v2 database):
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.library

   import androidx.room.Room
   import androidx.sqlite.driver.bundled.BundledSQLiteDriver
   import androidx.sqlite.execSQL
   import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
   import kotlinx.coroutines.runBlocking
   import kotlinx.serialization.json.Json
   import kotlinx.serialization.json.jsonArray
   import kotlinx.serialization.json.jsonObject
   import kotlinx.serialization.json.jsonPrimitive
   import java.io.File
   import kotlin.test.Test
   import kotlin.test.assertEquals

   class MigrationTest {
       // why: builds a real v1 file from the exported schema, so the 1 -> 2 auto-migration runs on existing users' data
       @Test fun v1To2KeepsData() = runBlocking<Unit> {
           val schema = Json.parseToJsonElement(File("schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/1.json").readText())
               .jsonObject.getValue("database").jsonObject
           val file = File.createTempFile("tyba-v1", ".db").also { it.delete() }
           BundledSQLiteDriver().open(file.path).apply {
               for (e in schema.getValue("entities").jsonArray) {
                   val o = e.jsonObject
                   val table = o.getValue("tableName").jsonPrimitive.content
                   execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                   o["indices"]?.jsonArray?.forEach { execSQL(it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
               }
               schema.getValue("setupQueries").jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
               execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'https://a/feed', 'A', 1)")
               execSQL("PRAGMA user_version = 1")
               close()
           }
           val db = Room.databaseBuilder<TybaDatabase>(file.path).setDriver(BundledSQLiteDriver()).build()
           assertEquals(listOf("A"), db.subscriptions().list().map { it.name })
           db.history().upsert(HistoryEntry("rss", "i", ContentType.PODCAST, "t", "u", lastWatchedAtMillis = 2))
           assertEquals(1, db.history().list().size)
           db.close()
           file.delete()
       }
   }
   ```
18. Create `core/src/commonTest/kotlin/extension/SegmentsApiTest.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.core.extension

   import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
   import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
   import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
   import kotlinx.coroutines.test.runTest
   import kotlin.test.Test
   import kotlin.test.assertEquals
   import kotlin.test.assertFailsWith

   class SegmentsApiTest {
       private val m = manifest().copy(capabilities = setOf(Capability.SEGMENTS), segmentSources = listOf("youtube"))

       @Test fun manifestNeedsSegmentSources() {
           requireLoadable(m)
           assertFailsWith<ExtensionRejected> { requireLoadable(m.copy(segmentSources = emptyList())) }
           assertFailsWith<ExtensionRejected> { requireLoadable(m.copy(minApi = "1.2.0")) }
       }

       @Test fun runtimeCallsSegments() = runTest {
           val code = """globalThis.extension = { segments(source, itemId, url) {
               return [{ startSeconds: 1.5, endSeconds: 9, category: "sponsor" }, { startSeconds: 20, endSeconds: 30, category: source === "youtube" ? "intro" : "outro" }];
           } };"""
           val rt = ExtensionRuntime.load(VerifiedExtension(m, code), { error("no http") }, MemoryStore())
           rt.use {
               assertEquals(
                   listOf(Segment(1.5, 9.0, SegmentCategory.SPONSOR), Segment(20.0, 30.0, SegmentCategory.INTRO)),
                   it.segments("youtube", "abc", "https://youtube.com/watch?v=abc"),
               )
           }
       }
   }
   ```
19. Create `ui/src/commonMain/kotlin/player/PlayerPlatform.kt`:
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.ui.player

   import androidx.compose.runtime.Composable
   import androidx.compose.ui.Modifier
   import io.gitlab.marcosfariasdev.tyba.core.player.PlayerEngine
   import kotlinx.coroutines.flow.StateFlow

   /** What each app module provides to the shared player UI. One instance per process. */
   interface PlayerPlatform {
       val engine: PlayerEngine

       /** Draws the current video, letterboxed to its aspect ratio. Keep at most one on screen. */
       @Composable
       fun VideoSurface(modifier: Modifier)

       /** Desktop: the window's fullscreen placement. Android: landscape immersive. */
       val fullscreen: StateFlow<Boolean>
       fun setFullscreen(on: Boolean)

       /** Always false on desktop. */
       val inPictureInPicture: StateFlow<Boolean>

       /** Saves the current video frame; returns where it went (shown to the user) or null on failure. */
       suspend fun screenshot(): String?
   }
   ```
20. `docs/adr/0002-extension-format.md`: after the "Bundle contract (v1.0.0 …)" section add a section `## API 1.1.0 (additive)` with three bullets: capability `segments` and manifest field `segmentSources` (source ids it covers; required when `segments` is declared); the bundle may implement `segments(source, itemId, url)` returning `[{startSeconds, endSeconds, category}]` with category one of sponsor, intro, outro, selfpromo, interaction, preview, filler; 1.0.0 extensions still load (minor bump).
21. Run `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest`. Room writes `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/2.json`; commit it (it is the next migration baseline). Do not edit `1.json`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :harness:test
test -f core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/2.json
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :desktop:compileKotlinJvm :core:compileAndroidMain :ui:compileAndroidMain
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- Later plans rely on these exact names and signatures (`PlayItem`, `HistoryEntry`, `QueueEntry`, `MediaSource`, `EngineState`, `PlayerEngine`, `PlayerPlatform`, `FakeEngine`); do not rename. Adding a query to `HistoryDao`/`QueueDao` later belongs to the plan that owns the matching logic file, and must not change the schema.
- An unknown segment category from an extension fails decoding of the whole call (`ExtensionRejected`); callers treat that as "no segments".
- The Media3 dependencies are unused until 002.6; R8 is not exercised (debug only).
