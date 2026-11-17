---
id: 004.1
title: UI - full player screen (controls, pickers, chapters, segments toast, queue panel, theater/fullscreen, shortcuts, stats, live)
wave: 004
depends_on: [003.1, 003.2, 003.3, 003.5, 002.3]
---

## Goal
The expanded player (grill §1, §4–§9, §11, assumptions): video on top with auto-hiding controls, then title, creator, description and the chapter list; quality / audio / subtitle / speed pickers; audio-only toggle; skip-segment toast with Undo and the ask prompt; a queue panel that reorders, removes and clears; theater mode (desktop/wide) and fullscreen; keyboard shortcuts; screenshot; stats overlay; live with a "Live" button.

## Scope
In: replace the body of the 003.1 stub `PlayerScreen.kt` (same signature), a new `QueuePanel.kt`, `strings_player.xml`; delete `strings_player_stub.xml`.
Not in: `App.kt`, `MiniPlayer.kt` (004.3), `FeedScreen.kt` (004.2), controller or engine changes.

## Files
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/player/QueuePanel.kt`
- `ui/src/commonMain/composeResources/values/strings_player.xml`
- `ui/src/commonMain/composeResources/values/strings_player_stub.xml` (delete)

## Steps
Context (merged): 003.1 `PlayerUi(library, controller, platform)` with `expanded`, `PlayerController` (`nowPlaying`, `notices`, `togglePlay`, `seekTo`, `seekBy`, `seekToFraction`, `goLive`, `setSpeed`, `stepSpeed`, `setQuality`, `setAudioLanguage`, `setAudioOnly`, `acceptSkip`, `undoSkip`, `next`, `previous`, `open`), `SPEEDS`, `qualityChoices(np, state)`, `PlayerNotice.{Skipped, AskSkip, Failed}`, `NowPlaying(item, loading, error, detail, streams, segments, live, quality, audioLanguage, audioOnly)`; `platform.engine.state` (`EngineState`), `platform.VideoSurface`, `fullscreen`/`setFullscreen`, `inPictureInPicture`, `screenshot()`; engine `setVolume`, `setMuted`, `selectSubtitle`, `frameStep`. 003.2 `SeekBar(...)`, `formatTime`, `chapterAt`, `segmentLabel`. 003.3 `QualityMenu`, `AudioMenu`/`AudioOption`, `SubtitleMenu`, `SpeedMenu`, `languageLabel`. 003.5 `Modifier.playerShortcuts { action -> }`, `PlayerAction.*`, `StatsOverlay(stats)`. 002.1 `audioLanguagesOf(streams)`. 002.3 `Library.queue()`, `removeFromQueue`, `moveInQueue`, `clearQueue`. Read those files first. `:ui` package `io.gitlab.marcosfariasdev.tyba.ui.player`, strings keys `player_*`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `QueuePanel.kt`: `@Composable fun QueuePanel(library: Library, onPlay: (QueueEntry) -> Unit, modifier: Modifier = Modifier)`: header "Up next" with a "Clear" `TextButton` (disabled when empty); a `LazyColumn` of entries (title, creator) with move-up / move-down `IconButton`s (`moveInQueue(id, index ∓ 1)`; buttons instead of drag, which also works with a keyboard) and remove; tap → `onPlay(entry)`. Empty: "The queue is empty. Use “Add to queue” on any item."
   `PlayerScreen` calls `QueuePanel(player.library, onPlay = { scope.launch { player.library.removeFromQueue(it.id); controller.open(it.toPlayItem()) } })`.
2. `PlayerScreen.kt` state: `np` (`controller.nowPlaying`), `es` (`engine.state`), `fullscreen`, `inPip` (all `collectAsState`), `var theater by remember`, `var showStats by remember`, `var controlsVisible`, a `SnackbarHostState`, `rememberCoroutineScope()`, a `FocusRequester` (request focus in `LaunchedEffect(Unit)`).
3. Layout:
   - `inPip` → only `platform.VideoSurface(Modifier.fillMaxSize())`.
   - `fullscreen` → video fills the screen with the controls overlay.
   - Otherwise `BoxWithConstraints`: wide (`maxWidth >= 840.dp`) and not theater → `Row { Column(weight 1) { video 16:9; details }; QueuePanel(width 360.dp) }`; theater or narrow → `Column(verticalScroll) { video full width 16:9; details; QueuePanel }`. Show the theater toggle only when wide.
   - Video box: `platform.VideoSurface(Modifier.fillMaxSize())`, the controls overlay on top, `StatsOverlay(es.stats)` top-start when `showStats`, a centered `CircularProgressIndicator` while `np.loading || es.buffering`, and `np.error` as centered text with a "Retry" button (`controller.open(np.item)`).
4. Controls overlay (fade with `AnimatedVisibility`; visible on pointer move or tap, hidden 3 s after the last interaction while playing; always visible when paused):
   - Top: collapse (`Icons.Default.KeyboardArrowDown`, calls `onCollapse`, or leaves fullscreen first), title.
   - Center: previous, play/pause, next (`scope.launch { controller.previous()/next() }`).
   - Bottom: `SeekBar(es.positionMillis, es.durationMillis, es.bufferedMillis, np.detail?.chapters.orEmpty(), np.segments, onSeek = controller::seekTo, seekableStartMillis = es.seekableStartMillis)`; time text `formatTime(pos) / formatTime(dur)` (live: "Live" chip instead of the duration, filled when `es.atLiveEdge`, tap → `controller.goLive()`); the current chapter title (`chapterAt`); a button row: speed (hidden when live; `SpeedMenu(SPEEDS, es.speed)`), quality (`QualityMenu(qualityChoices(np, es), np.quality)` → `setQuality`), audio (shown when there are ≥ 2 options: from `audioLanguagesOf(np.streams)` if non-empty, else `es.audioTracks` languages; `AudioOption(id = language, label = languageLabel(language))` → `controller.setAudioLanguage`), subtitles (when `es.subtitleTracks` non-empty; `SubtitleMenu` → `engine.selectSubtitle`), audio only (toggle → `setAudioOnly`), screenshot (hidden in audio only), stats, theater (wide only), fullscreen. Every icon button has a content description string.
5. Details below the video: title (`titleLarge`), creator, `detail.description` collapsed to 3 lines with "Show more"/"Show less", and a "Chapters" list (each `formatTime(start)` + title; tap → `seekTo`; highlight the current one).
6. Notices: `LaunchedEffect(Unit) { controller.notices.collect { … } }` → snackbars: `Skipped(seg)` "Skipped: %1$s" (`segmentLabel`) with action "Undo" → `undoSkip(seg)`; `AskSkip(seg)` "Skip %1$s?" with action "Skip" → `acceptSkip(seg)` (`SnackbarDuration.Long`); `Failed(msg)` shows `msg`. Screenshot: "Saved to %1$s" or "Couldn't save the screenshot".
7. Keys: on the root `Modifier.focusRequester(fr).focusable().onPreviewKeyEvent { Esc: leave fullscreen, else collapse; true } .playerShortcuts { a -> … }` with: TogglePlay, SeekBy → `seekBy`, SeekToFraction, Volume → `engine.setVolume((es.volume + d).coerceIn(0f, 1f))`, ToggleMute, ToggleFullscreen → `platform.setFullscreen(!fullscreen)`, ToggleTheater, ToggleSubtitles (selected → null, else first track), FrameStep (only when paused), Speed → `stepSpeed`, Next/Previous, Screenshot, ToggleStats. Any key also shows the controls.
8. Delete `strings_player_stub.xml` and make sure nothing references `player_stub_*`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/PlayerScreen.kt ui/src/commonMain/kotlin/player/QueuePanel.kt
! grep -rn 'player_stub_' ui/src
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :android:assembleDebug
```

## Risks
- Do not edit `App.kt` here (004.2 owns it in this wave).
- Keep exactly one `VideoSurface` composed (the mini-player is hidden while expanded, 003.1).
- `BoxWithConstraints` plus `verticalScroll` around a fixed 16:9 video is fine; do not put the `LazyColumn` of `QueuePanel` inside a vertical scroll (give it a fixed height in the narrow layout, e.g. `heightIn(max = 480.dp)`).
