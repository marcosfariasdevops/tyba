---
id: 003.5
title: Keyboard shortcut map (core, tested), key-event adapter and stats overlay (UI)
wave: 003
depends_on: [001.1]
---

## Goal
The fixed player shortcuts of grill §9 as a pure, unit-tested mapping in `:core`, a Compose modifier that turns key events (desktop and Android hardware keyboards) into those actions, and the stats overlay (assumption: resolution, codec, fps, dropped frames, buffer, bitrate, stream kind).

## Scope
In: `Shortcuts.kt` (core) + test, `PlayerKeys.kt` (ui adapter), `StatsOverlay.kt`, stats strings.
Not in: executing the actions (004.1 maps each to controller/platform calls), remapping (not in v1).

## Files
- `core/src/commonMain/kotlin/player/Shortcuts.kt`
- `core/src/commonTest/kotlin/player/ShortcutsTest.kt`
- `ui/src/commonMain/kotlin/player/PlayerKeys.kt`
- `ui/src/commonMain/kotlin/player/StatsOverlay.kt`
- `ui/src/commonMain/composeResources/values/strings_stats.xml`

## Steps
Context: core package `io.gitlab.marcosfariasdev.tyba.core.player` (explicit `public`); ui package `io.gitlab.marcosfariasdev.tyba.ui.player`; 001.1 `PlaybackStats(width, height, videoCodec, audioCodec, fps, droppedFrames, bufferMillis, bitrate, streamKind)`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `Shortcuts.kt`:
   ```kotlin
   public sealed interface PlayerAction {
       public data object TogglePlay : PlayerAction
       public data class SeekBy(val millis: Long) : PlayerAction
       public data class SeekToFraction(val fraction: Float) : PlayerAction
       public data class Volume(val delta: Float) : PlayerAction
       public data object ToggleMute : PlayerAction
       public data object ToggleFullscreen : PlayerAction
       public data object ToggleTheater : PlayerAction
       public data object ToggleSubtitles : PlayerAction
       public data class FrameStep(val forward: Boolean) : PlayerAction
       public data class Speed(val up: Boolean) : PlayerAction
       public data object Next : PlayerAction
       public data object Previous : PlayerAction
       public data object Screenshot : PlayerAction
       public data object ToggleStats : PlayerAction
   }
   /** [key] is a single printed character ("k", ",", "<", "5") or one of "Space", "Left", "Right", "Up", "Down". */
   public fun shortcutFor(key: String, shift: Boolean, ctrl: Boolean, alt: Boolean = false): PlayerAction?
   ```
   Table (grill §9): `Space`/`k` TogglePlay; `j`/`l` SeekBy(∓10 000); `Left`/`Right` SeekBy(∓5 000); `Up`/`Down` Volume(±0.05); `f` ToggleFullscreen; `t` ToggleTheater; `m` ToggleMute; `c` ToggleSubtitles; `,`/`.` FrameStep(back/forward); `<`/`>` (or `,`/`.` with shift) Speed(down/up); `0`–`9` SeekToFraction(n / 10); `Shift+N`/`Shift+P` Next/Previous (letters compare case-insensitively); `Ctrl+S` Screenshot; `i` ToggleStats. Ctrl or Alt with anything else → null (leave app shortcuts alone); unshifted `n`/`p` → null.
2. `ShortcutsTest.kt`: every row of the table, `Shift+,` == `<`, `Ctrl+k` → null, `N` without shift → null, `S` without ctrl → null.
3. `PlayerKeys.kt`: `fun Modifier.playerShortcuts(onAction: (PlayerAction) -> Unit): Modifier = onPreviewKeyEvent { … }` handling only `KeyEventType.KeyDown`; map `Key.Spacebar` → "Space", `Key.DirectionLeft/Right/Up/Down` → "Left"/…, `Key.A`..`Key.Z` → letters, `Key.Zero`..`Key.Nine` (and `NumPad0..9`) → digits, `Key.Comma` → ",", `Key.Period` → "." (shift handled by `shortcutFor`); call `shortcutFor(name, isShiftPressed, isCtrlPressed, isAltPressed)`; return true (consumed) when an action fired. Say in its KDoc that the caller must give the player a `FocusRequester` plus `focusable()` so key events reach it.
4. `StatsOverlay.kt`: `@Composable fun StatsOverlay(stats: PlaybackStats, modifier: Modifier = Modifier)`: a translucent black rounded box (`Color(0xB3000000)`), white `bodySmall` monospace text, one line per known value: "Resolution 1920×1080", "Video codec …", "Audio codec …", "FPS 29.97", "Dropped frames 3", "Buffer 12.3 s", "Bitrate 2.5 Mbps", "Stream dash". Labels from `strings_stats.xml` (keys `stats_*`, values formatted with `%1$s`); skip null values.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ShortcutsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm :ui:compileAndroidMain
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/StatsOverlay.kt
```

## Risks
- Keyboard layouts where `<` is its own key report `Key.Unknown` plus a character on some platforms; map `utf16CodePoint` for `<`/`>` as a fallback when the key is unknown.
- Only these files: the player screen (004.1) wires the modifier and overlay.
