---
id: 002.6
title: Offline playback - items with a local file play it without detail/streams calls
wave: 002
depends_on: [001.1]
---

## Goal
Grill §9: an item with a finished download always plays the file through the same engine, without calling the extension's `detail`/`streams`; title, chapters and description come from the stored metadata, and the sidecar subtitles are offered as tracks. ADR 0004: archived items play offline through the same player path as downloads.

## Scope
In: `download/Offline.kt` (local lookup), `PlayerController.start` uses it, `NowPlaying.offline`, controller tests.
Not in: the downloader (003.1), the 30 s trigger (003.1's watcher), UI badges (004.x). Android's engine learns to open local paths in 002.4; mpv already opens paths.

## Files
- `core/src/commonMain/kotlin/download/Offline.kt`
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`

## Steps
Context (merged in 001.1): `DownloadEntry` (`status`, `path`, `audioOnly`, `detailJson`, `subtitlesJson`) and `DownloadDao.get(source, itemId)` in `core/src/commonMain/kotlin/library/`; `decodeDetail`, `decodeSubtitles` in `core/src/commonMain/kotlin/download/Metadata.kt`. Read `Controller.kt` and `ControllerTest.kt` in full first (`start()` resolves RSS via `podcastStreams`, extensions via `library.openRuntime(...)`, segments via `fetchSegments`, then `buildSource` + `engine.load`). Package of `Offline.kt`: `io.gitlab.marcosfariasdev.tyba.core.download`, explicit `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Offline.kt`:
   ```kotlin
   public data class LocalMedia(val path: String, val audioOnly: Boolean, val detail: Detail?, val subtitles: List<Subtitle>)

   /** The finished download of an item, when its file is still on disk; sidecar subtitles whose file is gone are dropped. */
   public suspend fun Library.localMedia(source: String, itemId: String): LocalMedia? {
       val e = db.downloads().get(source, itemId) ?: return null
       val path = e.path ?: return null
       if (e.status != DownloadStatus.DONE || !File(path).exists()) return null
       return LocalMedia(path, e.audioOnly, decodeDetail(e.detailJson), decodeSubtitles(e.subtitlesJson).filter { File(it.url).exists() })
   }
   ```
2. `Controller.kt`:
   - `NowPlaying`: add a last field `val offline: Boolean = false` (playing a local file).
   - `start()`: before the `coroutineScope { ... }` resolve, `val local = library.localMedia(item.source, item.itemId)`. Inside it, a first branch: `local != null` → `Triple(local.detail, Streams(listOf(Stream(local.path, StreamKind.PROGRESSIVE)), local.subtitles), seg.await())`, no runtime opened. Segments still come from `fetchSegments` (another extension; failures already yield none). Then `audioOnly = local?.audioOnly == true || <the setting>`, and the final `NowPlaying(...)` gets `offline = local != null`. Live never has a local file (live is never downloaded). Everything else (resume, history, speed, queue, `reload()` on quality/audio changes) works unchanged because `streams` holds the single local stream.
3. `ControllerTest.kt`, two tests (reuse `setup()`):
   - `playsLocalFileWithoutExtension`: temp file `v.mp4` and sidecar `v.en.vtt`; insert `DownloadEntry(source = "ext.none", itemId = "v1", type = VIDEO, title = "T", url = "https://e/v1", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = file.path, detailJson = encodeDetail(Detail(Item("v1", ContentType.VIDEO, "D", "https://e/v1"), description = "desc", chapters = listOf(Chapter("Ch", 0.0)))), subtitlesJson = encodeSubtitles(listOf(Subtitle(sub.path, "en"))), createdAtMillis = 1)` (no extension `ext.none` is installed, so any runtime call would fail); `c.play(PlayItem("ext.none", "v1", ContentType.VIDEO, "T", "https://e/v1"))` → `e.loaded.last().url == file.path`, kind PROGRESSIVE, one subtitle with `sub.path`; `nowPlaying.value` has `offline == true`, `error == null`, `detail?.description == "desc"`, one chapter.
   - `missingFileFallsBackToStreams`: same row, file deleted → `nowPlaying.value?.error` contains `"No extension for ext.none"` and `offline` is false.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ControllerTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm :desktop:compileKotlinJvm :core:compileAndroidMain
```

## Risks
- `NowPlaying` is constructed positionally in `start()`; append `offline` last so other callers (`copy(...)` in the UI) keep compiling.
- A download made in audio-only mode plays audio-only; switching audio-only off in the player reloads the same audio file (no video track), which is expected.
- Do not touch `Selection.kt` (002.1 changes it in parallel) or `Backup.kt` (002.5).
