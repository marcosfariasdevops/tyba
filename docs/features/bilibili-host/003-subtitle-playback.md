---
id: 003.2
title: Play any subtitle format - convert at load what the engine cannot read; Media3 picks the MIME type from the format
wave: 003
depends_on: [001.2, 002.2, 002.4]
---

## Goal
Grill 6, playback half. Before the engine loads an item, the controller makes every side-loaded subtitle readable by that engine: tracks in a format the engine reads pass through untouched (ASS goes to mpv as is), others (Bilibili BCC JSON, TTML on desktop, ASS on Android, anything that sniffs as one of them) are downloaded, converted to WebVTT and handed over as a local file. Media3 stops guessing the MIME type from the URL suffix, which breaks on `.json`. Old extensions keep working: an unknown track that cannot be converted is passed through as before.

## Background (merged)
- 001.1: `Subtitle.format: String?`. ADR 0012: mpv reads vtt/srt/ass, Media3 reads vtt/srt/ttml.
- 001.2: `SubtitleFormat`, `subtitleFormatOf`, `subtitleFormatFromUrl`, `resolveSubtitleFormat`, `forEngine(text, declared, url, readable): EngineSubtitle`, `SubtitleConversionFailed`.
- 002.4: downloads store vtt/srt/ass with `format` set; so an offline `.ass` on Android still needs this plan's conversion.
- 002.2 changed `PlayerController.start` (parts); build on dev's version.

## Scope
In: `PlayerEngine` (a defaulted property), both engines, a new core subtitle helper, the controller's load and reload paths, tests.
Not in: the subtitle menu UI, captions language logic (keep `feat/captions-language`'s behaviour), downloads (002.4), `Api.kt`.

## Files
- `core/src/commonMain/kotlin/subtitle/Prepare.kt` (new)
- `core/src/commonMain/kotlin/player/Engine.kt`
- `core/src/commonMain/kotlin/player/Controller.kt`
- `desktop/src/jvmMain/kotlin/player/MpvEngine.kt`
- `android/src/main/kotlin/player/Media3Engine.kt`
- `core/src/commonTest/kotlin/subtitle/PrepareSubtitlesTest.kt` (new)
- `core/src/commonTest/kotlin/player/ControllerTest.kt`

## Steps
1. `Engine.kt`: `PlayerEngine` gains `public val subtitleFormats: Set<SubtitleFormat> get() = setOf(SubtitleFormat.VTT)` (a default, so `FakeEngine` and `UiShots.kt`'s engine compile unchanged).
2. `MpvEngine.kt`: `override val subtitleFormats = setOf(VTT, SRT, ASS)`. No other change (mpv takes local paths in `sub-files`).
3. `Media3Engine.kt`: `override val subtitleFormats = setOf(VTT, SRT, TTML)`; `subtitleMime(sub: Subtitle)` uses `subtitleFormatOf(sub.format)` first (VTT -> `MimeTypes.TEXT_VTT`, SRT -> `APPLICATION_SUBRIP`, TTML -> `APPLICATION_TTML`), then today's suffix rule. Local paths: build the URI with `Uri.fromFile(File(path))` when the URL has no scheme.
4. `Prepare.kt`:
   ```kotlin
   /**
    * [subs] made readable for [readable]: a track whose declared or URL format is readable passes through untouched (format filled in);
    * any other is read (local path, `file://`, or HTTP GET with [headers]), converted by forEngine and written to [dir] as
    * `<sha1(url)>.<ext>` (reused when it exists); on any failure the original track passes through. At most [parallelism] at a time, [timeoutMillis] each.
    */
   public suspend fun prepareSubtitles(
       subs: List<Subtitle>, headers: Map<String, String>, readable: Set<SubtitleFormat>,
       http: HttpClient, dir: File, parallelism: Int = 4, timeoutMillis: Long = 10_000,
   ): List<Subtitle>
   ```
   Keep the order of `subs`; keep `language`, `label`, `auto`, `translateUrl`. Note with a `// shortcut:` comment that the cache dir is never pruned beyond the OS temp cleanup.
5. `Controller.kt`:
   - constructor gains `private val subtitleDir: File = File(System.getProperty("java.io.tmpdir"), "tyba-subtitles")` (default: no caller changes).
   - in `start`, after streams are known and before `buildSource`: `streams.copy(subtitles = prepareSubtitles(streams.subtitles, streams.playerHeaders, engine.subtitleFormats, library.http, subtitleDir))`, and store that prepared `Streams` in `NowPlaying` (so `reload()` and the subtitle menu see the converted tracks). Local media: prepare `local.subtitles` the same way (no headers).
   - the machine-translated track (`translatedSubtitle(...)`): prepare it the same way when it is first created (in `start` and in `translateSubtitles`, which becomes `scope.launch { ... }` around the existing logic), keep the prepared one in a private field, and let `reload()` reuse it instead of rebuilding from `translateUrl`.
   - a failure in preparation never fails the load (it already passes originals through).
6. Tests:
   - `PrepareSubtitlesTest` (Ktor `MockEngine`, a temp dir): readable VTT URL -> untouched, no request made; BCC with `format = "bcc"` -> local `.vtt` file with the right cues and `format = "vtt"`; `.ass` with readable {VTT, SRT, ASS} -> untouched; `.ass` with readable {VTT, SRT, TTML} -> converted; a 404 or junk body -> original passes through; a second call reuses the cached file (no second request); headers are sent.
   - `ControllerTest`: an extension item whose streams have a `format = "bcc"` subtitle reaches `FakeEngine.load` as a local `.vtt` path; a plain `.vtt` subtitle reaches it unchanged.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*PrepareSubtitlesTest*' --tests '*ControllerTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :desktop:compileKotlinJvm :desktop:compileTestKotlinJvm :desktop:jvmTest :android:assembleDebug :ui:compileKotlinJvm
grep -q 'fun prepareSubtitles' core/src/commonMain/kotlin/subtitle/Prepare.kt
grep -q 'subtitleFormats' core/src/commonMain/kotlin/player/Engine.kt
grep -q 'subtitleFormats' desktop/src/jvmMain/kotlin/player/MpvEngine.kt
grep -q 'subtitleFormats' android/src/main/kotlin/player/Media3Engine.kt
grep -q 'prepareSubtitles' core/src/commonMain/kotlin/player/Controller.kt
grep -q 'subtitleFormatOf' android/src/main/kotlin/player/Media3Engine.kt
```

## Risks
- Subtitle and captions code moves on other branches (`feat/captions-language` merged into dev; others may follow). `git merge dev` when you start and again before `mst finish`; keep the captions-language selection logic as dev has it.
- Start-up latency: only tracks of unknown or unreadable format are fetched, in parallel with a timeout. An old extension whose tracks have no suffix (e.g. `.../timedtext?...` without `fmt=`) costs one fetch per track at load; the extensions batch should set `Subtitle.format`.
- Media3 reads TTML but some TTML (ticks, frame rates) fails there; if a device test shows that, drop TTML from Media3's set rather than special-casing.
