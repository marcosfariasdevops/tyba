---
id: 002.3
title: Desktop download host - ffmpeg mux and HLS/DASH, ~/Videos/tyba location, Flatpak permission, ADR addenda
wave: 002
depends_on: [001.1]
---

## Goal
`DesktopDownloadHost`, the desktop `DownloadHost`: muxes separate video/audio and saves HLS/DASH manifests with the `ffmpeg` CLI, stream copy only (grill §1); offers app storage and `~/Videos/tyba` (grill §7) with a static Flatpak permission recorded as an ADR 0001 addendum (no FileChooser portal); yt-dlp stays out (grill §10).

## Scope
In: `desktop/src/jvmMain/kotlin/download/` (host + pure ffmpeg helpers), a desktop unit test, the Flatpak manifest, ADR 0001 and ADR 0004 addenda.
Not in: the download manager and wiring into `Main.kt` (003.1), settings UI (004.4), yt-dlp. Do not touch `Main.kt`.

## Files
- `desktop/src/jvmMain/kotlin/download/DesktopDownloadHost.kt`
- `desktop/src/jvmMain/kotlin/download/Ffmpeg.kt`
- `desktop/src/jvmTest/kotlin/download/FfmpegTest.kt`
- `packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml`
- `docs/adr/0001-stack.md`
- `docs/adr/0004-downloads-archive.md`

## Steps
Context (merged in 001.1): read `core/src/commonMain/kotlin/download/Host.kt` in full (`DownloadHost`, `DownloadLocation`) and implement every member as its KDoc says. Package `io.gitlab.marcosfariasdev.tyba.desktop.download` (files under `desktop/src/jvmMain/kotlin/download/`), like `desktop/src/jvmMain/kotlin/player/` (read `MpvArgs.kt` and `DesktopPlayerPlatform.kt` for house style: pure helpers `internal` in their own file, tested in `desktop/src/jvmTest`). The Flatpak runtime (org.freedesktop.Platform 26.08) ships `/usr/bin/ffmpeg` and `/usr/bin/ffprobe` with the dash, hls, matroska and mp4 (de)muxers and https (checked 2026-11-17 with `flatpak run --command=sh org.freedesktop.Platform//26.08`); outside the Flatpak the host's ffmpeg is used. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Ffmpeg.kt` (pure, `internal`):
   ```kotlin
   /** `-user_agent` and `-headers` input options for [headers] (User-Agent matched ignoring case; others as "K: V\r\n" joined). */
   internal fun ffmpegHeaderArgs(headers: Map<String, String>): List<String>

   /** ffmpeg args that join [video] and [audio] into [out] (Matroska, stream copy). */
   internal fun muxArgs(video: String, audio: String, out: String): List<String> =
       listOf("-hide_banner", "-nostdin", "-y", "-i", video, "-i", audio, "-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-f", "matroska", out)

   internal data class ProbedStream(val index: Int, val type: String, val height: Int?, val bitrate: Long?)

   /** ffprobe args listing the streams of [url] as `[STREAM]` blocks of key=value lines. */
   internal fun probeArgs(url: String, headers: Map<String, String>): List<String> =
       listOf("-v", "error") + ffmpegHeaderArgs(headers) + listOf("-show_entries", "stream=index,codec_type,height,bit_rate", "-of", "default", url)

   /** Parses ffprobe's default writer output ("[STREAM]", "index=0", "codec_type=video", "height=1080", "bit_rate=N/A", "[/STREAM]"). */
   internal fun parseProbe(output: String): List<ProbedStream>

   /** Stream indexes to map: the video with the highest height <= maxHeight (none under: the lowest; null cap: the highest), none when audioOnly; the audio with the highest bitrate (unknown = lowest). */
   internal fun pickManifestStreams(streams: List<ProbedStream>, maxHeight: Int?, audioOnly: Boolean): List<Int>

   /** ffmpeg args that save [url] (HLS/DASH) into [out] (Matroska, stream copy), mapping [indexes], progress as key=value on stdout. */
   internal fun manifestArgs(url: String, headers: Map<String, String>, indexes: List<Int>, out: String): List<String> =
       listOf("-hide_banner", "-nostdin", "-y") + ffmpegHeaderArgs(headers) + listOf("-i", url) +
           indexes.flatMap { listOf("-map", "0:$it") } + listOf("-c", "copy", "-f", "matroska", "-progress", "pipe:1", "-nostats", out)

   /** The byte count of a `-progress` line ("total_size=12345"), else null. */
   internal fun progressBytes(line: String): Long?
   ```
   `ffmpegHeaderArgs`: `["-user_agent", ua]` when present, then `["-headers", rest.joinToString("") { "${k}: ${v}\r\n" }]` when any other header; empty map → empty list. Header options go before `-i` (they are input options; the dash/hls demuxers pass them on to segment requests).
2. `DesktopDownloadHost.kt`:
   ```kotlin
   class DesktopDownloadHost(private val dataDir: File, private val ffmpeg: String = "ffmpeg", private val ffprobe: String = "ffprobe") : DownloadHost
   ```
   - `locations()`: `DownloadLocation(File(dataDir, "downloads").absolutePath)` (app storage, the default) and `DownloadLocation(File(System.getProperty("user.home"), "Videos/tyba").absolutePath)`. Comment: `// shortcut: assumes ~/Videos like the screenshot path; a localized XDG_VIDEOS_DIR is not read, upgrade if users ask` (matches the Flatpak's `xdg-videos/tyba`, which resolves to the same host folder).
   - `unmetered()` = `true` with `// shortcut: NetworkManager's metered flag is not read, so Wi-Fi-only archives always run on desktop; read it over D-Bus if users ask`.
   - `muxExtension = "mkv"`, `supportsManifests = true`.
   - `mux`: run `ffmpeg` with `muxArgs(video.path, audio.path, out.path)`.
   - `fetchManifest`: run `ffprobe` with `probeArgs`, `parseProbe` its stdout, `pickManifestStreams(…, maxHeight, audioOnly)` (empty → `IOException("no streams in manifest")`), then `ffmpeg` with `manifestArgs(...)`, calling `onProgress` for every `progressBytes` line on stdout.
   - One private `suspend fun run(args: List<String>, onLine: (String) -> Unit = {}): String` used by both: `ProcessBuilder(listOf(cmd) + args).start()` on `Dispatchers.IO`; right after start register `currentCoroutineContext().job.invokeOnCompletion { if (p.isAlive) p.destroyForcibly() }` (pausing a download cancels the coroutine and must kill ffmpeg); drain stderr on its own thread/async keeping the last 2 000 chars; read stdout line by line into `onLine` (collect it for the probe); `waitFor()`; exit code ≠ 0 → `IOException("$cmd exited $code: $stderrTail")`. A missing binary (`IOException` from `start()`) propagates as is ("Cannot run program ffmpeg"), which the manager shows as the failure.
3. `FfmpegTest.kt` (`desktop/src/jvmTest/kotlin/download/`, `kotlin.test`):
   - `ffmpegHeaderArgs(mapOf("user-agent" to "UA", "Referer" to "r", "X-A" to "1"))` = `["-user_agent", "UA", "-headers", "Referer: r\r\nX-A: 1\r\n"]`; empty map → empty.
   - `muxArgs` maps `0:v:0` and `1:a:0`, contains `-c copy` and `-f matroska`, ends with the out path.
   - `parseProbe` on a fixture with a 1080 video, a 720 video, a 128000 audio, a `bit_rate=N/A` audio and a subtitle stream → 5 entries with the right types, heights and null bitrate for N/A.
   - `pickManifestStreams`: cap 720 → [720 video index, 128k audio index]; cap 480 → the 720 one (lowest); cap null → 1080; audioOnly → only the audio index; no audio → only video.
   - `manifestArgs` puts header args before `-i` and `-map 0:N` per index; `progressBytes("total_size=4096")` = 4096, `progressBytes("out_time=00:00:01")` = null, `progressBytes("total_size=N/A")` = null.
4. `packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml` `finish-args`: after the `xdg-pictures` line add
   ```yaml
     # why: "Move downloads to ~/Videos/tyba" (downloads grill §7); only that folder, still no home access.
     - --filesystem=xdg-videos/tyba:create
   ```
   Add to the `# FFmpeg comes from the runtime ...` comment: `; the ffmpeg CLI (/usr/bin/ffmpeg) remuxes downloads`.
5. `docs/adr/0001-stack.md`: append
   ```markdown
   ## Addendum 2026-11-17: downloads step
   - Downloads can move to `~/Videos/tyba` through a static `--filesystem=xdg-videos/tyba:create`, not the FileChooser portal: a fixed folder is simpler and keeps the sandbox as tight as the screenshot folder.
   - The ffmpeg CLI from the runtime remuxes downloads with stream copy (separate A/V into Matroska, HLS/DASH manifests).
   - yt-dlp stays out: it needs `--talk-name=org.freedesktop.Flatpak`, which escapes the sandbox. A later ADR can revisit it.
   ```
6. `docs/adr/0004-downloads-archive.md`: append
   ```markdown
   ## Addendum 2026-11-17: downloads step
   - Location: app storage by default; desktop can move to `~/Videos/tyba` via a static permission instead of the portal ([0001 addendum](0001-stack.md)); Android picks among the app's external volumes (SD card included).
   - The yt-dlp option is deferred to its own ADR.
   - No onboarding screen: the toggle is offered once as a card on the feed, and lives in Settings › Downloads.
   - HLS/DASH manifests download on desktop only (ffmpeg); on Android a manifest-only item is "Download unavailable".
   ```

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :desktop:jvmTest :desktop:compileKotlinJvm
grep -q -- '--filesystem=xdg-videos/tyba:create' packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml
grep -q 'xdg-videos/tyba' docs/adr/0001-stack.md
grep -q 'yt-dlp' docs/adr/0004-downloads-archive.md
```

## Risks
- 003.1 constructs `DesktopDownloadHost(desktopDataDir())`; keep that constructor shape.
- No ffmpeg on the dev host (outside the Flatpak) means muxed and manifest downloads fail with "Cannot run program"; progressive downloads still work. The real mux/manifest path is covered by the manual checklist (004.6).
- Stream copy into Matroska accepts any codec pair; mpv plays `.mkv`. A broken manifest makes ffmpeg exit non-zero; the manager retries, then shows "Failed".
- ffmpeg cannot resume a manifest download; a paused manifest download restarts from zero.
