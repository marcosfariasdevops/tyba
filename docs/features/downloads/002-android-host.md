---
id: 002.4
title: Android download host - Media3 muxer, external volumes, network state; Media3 engine plays local files
wave: 002
depends_on: [001.1]
---

## Goal
`AndroidDownloadHost`, the Android `DownloadHost`: joins separate video/audio into MP4 with the Media3 muxer (grill §1, ADR 0004), offers the app's `getExternalFilesDirs` volumes, SD card included (grill §7), and reports unmetered networks for Wi-Fi-only archives (grill §8). Also lets `Media3Engine` open local files, so downloads play offline through the same engine (grill §9).

## Scope
In: `android/src/main/kotlin/download/AndroidDownloadHost.kt`, the data-source change in `Media3Engine.kt`, the network-state permission.
Not in: the manager, the WorkManager worker and its notification (004.5), wiring into `MainActivity.kt` (003.1), HLS/DASH downloads (`supportsManifests = false`, grill §1).

## Files
- `android/src/main/kotlin/download/AndroidDownloadHost.kt`
- `android/src/main/kotlin/player/Media3Engine.kt`
- `android/src/main/AndroidManifest.xml`

## Steps
Context (merged in 001.1): read `core/src/commonMain/kotlin/download/Host.kt` in full (`DownloadHost`, `DownloadLocation`) and implement every member as its KDoc says. `:android` depends on `androidx.media3:media3-muxer:1.11.1` (`androidx.media3.muxer.MediaMuxerCompat`: a drop-in for `android.media.MediaMuxer` taking `android.media.MediaFormat` and `MediaCodec.BufferInfo`; MP4 only; video AV1/H.263/H.264/H.265/MPEG-4/VP9, audio AAC/AMR/Opus/Vorbis) and `work-runtime`. Package `io.gitlab.marcosfariasdev.tyba.download` (files under `android/src/main/kotlin/download/`); the player package is `io.gitlab.marcosfariasdev.tyba.player`. Media3 APIs marked unstable need `@OptIn(UnstableApi::class)` (`androidx.annotation.OptIn`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `AndroidDownloadHost.kt`: `class AndroidDownloadHost(private val context: Context) : DownloadHost` (pass the application context).
   - `locations()`: `context.getExternalFilesDirs(null).filterNotNull().map { File(it, "downloads") }`, each `DownloadLocation(dir.absolutePath, label)` with `label = context.getSystemService(StorageManager::class.java).getStorageVolume(dir)?.getDescription(context)` (API 24+, so fine at minSdk 26; null if unknown). If the list is empty (no external storage mounted) return `listOf(DownloadLocation(File(context.filesDir, "downloads").absolutePath))`. The first entry is the primary volume = app storage, the default.
   - `unmetered()`: `val cm = context.getSystemService(ConnectivityManager::class.java)`; `cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true`.
   - `muxExtension = "mp4"`, `supportsManifests = false`; `fetchManifest` throws `UnsupportedOperationException("HLS/DASH downloads are desktop only")`.
   - `mux(video, audio, out)` on `Dispatchers.IO`: one `MediaExtractor` per input (`setDataSource(file.path)`), select the first track whose `MediaFormat.KEY_MIME` starts with `video/` (resp. `audio/`), else `IOException("no video track")` / `"no audio track"`. `val muxer = MediaMuxerCompat(out.path, MediaMuxerCompat.OUTPUT_FORMAT_MP4)`; `addTrack(format)` for both, `start()`. Copy samples interleaved by time: keep a 1 MiB direct `ByteBuffer` and one `MediaCodec.BufferInfo`; loop while either extractor has samples, always reading from the one whose `sampleTime` is smaller; for each sample: `readSampleData(buf, 0)` → size (`< 0` = that track ended), `info.set(0, size, extractor.sampleTime, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)`, `writeSampleData(trackIndex, buf, info)`, `advance()`; check `coroutineContext.ensureActive()` every sample so pausing stops the mux. Always `stop()`/`release()` the muxer and `release()` both extractors in `finally`; on failure delete `out`. Grow the buffer if a sample is larger (`extractor.sampleSize`).
2. `Media3Engine.kt` `load`: build the media source factory on `DefaultDataSource.Factory(context, http)` (`androidx.media3.datasource.DefaultDataSource`) instead of `http` directly: `val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))`. `DefaultDataSource` opens `file://` URIs and plain absolute paths as files and hands http(s) to `http`, so a downloaded file (a plain path in `MediaSource.url`) and its sidecar subtitles (plain paths) play through the same engine; the merged audio source uses the same factory. Nothing else in the engine changes. The `context` constructor parameter is already there; keep it a `private val` if it is not one yet.
3. `AndroidManifest.xml`: add `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` after `INTERNET` (needed by `getNetworkCapabilities`).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
grep -q 'ACCESS_NETWORK_STATE' android/src/main/AndroidManifest.xml
grep -q 'DefaultDataSource' android/src/main/kotlin/player/Media3Engine.kt
grep -q 'MediaMuxerCompat' android/src/main/kotlin/download/AndroidDownloadHost.kt
```

## Risks
- 003.1 constructs `AndroidDownloadHost(context.applicationContext)`; keep that constructor shape.
- No Android unit or device test runs here (PRD: no UI tests; the mux is covered by the manual checklist in 004.6, "mux of separate A/V"). Codec pairs outside the muxer's list (e.g. a WebM VP8 video) fail with an exception the manager shows as "Failed".
- `MediaExtractor` of a WebM/MP4 file and `MediaMuxerCompat` run on the caller's thread; keep them inside `withContext(Dispatchers.IO)`.
- If `MediaMuxerCompat` or `OUTPUT_FORMAT_MP4` is flagged by the unstable-API lint, add `@OptIn(UnstableApi::class)` to `mux`.
