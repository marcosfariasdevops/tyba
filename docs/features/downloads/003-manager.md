---
id: 003.1
title: Download manager (queue, retries, eviction, always-archive, move) + playback watcher + app wiring
wave: 003
depends_on: [002.1, 002.2, 002.3, 002.4, 002.5, 002.6]
---

## Goal
One `DownloadManager` per process in `:core` that turns queued rows into files: resolves streams, picks what to fetch, fetches with the extension's headers, muxes or saves manifests through the platform host, writes sidecar subtitles and metadata, retries 3 times with backoff, runs 2 at once, keeps archive downloads on Wi-Fi by default, evicts archive files before each new archive download, queues "always archive" items from the feed, and moves the folder (grill §1–§9, assumptions). A watcher fires the 30 s archive rule from the player (grill §4). Desktop and Android create the manager at startup and hand it to the UI through `PlayerUi`.

## Scope
In: `Manager.kt`, `Watcher.kt`, a fake host and tests, `PlayerUi.downloads`, desktop `Main.kt`, Android `AndroidDownloads.kt` (process singletons) and `MainActivity.kt`.
Not in: any UI that shows or starts downloads (wave 004), the Android WorkManager worker and notification (004.5: downloads run in-process while the app lives until then), changes to the wave 002 files.

## Files
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonMain/kotlin/download/Watcher.kt`
- `core/src/commonTest/kotlin/download/FakeHost.kt`
- `core/src/commonTest/kotlin/download/ManagerTest.kt`
- `ui/src/commonMain/kotlin/player/PlayerUi.kt`
- `desktop/src/jvmMain/kotlin/Main.kt`
- `android/src/main/kotlin/download/AndroidDownloads.kt`
- `android/src/main/kotlin/MainActivity.kt`

## Steps
Context (merged before this wave), read these files before starting:
- 001.1: `library/Entities.kt` (`DownloadEntry`, `DownloadKind`, `DownloadStatus`, `Subscription.alwaysArchiveSinceMillis`), `library/DownloadDao.kt`, `library/PlayItem.kt` (`toDownloadEntry`, `DownloadEntry.toPlayItem`), `download/Host.kt` (`DownloadHost`, `DownloadLocation`), `download/DownloadSettings.kt` (`downloadQuality()`, `archiveEnabled()`, `archiveCapBytes()`, `archiveWifiOnly()`, `DOWNLOAD_LOCATION_SETTING`), `download/Metadata.kt` (`key`, `downloadKey`, `encodeDetail`, `encodeSubtitles`, `decodeSubtitles`).
- 002.1 `download/Choice.kt` (`chooseDownload`, `DownloadChoice`, `fileExtension`, `pickSubtitles`), `download/Fetch.kt` (`fetchTo`). 002.2 `download/Rules.kt` (`nextStatus`, `DownloadEvent`, `retryDelayMillis`, `MAX_RETRIES`, `MAX_PARALLEL_DOWNLOADS`, `ArchiveTrigger`, `evictionPlan`, `alwaysArchiveCandidates`). 002.3 `desktop/src/jvmMain/kotlin/download/DesktopDownloadHost.kt` (`DesktopDownloadHost(dataDir)`). 002.4 `android/src/main/kotlin/download/AndroidDownloadHost.kt` (`AndroidDownloadHost(context)`). 002.6 `download/Offline.kt`.
- Existing: `Library.openRuntime(id)` (`extension/Repos.kt`), `podcastStreams`, `pickAudioLanguage`, `audioLanguagesOf`, `Quality` (`player/Selection.kt`), `PlayerController.nowPlaying`/`engine` (`player/Controller.kt`), `FakeEngine` (`core/src/commonTest/kotlin/player/FakeEngine.kt`), `testLibrary()` and the `until {}` helper pattern in `ControllerTest.kt`.

Conventions: core files in package `io.gitlab.marcosfariasdev.tyba.core.download`, explicit `public`; `:ui` has no explicit API. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Manager.kt`:
   ```kotlin
   /** Stored in DownloadEntry.error when nothing downloadable exists (live, or manifest-only without ffmpeg); the UI shows "Download unavailable". */
   public const val UNAVAILABLE_ERROR: String = "unavailable"

   public class DownloadManager(
       private val library: Library,
       private val host: DownloadHost,
       /** No request timeout on purpose: downloads run for minutes. */
       private val http: HttpClient = HttpClient(),
       private val scope: CoroutineScope = library.scope,
       private val systemLanguage: () -> String = { java.util.Locale.getDefault().language },
       /** Detail + streams for an item; tests replace it. */
       internal val resolve: suspend (PlayItem) -> Pair<Detail?, Streams> = { library.resolveForDownload(it) },
   ) {
       public fun downloads(): Flow<List<DownloadEntry>> = library.db.downloads().observe()
       public val supportsManifests: Boolean get() = host.supportsManifests
       public fun locations(): List<DownloadLocation> = host.locations()
       public suspend fun currentLocation(): DownloadLocation
       /** True while at least one download runs (004.5 keeps an Android foreground worker alive on it). */
       public val busy: StateFlow<Boolean>

       /** Manual download (grill §2): height from downloadQuality(); an archived row becomes manual (never evicted); live is ignored. */
       public suspend fun download(item: PlayItem, audioOnly: Boolean = false)
       /** Archive download (30 s rule, always-archive): no-op for live or when a row exists. Works with the toggle off. */
       public suspend fun archive(item: PlayItem, height: Int?, audioOnly: Boolean)
       /** The 30 s rule: archive() only when "Archive as you go" is on (grill §4). */
       public suspend fun archiveWatched(item: PlayItem, height: Int?, audioOnly: Boolean)
       public suspend fun pause(source: String, itemId: String)
       /** Resume, Retry and "Download again" (PAUSED, FAILED, MISSING -> QUEUED, attempts reset). */
       public suspend fun resume(source: String, itemId: String)
       /** Stops and forgets an unfinished download, deleting its temp files. */
       public suspend fun cancel(source: String, itemId: String)
       /** Deletes the row, its file, sidecars and temp files (assumptions: deleting a download removes its file). */
       public suspend fun delete(source: String, itemId: String)
       public suspend fun setPinned(source: String, itemId: String, pinned: Boolean)
       /** Copies every finished file (and sidecars) to [to], updates paths, deletes the old copies, then stores the choice (grill §7). */
       public suspend fun moveTo(to: DownloadLocation)
       /** Once per process: RUNNING rows -> QUEUED (RELAUNCH), DONE rows whose file is gone -> MISSING, start the runner, queue always-archive items whenever the feed changes. Idempotent. */
       public fun start()
       /** Re-check the queue now (new row, network change). */
       public fun kick()

       internal suspend fun runNext(): Boolean       // picks one runnable row, processes it inline; false when none (tests)
       internal suspend fun queueAlwaysArchive()     // archive() every alwaysArchiveCandidates item
   }

   internal suspend fun Library.resolveForDownload(item: PlayItem): Pair<Detail?, Streams> =
       if (item.source == RSS_SOURCE) null to podcastStreams(item)
       else (openRuntime(item.source) ?: throw IllegalStateException("No extension for ${item.source}"))
           .use { rt -> runCatching { rt.detail(item.itemId) }.getOrNull() to rt.streams(item.itemId) }
   ```
   Behaviour:
   - Rows are the queue (the DB is the source of truth; the UI observes `downloads()`). Write whole rows with `upsert`, progress with `setProgress` at most every 500 ms of `library.clock()`.
   - `download()`: LIVE → return. Existing row: ARCHIVE → `kind = MANUAL` (keep the file/progress); FAILED/MISSING → requeue as `resume()` does; otherwise nothing. No row → insert `item.toDownloadEntry(MANUAL, audioOnly, (downloadQuality().first() as? Quality.Max)?.height, clock())`. Then `kick()`.
   - `archive()`: LIVE or existing row → return; insert `toDownloadEntry(ARCHIVE, audioOnly, height, clock())`; `kick()`. `archiveWatched()`: return unless `archiveEnabled().first()`.
   - Runnable row: `status == QUEUED && retryAtMillis <= clock()`, not already running, and not `(kind == ARCHIVE && archiveWifiOnly().first() && !host.unmetered())` (grill §8; manual downloads use any network). Oldest `createdAtMillis` first.
   - Runner (`start()`): `MAX_PARALLEL_DOWNLOADS` slots. A loop on `scope`: under a `Mutex`, fill free slots with runnable rows (mark RUNNING, `scope.launch(start = CoroutineStart.LAZY) { process(e) }`, store the job by key, then `start()` it, so a fast job cannot finish before it is registered); a job's `finally` removes itself under the mutex, updates `busy`, and `kick()`s. Between fills wait for `kick()` (a `Channel<Unit>(Channel.CONFLATED)`) or 30 s (`withTimeoutOrNull`), so backoff retries wake up. `start()` also launches `library.db.feed().observe().collect { queueAlwaysArchive() }` (a feed refresh queues the new items, grill §5).
   - `process(e)` (also what `runNext()` calls inline after marking RUNNING):
     1. `dir = File(currentLocation().path).apply { mkdirs() }`; `base = fileBase(e)` = the title with characters outside `[\p{L}\p{N} ._-]` replaced by `_`, trimmed, at most 80 chars, plus `" [" + first 8 hex of SHA-1(e.key) + "]"` (stable and unique per item).
     2. ARCHIVE: delete every entry in `evictionPlan(dao.list(), lastWatched, archiveCapBytes().first())` (lastWatched = `db.history().list()` as `downloadKey -> lastWatchedAtMillis`) via the same code as `delete()` (grill §6: before each new archive download).
     3. `(detail, streams) = resolve(e.toPlayItem())`; `choice = chooseDownload(streams, e.type, e.height, e.audioOnly, pickAudioLanguage(audioLanguagesOf(streams), systemLanguage()), host.supportsManifests)`.
     4. `Unavailable` → row FAILED, `error = UNAVAILABLE_ERROR`, `attempts = MAX_RETRIES + 1` (no retry); done.
     5. Fetch with `streams.playerHeaders` into temp names next to the final file (assumptions): `Single` → `fetchTo(http, url, headers, File(dir, "$base.part"))`, final ext `fileExtension(stream)`; `Separate` → `$base.video.part` and `$base.audio.part` (progress = their sum; total = sum when both known), then `host.mux(video, audio, File(dir, "$base.part"))`, delete both parts, final ext `host.muxExtension`; `Manifest` → `host.fetchManifest(url, headers, maxHeight, e.audioOnly, File(dir, "$base.part"), onProgress)`, final ext `host.muxExtension`.
     6. Sidecars (grill §9): for each `pickSubtitles(streams.subtitles, systemLanguage())` fetch to `"$base.${language}.${suffix}"` (suffix from the URL path, 2–4 letters/digits, else `vtt`); a failing subtitle is skipped. Store them with `encodeSubtitles` (url = absolute local path, language/label kept).
     7. Rename `$base.part` to `$base.$ext` (delete an existing target first). Only if the row is still RUNNING (re-read it; a cancel or delete meanwhile → delete the produced files instead), upsert DONE with `path`, `sizeBytes = file.length()`, `completedAtMillis = clock()`, `detailJson = encodeDetail(detail)`, `subtitlesJson`, `error = null`.
     8. Any exception except `CancellationException`: `attempts + 1`; `nextStatus(RUNNING, FAIL, attempts)` → QUEUED with `retryAtMillis = clock() + retryDelayMillis(attempts)`, or FAILED with `error = message`. Keep the `.part` files (the next attempt resumes via Range). Cancellation (pause, cancel, move) rethrows without touching the row.
   - `pause()`: QUEUED/RUNNING → PAUSED (upsert first), then cancel its job. Temp files stay for resume. `resume()`: PAUSED/FAILED/MISSING → QUEUED with `attempts = 0, retryAtMillis = 0, error = null`; `kick()`. `cancel()`: cancel the job, delete `$base.part`, `$base.video.part`, `$base.audio.part`, delete the row. `delete()`: cancel the job, delete the file at `path`, the sidecars from `subtitlesJson`, the temp files, then the row. `setPinned()`: upsert `pinned`.
   - `currentLocation()`: the `host.locations()` entry whose path equals the `DOWNLOAD_LOCATION_SETTING` value, else the first (a removed SD card falls back to app storage).
   - `moveTo(to)`: no-op when it is the current one. Cancel running jobs and set their rows back to QUEUED; for each DONE row copy its file and sidecars into `to.path` (`File.copyTo(overwrite = true)`), upsert the new `path`/`subtitlesJson`, delete the old files; then store `DOWNLOAD_LOCATION_SETTING = to.path` and `kick()`. A copy failure throws (rows already moved keep their new paths). Remaining temp files in the old folder are deleted.
   - `queueAlwaysArchive()`: `alwaysArchiveCandidates(db.subscriptions().list(), db.feed().observe().first(), dao.list().map { it.key }.toSet())` → `archive(it.toPlayItem(), (downloadQuality().first() as? Quality.Max)?.height, audioOnly = false)`.
2. `Watcher.kt`:
   ```kotlin
   /** The 30 s archive rule (grill §4): accumulated playing time of the current item, once per item, at the height being played. */
   public fun DownloadManager.watchPlayback(controller: PlayerController, scope: CoroutineScope, clock: () -> Long)
   ```
   Launch on `scope`: `combine(controller.nowPlaying, controller.engine.state, ::Pair).collect`. Reset an `ArchiveTrigger` whenever `nowPlaying.item` changes. Feed it `trigger.onState(s.playing && !s.buffering, clock())` only while `np != null && !np.loading && np.error == null && !np.live && !np.offline`; when it returns true launch `archiveWatched(np.item, s.stats.height ?: (np.quality as? Quality.Max)?.height, np.audioOnly)` (with "Auto", `stats.height` is the current height; audio-only mode archives audio only). Live and downloaded items are skipped here and by `archive()`.
3. `FakeHost.kt` (commonTest, `internal class FakeHost(val dir: File, override val supportsManifests: Boolean = false) : DownloadHost`): `var metered = false`; `locations()` = `[DownloadLocation(File(dir, "a").path), DownloadLocation(File(dir, "b").path, "SD")]`; `unmetered() = !metered`; `muxExtension = "mkv"`; `mux` writes `video.readBytes() + audio.readBytes()` to `out` and records the call; `fetchManifest` writes `"manifest:$url:$maxHeight:$audioOnly"` and records it.
4. `ManagerTest.kt` (`runTest`; a `Library` with a mutable clock like `BackupTest.autoBackup`: `var now = 1_000_000L`, `Library(Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(), scope = CoroutineScope(Dispatchers.Unconfined), clock = { now })`; `HttpClient(MockEngine { ... })` serving fixed bytes per URL and recording requests; `resolve` replaced per test; drive with `runNext()` and `queueAlwaysArchive()` directly, temp dir via `Files.createTempDirectory`):
   - manual progressive: `Streams([progressive 720 "https://m/v.mp4" video/mp4], playerHeaders = {Referer: r})` → `download(item)`; `runNext()` true; row DONE, `path` ends `.mp4` under location `a`, file bytes equal, `sizeBytes` right, `detailJson` decodes to the resolved detail, the request carried `Referer: r`, no `.part` left; next `runNext()` false.
   - separate A/V (video-only 1080 + audio-only) → `.mkv`, FakeHost recorded one mux, no temp parts left.
   - manifest-only with `supportsManifests = false` → FAILED, `error == UNAVAILABLE_ERROR`, `runNext()` false; with `supportsManifests = true` → DONE `.mkv` and the fake saw `maxHeight` from the download quality.
   - retries: the mock answers 500 → after each `runNext()` the row is QUEUED with `attempts` 1, 2, 3 and `retryAtMillis = now + 30 s / 60 s / 120 s`; `runNext()` is false until `now` passes `retryAtMillis`; the 4th failure → FAILED with an error. `resume()` → QUEUED, attempts 0, then DONE once the mock answers 200.
   - pause/resume: `pause()` on a QUEUED row → PAUSED and `runNext()` false; `resume()` → `runNext()` → DONE.
   - Wi-Fi only: an ARCHIVE row with `host.metered = true` is not runnable while a MANUAL row is; `setArchiveWifiOnly(false)` makes it runnable.
   - eviction: `setArchiveCapBytes(100)`; two DONE archive rows of 60 B with real files (completed at 1 and 2, no history), one 500 B manual DONE row, one pinned 500 B archive row; `archive(new)` + `runNext()` → the completed-at-1 row and its file are gone, the rest stay.
   - `archiveWatched()` with the toggle off → no row; on → ARCHIVE row with the given height and `audioOnly`; a LIVE item → no row; `download()` on that ARCHIVE row → `kind == MANUAL`.
   - always archive: subscription flagged since 1000, feed items published 2000 (VIDEO) and 500 → `queueAlwaysArchive()` → exactly one ARCHIVE row (the 2000 one).
   - subtitles: streams with subtitles `en` (first) and `de`, `systemLanguage = { "de" }` → two sidecars next to the file, `subtitlesJson` lists both local paths; `delete()` removes the file, both sidecars and the row; `cancel()` on a QUEUED row with a `.part` file removes the part and the row.
   - `moveTo(locations()[1])` → file now under `b`, old file gone, `currentLocation()` is `b`.
   - `start()`: a row left RUNNING (as after a crash) is reset and eventually DONE (`until {}` on real time, like `ControllerTest`), and a DONE row whose file is missing becomes MISSING.
   - watcher: `PlayerController(lib, FakeEngine(), backgroundScope)`, `watchPlayback(controller, backgroundScope) { now }`, archive toggle on; `controller.play(rss item)`; push 31 engine states `EngineState(loaded = true, playing = true, positionMillis = i * 1000L, stats = PlaybackStats(height = 480))` advancing `now` by 1 s each → `until { row exists }`, row ARCHIVE with `height = 480`; a second identical run on the same item adds nothing.
5. `ui/src/commonMain/kotlin/player/PlayerUi.kt`: add a last constructor property `val downloads: DownloadManager` (import `io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager`). Wave 004 UI reads `LocalPlayerUi.current.downloads`.
6. `desktop/src/jvmMain/kotlin/Main.kt`:
   ```kotlin
   val library = openLibrary(desktopDataDir())
   val scope = MainScope()
   var windowState: WindowState? = null
   val platform = DesktopPlayerPlatform(scope) { windowState }
   val controller = PlayerController(library, platform.engine, scope)
   // why: in-process queue while the app is open; unfinished rows resume at the next launch (grill §8)
   val downloads = DownloadManager(library, DesktopDownloadHost(desktopDataDir())).apply { start(); watchPlayback(controller, scope, library.clock) }
   val player = PlayerUi(library, controller, platform, downloads)
   ```
   (the `application { ... }` block stays as is).
7. `android/src/main/kotlin/download/AndroidDownloads.kt`:
   ```kotlin
   /** Process singletons shared by the activity and (004.5) the download worker. */
   object AndroidDownloads {
       private var library: Library? = null
       private var manager: DownloadManager? = null
       @Synchronized fun library(context: Context): Library = library ?: openLibrary(context.applicationContext).also { library = it }
       @Synchronized fun get(context: Context): DownloadManager = manager ?: DownloadManager(library(context), AndroidDownloadHost(context.applicationContext)).also {
           manager = it
           it.start()
           // why: Wi-Fi-only archives wait for an unmetered network; re-check on every change
           context.applicationContext.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
               override fun onAvailable(network: Network) = it.kick()
               override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = it.kick()
           })
       }
   }
   ```
8. `android/src/main/kotlin/MainActivity.kt`: drop the file-level `library` var; `val lib = AndroidDownloads.library(applicationContext)`; when creating the process-level `player` (once): `val downloads = AndroidDownloads.get(applicationContext)`, `val controller = PlayerController(lib, platform.engine, MainScope())`, `downloads.watchPlayback(controller, MainScope(), lib.clock)`, `PlayerUi(lib, controller, platform, downloads)`. `platform.attach(this)` and `setContent { App(lib, p) }` stay.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ManagerTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:jvmTest
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- Wave 004 relies on these names: `DownloadManager` and its public members, `UNAVAILABLE_ERROR`, `PlayerUi.downloads`, `AndroidDownloads.get/library`, `watchPlayback`. Do not rename.
- Room flows run on IO; tests that use `start()` or the watcher must wait on real time (`until {}`), the rest call `runNext()` directly.
- A pause racing a finished download: the final write checks the row is still RUNNING; a cancel or delete meanwhile wins and the file is removed.
- Eviction runs before an archive download with the incoming size unknown, so the cap can be exceeded by one item until the next archive download.
- Until 004.5, Android downloads only run while the process is alive (no foreground worker yet).
