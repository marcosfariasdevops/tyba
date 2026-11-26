---
id: 002.1
title: The playback session decides each engine tick; the controller performs it
wave: 002
depends_on: [001.1]
---

## Goal
`core/src/commonMain/kotlin/player/PlaybackSession.kt` is a bag of mutable fields (`handled`, `meter`, `wasPlaying`, `lastRecordMillis`, `subtitleApplied`, plus the load settings `subtitleLanguage`, `translation`, `speed`, `relay`). The rules that read and write them live in `PlayerController` (`core/src/commonMain/kotlin/player/Controller.kt`): `onState` (record every 5 s and on pause, the live and still-loading guards, wait until the video really plays before recording or skipping (fixes `20ccb5e4`, `a6239d4b`), skip or ask once per segment, apply the captions pick once per load), `apply` (`s.subtitleApplied = false`), `saveSession` (`s.meter.watchedMillis`) and the loop branch of `onEvent` (`session?.handled?.clear()`, fix `b26c0d3e`). None of it can be tested without a `FakeEngine`, a Library and coroutines.

Deepen `PlaybackSession` so that, given one engine state tick and the time, it returns what to do: pick the captions, record progress, save the watch session, skip to a time or ask about a segment. The clock is a parameter (the controller passes `library.clock()`), `decideSkip` (`Segments.kt:76`, already pure) is called from inside it, and the controller only performs the effects. 001.1 (navigation) is merged before this starts and changed `Controller.kt`'s navigation code; nothing in this plan touches that code, so find the functions by name.

## Scope
In scope:
- `PlaybackSession.kt`: the tick rule (`tick`), `loaded()`, `looped()`, the watched time, the `Tick` result, the constant `RECORD_EVERY_MILLIS` (moved from `Controller.kt`).
- `Controller.kt`: `onState`, `apply`, `saveSession`, the loop branch of `onEvent` become thin callers. `start`, `reload`, `selectSubtitle`, `translateSubtitles`, `setSpeed` keep using the load settings (`subtitleLanguage`, `translation`, `speed`, `relay`) as fields; those are configuration of a load, not tick rules, and stay `var`s.
- New `core/src/commonTest/kotlin/player/PlaybackSessionTest.kt`.

Behaviour to preserve (read from the current `onState`, `apply`, `saveSession`, `onEvent`; every item stays true):
1. `onState` does nothing while nothing plays, while the item loads (`np.loading`), after it failed (`np.error != null`), before the engine reports `loaded`, or without a session.
2. Captions: on the first tick of a load whose `subtitleTracks` is not empty, the captions pick is applied once (`subtitleTrack(es)?.let { engine.selectSubtitle(it.id) }`); every new load (`apply`, used by `start` and `reload`) arms it again. This happens before the `started` check.
3. Nothing below happens until `es.started` (the engine follows the picture).
4. The watch meter ticks on every started tick, advancing only while `playing && !buffering` (`WatchMeter.tick(now, advancing)`, step capped at 5 s by the meter).
5. Record: when the item was playing on the previous tick and is not now (a pause), or when it plays and 5 000 ms or more passed since the last record (the first interval counts from the session's start time): the record time moves to now; progress is recorded (`record(np, positionMillis, durationMillis)`) unless the item is live; the watch session is saved (`saveSession()`) also for live.
6. `wasPlaying` follows `es.playing` on every started tick (also for live).
7. Live items never skip; nothing below runs for them.
8. Skips wait for the video to really play: no decision while `!playing || buffering` (the `// why:` at the `if (!es.playing || es.buffering) return` line stays, moved into the session).
9. `decideSkip(positionMillis, segments, actions, handled)`: `Skip` marks the segment handled, logs `(tyba.player) skip <category> at <pos>ms to <to>ms`, seeks the engine to `toMillis` and emits `PlayerNotice.Skipped`; `Ask` marks it handled and emits `PlayerNotice.AskSkip`. Each segment is handled once per pass.
10. On `Ended` with loop on and not live, the segments are re-armed (handled cleared), then seek to 0 and play.
11. `saveSession()` records `recordWatch(np.item, s.startedAtMillis, watched millis)`.

No behaviour change is intended; if one appears, it is a bug in the refactor.

Not in scope: `Navigation.kt` and the navigation code of `Controller.kt` (001.1, merged; do not change); `Segments.kt` (`decideSkip` stays public and `SegmentsTest` keeps calling it); `WatchMeter` (`library/WatchSessions.kt`); `Engine.kt`, `FakeEngine`; the UI; `GLOSSARY.md`; `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`. 002.2 (action-runner) runs in parallel and only edits `ui` files.

## Files
- `core/src/commonMain/kotlin/player/PlaybackSession.kt`
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/PlaybackSessionTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #202` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read `PlaybackSession.kt`, and in `Controller.kt` the functions `start`, `apply`, `saveSession`, `saveProgress`, `record`, `onState`, `onEvent`, `selectSubtitle`, `translateSubtitles`, `subtitleTrack`, `setSpeed`, `reload`.

2. `PlaybackSession.kt`, the interface (all `internal`):
   ```kotlin
   // why: progress is saved while playing without a database write on every engine tick
   internal const val RECORD_EVERY_MILLIS: Long = 5_000L

   /** What one engine tick asks the controller to do; every field false/None is "nothing". */
   internal data class Tick(
       /** Apply the captions pick to the tracks the engine just reported. */
       val pickCaptions: Boolean = false,
       /** Record the position and duration of this tick as the item's progress. */
       val recordProgress: Boolean = false,
       /** Save the watch session ([PlaybackSession.watchedMillis]). */
       val saveWatch: Boolean = false,
       /** Skip, or ask about, a segment; already marked handled. */
       val skip: SkipDecision = SkipDecision.None,
   )

   internal class PlaybackSession(val item: PlayItem, val startedAtMillis: Long) {
       var subtitleLanguage: String = ""
       var translation: Subtitle? = null
       var speed: Float = 1f
       var relay: RelayProxy? = null
       /** Playing time measured so far (the watch session). */
       val watchedMillis: Long get()
       /** A new load of this session's item started: the captions pick applies again to its tracks. */
       fun loaded()
       /** The item starts over (loop): every segment is skipped or offered again. */
       fun looped()
       /** Decides engine tick [es] at [now] for an item that is [live], with its [segments] and the user's [actions]. */
       fun tick(es: EngineState, now: Long, live: Boolean, segments: List<Segment>, actions: Map<SegmentCategory, SegmentAction>): Tick
   }
   ```
   Make `handled`, `meter`, `wasPlaying`, `lastRecordMillis` and `subtitleApplied` private. `tick` implements items 1 (only the `!es.loaded` part; the `np` guards stay in the controller), 2-9 of the behaviour list, in that order: not loaded -> `Tick()`; captions flag; not started -> return the tick so far; meter; pause/interval record (`recordProgress = !live`, `saveWatch = true`, record time = now); live -> return; not playing or buffering -> return; `decideSkip(es.positionMillis, segments, actions, handled)`, adding a `Skip`'s or `Ask`'s segment to `handled` before returning it. Keep the `// why:` comments of `onState` with the lines they explain, and the class KDoc (update it to say the session decides each tick). Commit.

3. `Controller.kt`:
   - `apply(s, source, play)`: `s.loaded()` instead of `s.subtitleApplied = false`.
   - `saveSession()`: `library.recordWatch(np.item, s.startedAtMillis, s.watchedMillis)`.
   - `onState(es)`:
     ```kotlin
     val np = _nowPlaying.value ?: return
     if (np.loading || np.error != null) return
     val s = session ?: return
     val t = s.tick(es, library.clock(), np.live, np.segments, actions)
     if (t.pickCaptions) subtitleTrack(es)?.let { engine.selectSubtitle(it.id) }
     if (t.recordProgress) record(np, es.positionMillis, es.durationMillis)
     if (t.saveWatch) saveSession()
     when (val d = t.skip) {
         SkipDecision.None -> {}
         is SkipDecision.Skip -> {
             println("(tyba.player) skip ${d.segment.category} at ${es.positionMillis}ms to ${d.toMillis}ms")
             engine.seekTo(d.toMillis)
             _notices.emit(PlayerNotice.Skipped(d.segment))
         }
         is SkipDecision.Ask -> _notices.emit(PlayerNotice.AskSkip(d.segment))
     }
     ```
   - `onEvent`, loop branch: `session?.looped(); engine.seekTo(0); engine.play(); return`.
   - Delete `RECORD_EVERY_MILLIS` from `Controller.kt` (now in `PlaybackSession.kt`) and the `WatchMeter` import if unused.
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*ControllerTest*' --tests '*SegmentsTest*'`; every existing test passes unchanged (in particular `progressOnPause`, `watchSessionCountsPlayingTimeOnly`, `loopingAsksSegmentsAgainOnEveryPass`, `eachLoadAppliesTheCaptionsPickAgain`, `captionLanguageCarriesToNextItem`, `extensionItemSegments`, `liveAndSpeed`, `closeEndsTheSession`, `aNewItemStartsAFreshSession`). Commit.

4. `PlaybackSessionTest.kt` (package `io.gitlab.marcosfariasdev.tyba.core.player`): plain unit tests, no coroutines, no engine, no Library. `PlaybackSession(PlayItem("s", "a", ContentType.VIDEO, "t", "u"), startedAtMillis = 0)`; a helper `fun st(playing: Boolean, pos: Long = 1_000, started: Boolean = true, loaded: Boolean = true, buffering: Boolean = false, subs: List<Track> = emptyList()) = EngineState(loaded = loaded, started = started, playing = playing, buffering = buffering, positionMillis = pos, durationMillis = 60_000, subtitleTracks = subs)` (check `Track`'s constructor in `Engine.kt`); a sponsor segment 10-20 s (`Segment(10.0, 20.0, SegmentCategory.SPONSOR)`, check the constructor in `extension-api`) and `actions = SegmentCategory.entries.associateWith { SegmentAction.SKIP }`. Cases:
   - `nothingBeforeTheEngineLoads`: `tick(st(true, loaded = false), …)` is `Tick()`.
   - `captionsArePickedOncePerLoad`: not started, with one subtitle track: first tick `pickCaptions`, second not; after `loaded()` the next tick picks again; a tick with no tracks does not use up the pick.
   - `nothingIsRecordedOrSkippedUntilTheVideoStarts`: `started = false`, playing, position inside the segment: no record, no skip; `watchedMillis == 0`.
   - `recordsEveryFiveSecondsWhilePlaying`: playing ticks at now = 1 000, 4 999, 5 000, 9 999, 10 000: `recordProgress` and `saveWatch` exactly at 5 000 and 10 000.
   - `recordsOnPause`: playing at 1 000, paused at 2 000: the pause tick records; a second paused tick at 3 000 does not.
   - `liveSavesTheWatchButNotProgressAndNeverSkips`: live, playing, inside the segment, at 5 000: `saveWatch` true, `recordProgress` false, `skip == None`.
   - `skipsWaitUntilReallyPlaying`: inside the segment, paused -> `None`; buffering -> `None`; playing -> `Skip(segment, 20_000)`.
   - `eachSegmentIsHandledOncePerPass`: two playing ticks inside the segment: `Skip` then `None`; `looped()`; next tick `Skip` again.
   - `askIsOfferedOnce`: actions with SPONSOR -> ASK: `Ask(segment)` then `None`.
   - `watchTimeCountsPlayingOnly`: the sequence of `ControllerTest.watchSessionCountsPlayingTimeOnly` (13 playing ticks 1 s apart, a buffering tick, 30 s later a paused tick): `watchedMillis == 13_000`.
   Run the acceptance commands; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*PlaybackSessionTest*' --tests '*ControllerTest*' --tests '*SegmentsTest*' --tests '*MusicPlayerTest*' --tests '*NavigationTest*' --tests '*SleepTimerTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -nE 'subtitleApplied|lastRecordMillis|wasPlaying|handled|\.meter\.|RECORD_EVERY_MILLIS|decideSkip' core/src/commonMain/kotlin/player/Controller.kt
grep -q 'fun tick(' core/src/commonMain/kotlin/player/PlaybackSession.kt
```

## Risks
- The order of effects inside one tick matters for `progressOnPause` and the watch-session tests: captions, then record, then save the watch, then the skip, as today. Keep it.
- `tick` reads `now` only from its parameter; a `library.clock()` call left inside the session would make the tests depend on a Library.
- `subtitleTrack(es)` stays in the controller because it reads `NowPlaying.subtitleTranslation`; the session only says when to pick.
