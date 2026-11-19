---
id: 001.4
title: Expanded player video capped at 70% of the window height, centred; side panel beside it above 1200dp
wave: 001
depends_on: []
---

## Goal
Grill item 7 / answer Q5. After clicking a video on desktop the expanded player's video fills the whole column width and is too big. Cap the video at about 70% of the available height, keep 16:9, centre it horizontally. On windows wider than 1200dp the details/side panel sits beside the player; below that it stacks under it.

## Scope
In: the non-fullscreen layouts of `PlayerScreen` (side-by-side and stacked; theater mode too), a pure sizing function with a unit test, one `Sizes` token.
Not in: fullscreen (video stays `fillMaxSize()`), the music player (`MusicPlayer.kt`), the floating/mini players, the black-video bug (002.2, which also edits `PlayerScreen.kt` after this merges), Android-specific behaviour beyond what the shared layout gives.

## Files
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/player/PlayerLayout.kt` (new)
- `ui/src/commonMain/kotlin/Theme.kt` (one `Sizes` token)
- `ui/src/jvmTest/kotlin/PlayerLayoutTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `ui/src/commonMain/kotlin/player/PlayerScreen.kt` (`PlayerScreen`: the `BoxWithConstraints`, the `video` lambda and the final `when` with three branches; `Controls` and how it uses `wide`), `ui/src/commonMain/kotlin/Theme.kt` (`Sizes`), `ui/src/jvmTest/kotlin/PlayerGesturesTest.kt` (a test in this module). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Theme.kt` `Sizes`: add `val playerSideWindow = 1200.dp // why: from this window width the expanded player puts its details/side panel beside the video` next to `sidePanel`.
2. `player/PlayerLayout.kt` (new, `internal`):
   ```kotlin
   internal const val PLAYER_MAX_HEIGHT_FRACTION = 0.7f
   /** The 16:9 video box for a column [width] wide in a player [height] tall: as wide as the column, but never taller than 70% of [height]. */
   internal fun playerVideoSize(width: Dp, height: Dp): DpSize
   ```
   `w = min(width, height * 0.7f * 16f / 9f)`, `h = w * 9f / 16f`; negative or zero inputs give `DpSize.Zero`.
3. `PlayerScreen.kt`:
   - Inside the `BoxWithConstraints`, compute `val sideBySide = maxWidth > Sizes.playerSideWindow` and use it instead of `wide` in the layout `when` (`sideBySide && !theater && panelOpen -> Row(...)`). Keep passing `wide` to `Controls` for everything it uses it for, except the theater toggle: theater only makes sense when the panel can sit beside the video, so pass `sideBySide` where `Controls` decides to show the theater toggle/menu item (read `Controls`; if `wide` is used only for theater, pass `sideBySide` as `wide`).
   - Side-by-side branch: the left column is `maxWidth - Sizes.sidePanel` wide; size the video with `playerVideoSize(maxWidth - Sizes.sidePanel, maxHeight)` and `Modifier.size(...)`, wrapped in a `Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter)` (or `Alignment.CenterHorizontally` in the Column) so it is centred; `Details` stay full column width below it. Background around the video stays the screen's surface.
   - Stacked branch (and theater): `playerVideoSize(maxWidth, maxHeight)`, centred the same way; `Details` and the stacked `SidePanel` follow below as now.
   - `fullscreen -> video(Modifier.fillMaxSize())` stays unchanged.
   - Do not change how many times or where `video(...)` is called beyond the modifier (002.2 handles surface identity).
4. `PlayerLayoutTest.kt` (new, plain `kotlin.test`, no Compose rule needed): 1600x900 dp column -> height 630dp (0.7 x 900), width 1120dp; 400x900 (phone portrait) -> width 400, height 225 (width-bound); 1240x1000 -> width 1240, height 697.5 (not capped since 0.7 x 1000 = 700); zero -> `DpSize.Zero`. Compare with a tolerance of 0.5dp.
5. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*PlayerLayoutTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest :desktop:compileKotlinJvm :ui:compileAndroidMain
grep -q 'playerSideWindow' ui/src/commonMain/kotlin/Theme.kt
grep -q 'playerVideoSize' ui/src/commonMain/kotlin/player/PlayerScreen.kt
```

## Risks
- The video `Box` carries the tap/gesture handlers and the controls overlay; keep them on the sized box so controls stay over the picture, not the whole width.
- Between 840 and 1200dp the side panel now stacks below the video (a change for landscape tablets); this is what the grill asked for.
