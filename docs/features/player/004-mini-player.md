---
id: 004.3
title: UI - mini-player (bottom bar / under the rail content) with video, progress and controls
wave: 004
depends_on: [003.1, 003.2]
---

## Goal
Leaving the player shows a mini-player and playback continues (grill §6): a small video (or the thumbnail for audio), title, creator, a thin progress bar, play/pause, next, close; tap expands the player.

## Scope
In: replace the body of the 003.1 stub `MiniPlayer.kt` (same signature `MiniPlayer(player: PlayerUi, modifier: Modifier = Modifier)`), `strings_miniplayer.xml`; delete `strings_miniplayer_stub.xml`.
Not in: where it is placed (`App.kt`, done in 003.1), the full player (004.1).

## Files
- `ui/src/commonMain/kotlin/player/MiniPlayer.kt`
- `ui/src/commonMain/composeResources/values/strings_miniplayer.xml`
- `ui/src/commonMain/composeResources/values/strings_miniplayer_stub.xml` (delete)

## Steps
Context (merged): 003.1 `PlayerUi(library, controller, platform)` with `expanded`, `controller.nowPlaying` (`NowPlaying(item, loading, audioOnly, live, …)`), `togglePlay()`, `next()` (suspend), `close()` (suspend); `platform.engine.state` (`positionMillis`, `durationMillis`, `bufferedMillis`, `playing`, `buffering`, `stats.height`); `platform.VideoSurface(modifier)`. 003.2 `SeekBar(..., compact = true)`. Coil 3 `AsyncImage`. Strings keys `miniplayer_*`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. Layout: a `Surface(tonalElevation = 3.dp)` `Column`: on top `SeekBar(pos, dur, buffered, emptyList(), emptyList(), onSeek = {}, compact = true)` (display only; live: hide it); then a `Row` (height 64 dp, clickable → `player.expanded = true`): a 16:9 box 112 dp wide showing `platform.VideoSurface(...)` when video is playing (not `audioOnly` and `stats.height != null`), else `AsyncImage(item.thumbnail)` (why: the desktop renderer needs a composed surface to keep drawing video; 002.5 risk); title (1 line) and creator (1 line); `IconButton`s play/pause (or a small progress indicator while buffering), next (`scope.launch { controller.next() }`), close (`scope.launch { controller.close() }`). Content descriptions from strings.
2. Delete `strings_miniplayer_stub.xml`; nothing may reference `miniplayer_stub_*`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/MiniPlayer.kt
! grep -rn 'miniplayer_stub_' ui/src
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- Only this file and its strings; `App.kt` and `PlayerScreen.kt` belong to siblings.
