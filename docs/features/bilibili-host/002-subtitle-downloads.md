---
id: 002.4
title: Offline downloads store converted subtitles; harness `subtitle` command to check a track's conversion
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Grill 6, downloads half, and the harness assumption for subtitle formats. A download keeps VTT, SRT and ASS sidecars as they are and stores everything else (Bilibili BCC JSON, TTML, unknown-suffix files that sniff as one of those) converted to WebVTT, recording the stored format in the download row, so offline playback never meets a format the engine cannot read. Extension authors get `tyba-harness subtitle <file|url> [format]` to see what the host makes of a track.

## Background (merged)
- 001.1: `Subtitle.format: String?`; `SUBTITLE_FORMATS`.
- 001.2: package `io.gitlab.marcosfariasdev.tyba.core.subtitle`: `SubtitleFormat` (with `.extension`), `resolveSubtitleFormat(declared, url, text)`, `forEngine(text, declared, url, readable): EngineSubtitle(text, format)`, `STORED_AS_IS` (VTT, SRT, ASS), `SubtitleConversionFailed`.

## Scope
In: the subtitle step of `DownloadManager.process` in `core/.../download/Manager.kt`, its tests, the harness command and its test.
Not in: playback (003.2 converts at play time, including ASS on Android from a stored `.ass`), `Api.kt`, the engines.

## Files
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonTest/kotlin/download/ManagerTest.kt`
- `harness/src/main/kotlin/Main.kt`
- `harness/src/test/kotlin/HarnessTest.kt`

## Steps
1. `Manager.kt`, the `pickSubtitles(...).mapNotNull { s -> ... }` block in `process`:
   - fetch into `$base.<lang>.sub.part` with `fetchTo(http, s.url, streams.playerHeaders, part)` (as today), then read it as UTF-8 text; skip files over 10 MiB (delete, keep going).
   - `val out = runCatching { forEngine(text, s.format, s.url, STORED_AS_IS) }.getOrNull()`:
     - converted or kept: write `out.text` to `$base.<lang>.<out.format.extension>` (`vtt`/`srt`/`ass`; BCC never stays BCC because it is not in `STORED_AS_IS`), delete the part file, `s.copy(url = file.path, format = out.format.name.lowercase())`.
     - null (format unknown): keep today's behaviour (rename the part file to the URL's suffix, default `vtt`; `format` stays as given).
   - errors other than cancellation drop that subtitle, as today.
2. `ManagerTest.kt` (its `MockEngine` already serves URLs): a `format = "bcc"` subtitle lands as `.vtt` with `format == "vtt"` in the stored `subtitlesJson`; an `.ass` URL lands as `.ass` untouched with `format == "ass"`; a `.vtt` URL is stored as before; an unparseable body without a format keeps the old suffix rule.
3. `Main.kt`: new command `subtitle <file-or-url> [format]`:
   - reads a local file, or GETs an `http(s)` URL with `KtorFetcher` (no allowlist: this is a developer tool);
   - prints `format: <name>` (resolved with `resolveSubtitleFormat(format, input, text)`) to stderr and the WebVTT (`toWebVtt`, VTT as is) to stdout; exit 0, or 1 with `error: unknown subtitle format` / the conversion error.
   - add the line to `USAGE`: `subtitle <file|url> [format]   print the WebVTT the app plays for a subtitle track (format: vtt, srt, ass, ttml, bcc)`.
   Keep the command's logic in a small function in `Main.kt` (or `Harness.kt` if `Main.kt` grows) so the test can call it without exiting the JVM.
4. `HarnessTest.kt`: the command's function on a temp BCC file prints a VTT with its cues and names `bcc`; a junk file fails.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ManagerTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :harness:test :harness:installDist
mkdir -p build && printf '{"body":[{"from":1,"to":2.5,"content":"hi"}]}' > build/bcc-check.json && harness/build/install/tyba-harness/bin/tyba-harness subtitle build/bcc-check.json | grep -q '00:00:01.000 --> 00:00:02.500'
harness/build/install/tyba-harness/bin/tyba-harness replay harness/fixtures/fake-channel
grep -q 'forEngine' core/src/commonMain/kotlin/download/Manager.kt
grep -q '"subtitle"' harness/src/main/kotlin/Main.kt
```

## Risks
- Downloads may run on Android where the player cannot read ASS; keeping `.ass` is still right because 003.2 converts at play time (local files included). Do not convert ASS here.
- `Manager.kt` is shared with downloads work on other branches; `git merge dev` before finishing.
