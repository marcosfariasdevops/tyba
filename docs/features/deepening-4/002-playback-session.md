---
id: 002.1
title: Per-item playback session with one apply path for start and reload
wave: 002
depends_on: [001.3, 001.6]
---

## Goal
`core/src/commonMain/kotlin/player/Controller.kt` builds and loads the source on two paths that have drifted: `start()` (`:209-259` before 001.3; find it by name) and `reload()` (`:351-365`). Speed: `engine.setSpeed(p.speed)` (the plan's: 1 for live, else the saved speed) vs `engine.setSpeed(if (np.live) 1f else s.speed)`; the relay is computed in `start` and carried by hand in `reload` (`.copy(relay = np.relay)`); `subtitleApplied` is reset silently in each. Eight per-item private fields (`handled`, `wasPlaying`, `subtitleApplied`, `lastRecordMillis`, `subtitleLanguage`, `preparedTranslation`, `meter`, `sessionStartMillis`; `:134-150`) are reset by hand in `start`, `close` and `onEvent`. A per-item `PlaybackSession` owns those fields, and one apply path loads a source for both `start` and `reload`. `NowPlaying`'s 16-argument positional construction (`:249`) uses named arguments.

This plan also finishes 001.6's transition: the two app entry points call `Diagnostics.watchPlayback(controller.nowPlaying, scope)` and the temporary `PlayerController` overload in `Diagnostics.kt` goes.

## Scope
In scope:
- New `core/src/commonMain/kotlin/player/PlaybackSession.kt` (internal).
- `Controller.kt`: the fields move into the session; `start`, `reload`, `setSpeed`, `translateSubtitles`, `selectSubtitle`, `subtitleTrack`, `close`, `saveSession`, `onState`, `onEvent` read the session; one private apply path.
- Behaviour fix (grill decision 3): `reload()` uses the same speed rule as `start()`: the session's speed, which is the plan's speed (1 for live, else the saved speed) changed only by `setSpeed`. Everything else is unchanged.
- `Diagnostics.kt`: delete `watchPlayback(controller: PlayerController, ...)` and the `PlayerController` import. `desktopApp/src/main/kotlin/Main.kt` and `androidApp/src/main/kotlin/MainActivity.kt`: `Diagnostics.watchPlayback(controller.nowPlaying, scope)` / `Diagnostics.watchPlayback(controller.nowPlaying, MainScope())`.

Not in scope: the public API of `PlayerController` (every public member keeps its signature, including 001.3's `options` and `perform(PlayerCommand)`), `NowPlaying`'s fields and their order, `plan()`/`buildSource` (`Plan.kt`, `Selection.kt`), the engines, `FakeEngine.kt` (add to it only if a test truly needs a recorder; prefer the state it already exposes), the UI.

## Files
- `core/src/commonMain/kotlin/player/PlaybackSession.kt`
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`
- `core/src/commonMain/kotlin/diagnostics/Diagnostics.kt`
- `desktopApp/src/main/kotlin/Main.kt`
- `androidApp/src/main/kotlin/MainActivity.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. `PlaybackSession.kt` (package `io.gitlab.marcosfariasdev.tyba.core.player`):
   ```kotlin
   /**
    * One item's time in the player, from its load until the next item or close: what it showed, recorded and measured. A reload (quality,
    * audio, audio only, translated captions) stays in the same session; a new item makes a new one. [startedAtMillis] is when it began, for
    * the watch session it records.
    */
   internal class PlaybackSession(val item: PlayItem, val startedAtMillis: Long) {
       /** Segments already skipped or offered, so each is handled once. */
       val handled: MutableSet<Segment> = mutableSetOf()
       val meter: WatchMeter = WatchMeter()
       var wasPlaying: Boolean = false
       var lastRecordMillis: Long = startedAtMillis
       /** The captions language to pick from the tracks ("" = off). */
       var subtitleLanguage: String = ""
       /** The machine-translated track, already made readable by the engine; a reload reuses it. */
       var translation: Subtitle? = null
       /** The speed every load of this session plays at: the plan's (1 for live), then the user's [PlayerController.setSpeed]. */
       var speed: Float = 1f
       /** The paired device this item loads through (ADR 0037); null when direct. */
       var relay: RelayProxy? = null
       /** The captions pick was applied to the current load's tracks; each load clears it. */
       var subtitleApplied: Boolean = false
   }
   ```
3. `Controller.kt`:
   - Replace the eight fields with `private var session: PlaybackSession? = null`. Keep `played`, `actions`, `queueHasNext/Previous`, `loadJob`, `_loop`, `translatedLabel`.
   - The one apply path:
     ```kotlin
     /** Loads [source] for [s]: through its relay, at its speed, its captions pick applied anew once the tracks arrive; playing when [play]. */
     private fun apply(s: PlaybackSession, source: MediaSource, play: Boolean) {
         s.subtitleApplied = false
         engine.load(source.copy(relay = s.relay))
         engine.setSpeed(s.speed)
         if (play) engine.play() else engine.pause()
     }
     ```
   - `start`: keep the order of today's calls: `saveProgress()`, `saveSession()` (on the old session), `engine.pause()`, the `played` push, `updateNavigation()`, `_nowPlaying.value = NowPlaying(item)`; then `val s = PlaybackSession(item, library.clock()).also { session = it }` replaces `meter.reset()`, `sessionStartMillis = ...`, `handled.clear()`, `wasPlaying = false`, `subtitleApplied = false`, `lastRecordMillis = ...`. After the plan: `s.subtitleLanguage = p.subtitleLanguage`, `s.translation = translation`, `s.relay = relay`, `s.speed = p.speed`, then `apply(s, source, autoplay)` where `source` is today's (without the `.copy(relay = relay)`, `apply` adds it). If the user moved on while the item resolved, the load job is cancelled as today (`launchLoad`).
   - `NowPlaying` at the end of `start` with named arguments: `NowPlaying(item = item, loading = false, error = null, detail = r.detail, streams = streams, segments = segments, live = p.live, quality = p.quality, audioLanguage = p.audioLanguage, audioOnly = p.audioOnly, offline = r.local != null, subtitleTranslation = translation?.language, partIndex = index, audioQuality = p.audioQuality, transcript = r.transcript, relay = relay)`.
   - `reload`: `val s = session ?: return`; build with `buildSource(titled(np), streams, np.quality, np.audioLanguage, np.audioOnly, engine.state.value.positionMillis, np.subtitleTranslation?.let { s.translation }, np.audioQuality)` inside the same `runCatching`; `onSuccess { apply(s, it, play = engine.state.value.playing) }` (read `playing` before the load, as today's `s.playing`); `onFailure` unchanged.
   - `setSpeed`: after the live guard, also `session?.speed = v`.
   - `selectSubtitle`, `translateSubtitles`, `subtitleTrack`: `subtitleLanguage` and `preparedTranslation` read and write `session` (no session: nothing to remember, return as the guards do today). In `translateSubtitles` the item check (`_nowPlaying.value?.item != np.item`) stays and the translation goes into the session current at that moment.
   - `saveSession`: `val s = session ?: return; library.recordWatch(np.item, s.startedAtMillis, s.meter.watchedMillis)` with `np` as today.
   - `close`: `saveProgress(); saveSession(); session = null` replaces `meter.reset()` and `wasPlaying = false`.
   - `onState`: `val s = session ?: return` after the `np` checks; use `s.subtitleApplied`, `s.meter`, `s.wasPlaying`, `s.lastRecordMillis`, `s.handled`.
   - `onEvent` Ended with loop: `session?.handled?.clear()`.
   - No other behaviour change. Keep every `// why:` comment.
4. Entry points and diagnostics: `Main.kt:91` -> `Diagnostics.watchPlayback(controller.nowPlaying, scope)`; `MainActivity.kt:68` -> `Diagnostics.watchPlayback(controller.nowPlaying, MainScope())`; delete the `PlayerController` overload and import from `Diagnostics.kt`.
5. Tests in `ControllerTest.kt` (FakeEngine, the file's existing setup helpers):
   - `reloadKeepsTheSessionSpeed`: on-demand item with saved speed 1.25: after `open`, engine speed 1.25; `setSpeed(1.5f)`, then `setAudioOnly(true)` (a reload): engine speed 1.5. Live item: speed 1 after `open` and still 1 after `setAudioOnly(true)`, even when the engine had been set to another speed before the reload (set it on the FakeEngine directly).
   - `reloadKeepsTheRelay` (only if the existing tests already build an item that loads through a relay; otherwise assert `apply` keeps `MediaSource.relay` equal before and after a reload via the FakeEngine's last loaded source).
   - `eachLoadAppliesTheCaptionsPickAgain`: subtitles remembered "en": after `open` and the tracks arriving, "en" is selected; after a reload (`setQuality` on a non-adaptive source) and the tracks arriving again, "en" is selected again.
   - `aNewItemStartsAFreshSession`: a segment skipped in item A is skipped again in item B with the same segment; the watch session recorded for A ends before B's starts (two `watchSessions` rows), and `close()` records B's.
   - `closeEndsTheSession`: after `close`, engine state changes do not record progress.
   - Existing `ControllerTest`, `PlanTest`, `ControlsTest`, `OptionsTest` cases pass unchanged.
6. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*ControllerTest*' --tests '*PlanTest*' --tests '*OptionsTest*' --tests '*ControlsTest*' --tests '*PlaybackMarkersTest*' --tests '*ManagerTest*' --tests '*SleepTimerTest*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test -f core/src/commonMain/kotlin/player/PlaybackSession.kt
! grep -nE 'private (val|var) (handled|wasPlaying|subtitleApplied|lastRecordMillis|subtitleLanguage|preparedTranslation|meter|sessionStartMillis)\b' core/src/commonMain/kotlin/player/Controller.kt
test "$(grep -c 'engine.load(' core/src/commonMain/kotlin/player/Controller.kt)" = 1
! grep -n 'if (np.live) 1f else' core/src/commonMain/kotlin/player/Controller.kt
! grep -nE 'NowPlaying\(item, false' core/src/commonMain/kotlin/player/Controller.kt
! grep -rn 'PlayerController' core/src/commonMain/kotlin/diagnostics
grep -q 'Diagnostics.watchPlayback(controller.nowPlaying' desktopApp/src/main/kotlin/Main.kt
grep -q 'Diagnostics.watchPlayback(controller.nowPlaying' androidApp/src/main/kotlin/MainActivity.kt
```

## Risks
- Order inside `start` matters: the old session must be saved (`saveProgress`, `saveSession`) before the new one replaces it, and `onState` may run between the new `NowPlaying(item)` and the end of the load; it returns early while `np.loading`, as today.
- Behaviour change by design: a reload now plays at the session's speed. Before, it took the engine's speed, which equals it unless the engine changed speed on its own.
- `session` is read from the engine callbacks and the UI calls; all run on the controller's scope (the main thread), as the old fields did. Keep it a plain `var`, not a flow.
- Lines in this plan are from before 001.3 merged; find functions by name.
- This wave has one plan; no sibling. Do not touch the UI, `Options.kt`, `Controls.kt`, the engines or `FakeEngine.kt` beyond what a test needs.
