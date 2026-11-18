---
id: 001.3
title: Mini player controls over video get a fixed dark scrim and shadowed white icons
wave: 001
depends_on: []
---

## Goal
Grill item 4 / answer Q6. The mini player's buttons drawn over the video or thumbnail are hard to see on bright frames. Put a fixed dark gradient scrim behind every control that sits over the picture and draw those icons white with a subtle shadow. No colour sampling.

## Scope
In: the controls drawn over the picture in the desktop/tablet floating mini player (`FloatingPlayer` in `DesktopShell.kt`: the Close button at the top end, the audio-only badge at the bottom start) and, if any control sits over the picture in the phone `MiniPlayer` (today none: its buttons are on the Surface row), the same treatment there.
Not in: the full player's controls (`PlayerScreen.kt`, owned by 001.4/002.2), the buttons on the card's surface row (they sit on an opaque surface and are fine), colour sampling, theme tokens in `Theme.kt` (owned by 001.4 in this wave).

## Files
- `ui/src/commonMain/kotlin/DesktopShell.kt`
- `ui/src/commonMain/kotlin/player/MiniPlayer.kt` (only if a control is found over the picture)
- `ui/src/jvmTest/kotlin/FloatingPlayerScrimTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `ui/src/commonMain/kotlin/DesktopShell.kt` (`FloatingPlayer`, at the end of the file), `ui/src/commonMain/kotlin/player/MiniPlayer.kt`, `ui/src/commonMain/kotlin/Theme.kt` (`Scrim`, `OnScrim`; read only), `ui/src/commonMain/kotlin/Media.kt` (`BadgeBox`, the LIVE top gradient at ~line 232 is the gradient style to match), `ui/src/commonMain/kotlin/Components.kt` (`IconAction` signature), `ui/src/jvmTest/kotlin/TestHost.kt` (`TestHost`, `testPlayerUi`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. In `DesktopShell.kt`, inside the 16:9 `Box` of `FloatingPlayer`, after the video/thumbnail and before the overlaid controls, draw a top scrim: `Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(56.dp).testTag("floating-player-scrim").background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))))`. When the audio-only badge shows, it already sits in a `BadgeBox`-like container; if it does not have its own dark background, add a matching bottom gradient (`Alignment.BottomCenter`, reversed colours) behind it.
   Keep the constants local (`private val` in `DesktopShell.kt`), not in `Theme.kt`.
2. The Close icon: keep `tint = OnScrim` (white) and add a subtle shadow. Material `Icon` has no shadow parameter: draw the icon twice inside a `Box` (a copy tinted `Color.Black.copy(alpha = 0.5f)` offset by 1.dp x/y and cleared from semantics with `Modifier.clearAndSetSemantics {}`, then the white one on top), or use `Modifier.shadow` on a transparent circle behind it; pick whichever keeps one accessibility node with the existing content description. Wrap it in a small private composable (`ScrimIcon`) if both players need it.
3. Check `MiniPlayer.kt`: if any control (not only the `AudioOnlyBadge`) is drawn over the 112dp thumbnail/video box, apply the same scrim and icon; otherwise leave the file untouched.
4. Rendering note: on desktop, mpv_kmp may render through a heavyweight GL canvas (`MpvHardwareRenderView`) or a Skia bitmap (`MpvSoftwareRenderView`), chosen by `Mpv.renderMode`. The Close button is already drawn over the surface, so overlays work in the mode the app uses; do not change the render mode here.
5. `FloatingPlayerScrimTest.kt` (new, `@OptIn(ExperimentalTestApi::class)`, `runComposeUiTest`): build `val library = testLibrary()`, render `TestHost(library) { FloatingPlayer(LocalPlayerUi.current, Modifier) }` after making the player have something now playing. `FloatingPlayer` returns early when `nowPlaying` is null; open an item through the test player's controller (`LocalPlayerUi.current.controller.open(PlayItem(...))` in a `LaunchedEffect`, or the controller's own API as `PlayerGesturesTest`/`PartsTest` do it: read them first and copy their approach). Assert the `floating-player-scrim` node exists and the Close button (by its content description from `Res.string.miniplayer_close`) is displayed. If making `nowPlaying` non-null in a test proves impossible without engine changes, drop the test and say so in the commit message; the compile and the full `:ui:jvmTest` remain the gate.
6. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest :desktop:compileKotlinJvm
grep -q 'floating-player-scrim' ui/src/commonMain/kotlin/DesktopShell.kt
grep -q 'verticalGradient' ui/src/commonMain/kotlin/DesktopShell.kt
```

## Risks
- 002.2 (player goes dark) may touch `FloatingPlayer`'s `VideoSurface` condition later; keep the scrim a separate sibling `Box` so that change merges cleanly.
- Do not add new strings: the scrim is decorative and the icons keep their existing labels.
