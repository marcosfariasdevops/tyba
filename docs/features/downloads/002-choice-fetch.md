---
id: 002.1
title: Download stream choice, subtitle pick, and resumable HTTP fetch
wave: 002
depends_on: [001.1]
---

## Goal
The pure rules for what to download from an item's `Streams` (grill §1, §2, §4, §9) and the one HTTP primitive the downloader uses: fetch a URL into a temp file, resuming with a Range request, sending the extension's `playerHeaders` (assumptions: partial files under a temp name, headers sent). All unit-tested in `:core`.

## Scope
In: `download/Choice.kt`, `download/Fetch.kt`, their tests, two `private` → `internal` changes in `player/Selection.kt`.
Not in: the queue/manager, retries, eviction, muxing, manifests (ffmpeg), UI. Do not change `buildSource` or any other behaviour in `Selection.kt`.

## Files
- `core/src/commonMain/kotlin/download/Choice.kt`
- `core/src/commonMain/kotlin/download/Fetch.kt`
- `core/src/commonMain/kotlin/player/Selection.kt`
- `core/src/commonTest/kotlin/download/ChoiceTest.kt`
- `core/src/commonTest/kotlin/download/FetchTest.kt`

## Steps
Context (merged in 001.1): package `io.gitlab.marcosfariasdev.tyba.core.download` exists (`Host.kt`, `DownloadSettings.kt`, `Metadata.kt`). Stream model in `extension-api/src/commonMain/kotlin/Api.kt`: `Stream(url, kind, mimeType?, height?, bitrate?, language?)`, `StreamKind` PROGRESSIVE/HLS/DASH/VIDEO_ONLY/AUDIO_ONLY, `Streams(streams, subtitles, playerHeaders, live)`, `Subtitle(url, language, label?, auto)`. Read `core/src/commonMain/kotlin/player/Selection.kt` (`buildSource` is the playback analogue; the download rules below differ on purpose: direct files beat manifests). Conventions: source dirs omit the package prefix; explicit `public` in `:core`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Selection.kt`: change `private fun primary(...)` and `private fun bestAudio(...)` to `internal` (reused by `Choice.kt`; nothing else changes).
2. `Choice.kt`:
   ```kotlin
   public sealed interface DownloadChoice {
       /** One file: progressive (video+audio) or audio-only. */
       public data class Single(val stream: Stream) : DownloadChoice
       /** Video-only + audio-only, joined by DownloadHost.mux. */
       public data class Separate(val video: Stream, val audio: Stream) : DownloadChoice
       /** HLS/DASH through DownloadHost.fetchManifest (desktop only). */
       public data class Manifest(val stream: Stream, val maxHeight: Int?) : DownloadChoice
       /** Live, nothing usable, or manifest-only where the host cannot fetch manifests ("Download unavailable"). */
       public data object Unavailable : DownloadChoice
   }

   public fun chooseDownload(
       streams: Streams,
       type: ContentType,
       maxHeight: Int?,          // null = best
       audioOnly: Boolean,
       audioLanguage: String?,   // from pickAudioLanguage; null = any
       manifests: Boolean,       // DownloadHost.supportsManifests
   ): DownloadChoice

   /** File extension (no dot) for a Single download of [stream]. */
   public fun fileExtension(stream: Stream): String

   /** Sidecar subtitles to keep (grill §9): the system language and the original (first listed), human-made before auto. */
   public fun pickSubtitles(subtitles: List<Subtitle>, systemLanguage: String): List<Subtitle>
   ```
   Rules for `chooseDownload`, in order:
   - `streams.live || type == ContentType.LIVE` → `Unavailable` (grill §1: live is never downloadable).
   - `audioOnly`: `bestAudio(streams, audioLanguage)` → `Single`; else if `manifests` and there is a DASH (first) or HLS stream → `Manifest(it, null)`; else the PROGRESSIVE stream with the lowest height (unknown height counts as lowest) → `Single`; else `Unavailable`.
   - Video: candidates are every PROGRESSIVE stream (as `Single`) and every VIDEO_ONLY stream paired with `bestAudio(streams, audioLanguage)` (as `Separate`; skipped when there is no audio-only stream). Pick like `buildSource`: among candidates with `height <= maxHeight` (all when `maxHeight == null`; unknown height ranks lowest) the highest height, ties to PROGRESSIVE; when none is under the cap, the lowest height, ties to PROGRESSIVE.
   - No candidate: `manifests` and a DASH (preferred) or HLS stream → `Manifest(it, maxHeight)`; else `Unavailable`. (Android: an item with only a manifest is unavailable, grill §1.)
   - `fileExtension`: by `mimeType` (ignore parameters after `;`): `video/mp4` → `mp4`, `video/webm` → `webm`, `audio/mp4` → `m4a`, `audio/webm` → `webm`, `audio/mpeg` → `mp3`, `audio/ogg` → `ogg`, `audio/opus` → `opus`, `audio/aac` → `aac`; else the URL path's suffix when it is 2–4 letters/digits (`.../a.MP3?x=1` → `mp3`, lower-cased); else `mp4` for PROGRESSIVE/VIDEO_ONLY and `m4a` for AUDIO_ONLY.
   - `pickSubtitles`: order by `auto` (false first, stable). Result = distinct of [the first whose primary subtag (`primary()` from Selection.kt) equals the system's, the first entry of the ordered list (the original)], nulls dropped. Empty input → empty.
3. `Fetch.kt`:
   ```kotlin
   /**
    * Downloads [url] into [part], resuming from part's current length with a Range request.
    * Sends [headers] (Streams.playerHeaders). Returns the final length. Throws IOException on an HTTP error.
    * Cancellation leaves [part] as is, so the next call resumes.
    */
   public suspend fun fetchTo(
       http: HttpClient,
       url: String,
       headers: Map<String, String>,
       part: File,
       onProgress: (done: Long, total: Long?) -> Unit = { _, _ -> },
   ): Long
   ```
   Implementation: `have = if (part.exists()) part.length() else 0`; `http.prepareGet(url) { headers.forEach { (k, v) -> header(k, v) }; if (have > 0) header(HttpHeaders.Range, "bytes=$have-") }.execute { resp -> ... }`. Status 416 with `have > 0` → return `have` (already complete). Not `isSuccess()` → `throw java.io.IOException("HTTP ${resp.status.value} for $url")`. `append = resp.status == HttpStatusCode.PartialContent`; `total = resp.contentLength()?.let { if (append) it + have else it }`. Write with `FileOutputStream(part, append)` inside `withContext(Dispatchers.IO)`, reading `resp.bodyAsChannel()` in 64 KiB chunks (`readAvailable(buf, 0, buf.size)` from `io.ktor.utils.io`; -1 = end), calling `onProgress(done, total)` after each chunk. Return the bytes on disk. Do not install or rely on `HttpTimeout` (the caller passes its own client; long downloads must not hit a request timeout).
4. `ChoiceTest.kt` (plain `@Test`s; build `Streams` by hand):
   - progressive 720 + video-only 1080 + audio → cap 1080 gives `Separate(1080, audio)`; cap 720 gives `Single(progressive 720)`; cap null gives `Separate(1080)`.
   - progressive 720 and video-only 720 (+audio) → `Single` (tie to progressive).
   - only 1080 and 1440 under cap 480 → the 1080 (lowest).
   - video-only without any audio-only stream and nothing else → `Unavailable` (manifests false).
   - DASH-only: `manifests = true` → `Manifest(dash, 720)` for cap 720; `manifests = false` → `Unavailable`; DASH + HLS → DASH.
   - `streams.live = true` → `Unavailable`; `type = LIVE` → `Unavailable` even with a progressive stream.
   - audio-only: two audio streams `en` 128k and `de` 64k with language `de` → the `de` one; language null → the 128k one; no audio-only but progressive (RSS enclosure, no height) → `Single(enclosure)`.
   - `fileExtension`: `video/mp4; codecs=...` → mp4, `audio/webm` → webm, no mime + `https://x/a.MP3?x=1` → mp3, no mime + no suffix AUDIO_ONLY → m4a.
   - `pickSubtitles`: `[en(auto), en, de, fr]` with system `de` → `[de, en]` (en = first non-auto = original); system `en` → `[en]`; empty → empty.
5. `FetchTest.kt` (`runTest`; `HttpClient(MockEngine { req -> ... })` from `io.ktor.client.engine.mock`; temp files via `File.createTempFile`):
   - full download: 100 000 bytes with `Content-Length` → file equals the bytes, return value 100 000, last progress `(100_000, 100_000)`, request carried `Referer: r` and `User-Agent: ua` from `headers`.
   - resume: part holds the first 10 bytes; the mock answers `Range: bytes=10-` with 206 and the rest → file equals the whole; the request had that Range header.
   - server ignores Range (200 with the whole body) → file equals the whole (rewritten, not appended).
   - 416 with a full part → returns its length, file unchanged.
   - 404 → `assertFailsWith<java.io.IOException>`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ChoiceTest*' --tests '*FetchTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- 003.1 (manager) and 004.3 (player button) call `chooseDownload`, `fileExtension`, `pickSubtitles` and `fetchTo` with these exact signatures; do not rename.
- `primary`/`bestAudio` become `internal`, not `public`; keep their bodies unchanged so `SelectionTest` stays green.
- `ByteReadChannel.readAvailable` lives in `io.ktor.utils.io` in Ktor 3; if the import differs, use `resp.bodyAsChannel().toInputStream()` (`io.ktor.utils.io.jvm.javaio`) with the same loop.
