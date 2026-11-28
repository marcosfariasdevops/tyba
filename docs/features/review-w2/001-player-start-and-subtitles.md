---
id: 001.2
title: "Player: start without waiting for segments, subtitle IO off the main thread, subtitle parser edges"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #363 (end the last commit message with `Closes #363`). All in `sharedLogic/src/commonMain/kotlin/`:
1. `player/Controller.kt` `start()` (about lines 297-303) awaits `library.fetchSegments(item)` before `apply()` calls `engine.load`. `fetchSegments` (`player/Segments.kt`, about lines 47-65) waits for SponsorBlock and runs each SEGMENTS extension one after another (10 s timeout each).
2. `prepared(...)` -> `subtitle/prepareSubtitles` does file IO and the `toWebVtt` regex conversion on the controller scope, which is the main thread (`Controller` KDoc: "Every engine call runs in [scope] (the main thread)"). Same for the transcript file write in `player/Resolve.kt` `podcastMedia` (about lines 64-74).
3. `subtitle/Prepare.kt`: the cached `.vtt` is written in place (`cached.writeText`, about line 62), so an interrupted write leaves a truncated file that `cached.isFile` reuses forever; `read` (about lines 76-80) reads any HTTP body whole.
4. `subtitle/Convert.kt`: `transcriptJsonToWebVtt` calls `text.removePrefix("")` (about line 201), a no-op, so a BOM breaks the JSON parse; `srt()` (about lines 72-96) appends the next cue's index line to the text when a cue is not followed by a blank line; `ttmlText` (about lines 159-165) recurses with no depth cap, so a deeply nested document throws `StackOverflowError`, which `catch (Exception)` in `prepareOne` does not catch.

## Scope
In scope: load the media first and publish segments when they arrive; run extension segment calls concurrently; move subtitle and transcript file IO and conversion to `library.ioDispatcher`; atomic cache write; a body size cap; the three parser edges.

Not in scope: loading subtitles after the media. The issue asks for it, but `PlayerEngine` has no call to add a subtitle track to a loaded source (`Media3Engine` takes side-loaded tracks only in the `MediaItem`; `MpvEngine` reads them at load), so subtitles are still prepared before `engine.load`, now off the main thread. A later issue may add `PlayerEngine.addSubtitles`.

## Files
- `sharedLogic/src/commonMain/kotlin/player/Controller.kt`
- `sharedLogic/src/commonMain/kotlin/player/Segments.kt`
- `sharedLogic/src/commonMain/kotlin/player/Resolve.kt`
- `sharedLogic/src/commonMain/kotlin/subtitle/Prepare.kt`
- `sharedLogic/src/commonMain/kotlin/subtitle/Convert.kt`
- `sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt`
- `sharedLogic/src/commonTest/kotlin/player/SegmentsTest.kt`
- `sharedLogic/src/commonTest/kotlin/subtitle/PrepareSubtitlesTest.kt`
- `sharedLogic/src/commonTest/kotlin/subtitle/SubtitleConvertTest.kt`

## Steps
1. Tests first (red):
   - `ControllerTest`: with a segment source that never answers (an installed SEGMENTS test extension whose `segments` hangs, or SponsorBlock pointed at a fake HTTP engine that hangs; see how `ControllerTest` and `SegmentsTest` already install fakes), `open(item)` loads the engine (the fake engine from `testing` records `load`) and `nowPlaying.loading` turns false without waiting; when the segments arrive later they show in `nowPlaying.segments`. Opening another item before they arrive never puts the first item's segments on the second.
   - `SegmentsTest`: two SEGMENTS extensions that each take N ms finish in about N, not 2N (use virtual time, `runTest` + `testScheduler.currentTime`, if the extension calls run on the test dispatcher; otherwise assert both calls were in flight at once with a latch).
   - `PrepareSubtitlesTest`: a body larger than the cap passes the original track through and writes no file; a leftover `<sha1>.vtt.tmp` is not reused; the written `.vtt` appears only complete (write goes to `.tmp` then rename).
   - `SubtitleConvertTest`: a JSON transcript starting with U+FEFF converts; SRT `1\n00:00:01,000 --> 00:00:02,000\nHello\n2\n00:00:03,000 --> ...` gives cue text `Hello` without `2`; a TTML `<p>` nested 100 000 spans deep returns (no `StackOverflowError`) with the text cut at the depth cap.
2. `Controller.start`: remove the `async { fetchSegments }`/`await` pair from the `coroutineScope`. After `apply(s, source, autoplay)` and the `_nowPlaying` update, start the fetch in `scope` as a job kept in a field (cancel the previous one at the top of `start`, and when `r.partIndex != null` or the item is RSS do not start it). When it returns, update `_nowPlaying` only if its `item` is still the same source and itemId (`_nowPlaying.update { np -> if (np same item) np.copy(segments = it) else np }`). A failure leaves segments empty (`fetchSegments` already swallows extension failures).
3. `Segments.kt` `extensionSegments`: map each matching extension to `async { ... }` inside `coroutineScope` and `awaitAll().flatten()`, keeping the per-call timeout and the CancellationException rethrow.
4. `prepareSubtitles` gets a parameter `io: CoroutineDispatcher = Dispatchers.IO` (detekt `InjectDispatcher`) and runs each `prepareOne` body inside `withContext(io)`. `Controller.prepared` passes `library.ioDispatcher`. In `Resolve.kt` `podcastMedia`, do the `mkdirs`/`writeText` inside `withContext(ioDispatcher)` (the `Library` receiver has `ioDispatcher`).
5. `Prepare.kt`: write the converted text to `File(dir, "<sha1>.vtt.tmp")`, then `renameTo` the final name (on failure delete the temp and pass the track through). Read HTTP bodies with `http.getCapped(url, MAX_SUBTITLE_BYTES)` (`network/Network.kt`, internal, same module) and treat null (too large) as a failure; local files over the cap (`File.length()`) fail too. `MAX_SUBTITLE_BYTES = 10 * 1024 * 1024` as a private const with a `why:` comment.
6. `Convert.kt`: `removePrefix("﻿")` (as line 23 does). In `srt()`, a line that is only digits and is followed by a time line is the next cue's index: flush the current cue and skip it (iterate with indices to look one line ahead). Give `ttmlText` a depth parameter and stop descending past a cap (for example 64) with a `why:` comment; if `Ksoup.parse` itself overflows on that input, cap nesting before parsing (count `<` depth) or catch `StackOverflowError` at `ttml()` and throw `SubtitleConversionFailed`.
7. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*player.ControllerTest' --tests '*player.SegmentsTest' --tests '*player.ResolveTest' --tests '*subtitle.PrepareSubtitlesTest' --tests '*subtitle.SubtitleConvertTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*fuzz.ToWebVttFuzzTest' --tests '*fuzz.TranscriptFuzzTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- `ControllerTest` is slow under PIT because of real-time waits (docs/testing.md); do not add real-time sleeps, use the fake engine's recorded calls and `runTest`.
- The segment job must not outlive `release`/`stop`; cancel it wherever `loadJob` is cancelled.
- The skip logic reads `nowPlaying.segments`; a segment that arrives after the position passed its start is not skipped retroactively, which matches what a slow SponsorBlock did before only for its start.
- The fuzz seeds replay in seconds (`--tests '*fuzz.*'` without `-Pfuzz`); the subtitle target must keep tolerating only `SubtitleConversionFailed`.
