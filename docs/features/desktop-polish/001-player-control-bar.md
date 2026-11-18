---
id: 001.2
title: Player - one bottom control bar (seek bar on top, one row of controls), gear and overflow menus
wave: 001
depends_on: []
---

## Goal
Grill Q2: replace the player's three stacked control zones (top title row, centred play buttons, seek bar + time row + a long row of icon buttons) with one bottom overlay like typical players: the seek bar on top and one row below it. Left: previous, play/pause, next, volume, time. Right: captions, gear (speed/quality), queue, fullscreen. One shared gradient; the whole overlay fades as one unit.

## Scope
In: `Controls` and the layout switch in `player/PlayerScreen.kt`, new player strings.
Not in: the seek bar itself (`SeekBar.kt`), pickers (`Pickers.kt`), shortcuts, engines, the mini/floating players. Like / watch later / save (003.1) will be added to the overflow menu this plan creates; do not add them here. Creator links (002.1) are not in this plan.

## Files
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_player.xml`

## Steps
Context: read `AGENTS.md`, `PlayerScreen.kt` in full (`PlayerScreen`, `Controls`, `Details`, the `Menu` enum, `AnimatedVisibility(controlsVisible || !playing)`), and `Pickers.kt` (`SpeedMenu`, `QualityMenu`, `AudioMenu`, `SubtitleMenu`: each a `DropdownMenu` taking `expanded`/`onDismiss`, anchored to the `Box` it sits in). `EngineState` has `volume: Float` (0..1) and `muted`; the engine has `setVolume`, `setMuted`. Keep every existing feature reachable (speed, quality, audio track, audio only, subtitles, download states, screenshot, stats, theater, fullscreen, live chip, chapter title). All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. Strings (`strings_player.xml`): `player_volume` = `Volume`, `player_mute` = `Mute`, `player_unmute` = `Unmute`, `player_settings` = `Settings`, `player_more` = `More`, `player_queue_show` = `Show queue`, `player_queue_hide` = `Hide queue`.
2. `Menu` enum becomes `{ Settings, Speed, Quality, Audio, Subtitles, More }`.
3. Rewrite `Controls` as a `Box(Modifier.fillMaxSize())` (keep `CompositionLocalWhite`; drop the full-screen `0x80000000` scrim):
   - Top, `Alignment.TopStart`: a `Row` with `Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))` background: collapse button, the title (`weight(1f)`, one line, ellipsis), then `Box { IconButton(⋮ Icons.Default.MoreVert, player_more) + DropdownMenu(menu == Menu.More) }`. The More menu holds, as `DropdownMenuItem`s with leading icons and the existing labels: the download entry (same four states and the same enabled/disabled logic as today's download button; it is only listed when `!n.live`), screenshot (when `!n.audioOnly`), stats, and theater (when `wide && !fullscreen`). Each closes the menu.
   - Bottom, `Alignment.BottomStart`: one `Column(Modifier.fillMaxWidth())` with `Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))` background and `padding(start = 8.dp, end = 8.dp, top = 32.dp)`: the existing `SeekBar(...)` call unchanged, then one `Row(verticalAlignment = CenterVertically)`:
     - left: previous, play/pause, next (the existing buttons and labels); `VolumeControl` (below); the live chip or `formatTime(position) / formatTime(duration)` exactly as today; the chapter title (`chapterAt`) in `Modifier.weight(1f)` with ellipsis, or `Spacer(Modifier.weight(1f))` when there is none.
     - right: captions `Box` (only when `es.subtitleTracks.isNotEmpty()`, the existing button + `SubtitleMenu`); gear `Box` with `IconButton(Icons.Default.Settings, player_settings) { setMenu(Menu.Settings) }`, and in the same `Box` a `DropdownMenu(menu == Menu.Settings)` with entries Speed (trailing text `"${es.speed}x"`, only when not live), Quality, Audio (only when `audio.size >= 2`), and Audio only (trailing `Checkbox(n.audioOnly, null)`, toggles `controller.setAudioOnly`). Choosing Speed / Quality / Audio sets `menu` to `Menu.Speed` / `Menu.Quality` / `Menu.Audio`, and the existing `SpeedMenu` / `QualityMenu` / `AudioMenu` calls move into the same gear `Box` so they open where the gear is. Then the queue toggle (`IconButton`, `Icons.AutoMirrored.Filled.QueueMusic`, label `player_queue_hide` / `player_queue_show` by `queueOpen`, calls `onQueue`), then fullscreen (existing).
   - `@Composable private fun VolumeControl(es: EngineState, engine: PlayerEngine, wide: Boolean)`: an `IconButton` toggling `engine.setMuted(!es.muted)` with `Icons.AutoMirrored.Filled.VolumeOff` (label `player_unmute`) when `es.muted || es.volume == 0f`, else `VolumeUp` (label `player_mute`); when `wide`, a `Slider(if (es.muted) 0f else es.volume, { engine.setMuted(false); engine.setVolume(it) }, Modifier.width(96.dp).semantics { contentDescription = <player_volume> })` with white thumb/active track colours. Use the engine type the file already gets from `player.platform.engine`.
   - New `Controls` parameters: `queueOpen: Boolean`, `onQueue: () -> Unit`. Drop parameters that become unused.
4. `PlayerScreen`: `var queueOpen by rememberSaveable { mutableStateOf(true) }`, passed with `onQueue = { queueOpen = !queueOpen }`. Layout: `fullscreen` unchanged; `wide && !theater && queueOpen` → today's `Row` with the side queue; `wide && !theater` (queue closed) → the `Column` with video + `Details` and no queue; otherwise today's `Column`, with the queue below only when `queueOpen`.
5. Check by reading: every action of the old controls has a place; no `Text("...")` literals; the centred play row is gone; `AnimatedVisibility` still wraps the whole `Controls`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'Menu.Settings' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'Menu.More' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'player_queue_hide' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'fun VolumeControl' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'player_settings' ui/src/commonMain/composeResources/values/strings_player.xml
```

## Risks
- On a phone the bottom row must fit 360dp: no slider when not `wide`; the chapter title takes the leftover space and ellipsizes.
- `DropdownMenu`s anchor to their parent `Box`; keep the picker menus inside the gear `Box`, or they open at the overlay's corner.
- A click on the overlay's transparent middle must still reach the video's tap handler (controls hide on tap): do not give the middle of the `Box` a click handler.
- Do not edit `Pickers.kt`, `SeekBar.kt` or `PlayerKeys.kt`.
