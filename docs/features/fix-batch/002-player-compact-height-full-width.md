---
id: 002.5
title: "Player page: full width on a compact-height window"
wave: 002
depends_on: []
---

## Goal
Issue #399. On a phone in landscape the player page sits inside the Feed's frame (ADR 0058, 0073): pane margins, a rounded main card, 16dp of padding around a 16:9 video that is also capped by height. The video ends up narrow, between two borders. On a compact-height window (Material's height class COMPACT, under 480dp: phone landscape) the page drops the margins and the rounded frame so the video spans the whole window width; the controls respect display cutouts and system bar insets only (the existing `ExpandedPlayer` inset padding, unchanged). Tablet and desktop layouts (height class medium or expanded) stay exactly as they are.

## Scope
In: `PlayerScreen.kt` (the page's frame), one helper on `WindowAdaptiveInfo`, a test tag on the video, a new Compose UI test, a one-line amendment of ADR 0073.
Not in: `App.kt` (`ExpandedPlayer`, the rail card at line 466, which the expanded player already covers), fullscreen (already edge to edge), the mini/floating player, the music player, the side panel's own look, portrait phones (height is large there).

## Files
- `sharedUI/src/commonMain/kotlin/player/PlayerScreen.kt`
- `sharedUI/src/commonMain/kotlin/player/PlayerLayout.kt`
- `sharedUI/src/jvmTest/kotlin/PlayerCompactHeightTest.kt` (new)
- `docs/adr/0073-player-back-in-the-video-bar.md`

Sibling check (wave 002: #395 sync, #396 View menu, #397/#398 Settings and extension page, #391 Browse): none of those touch `player/PlayerScreen.kt` or `player/PlayerLayout.kt`. The shared frame files (`App.kt` with the rail card and `ExpandedPlayer`, `FeedScreen.kt`, `AdaptiveLayout.kt`, `Components.kt`) are deliberately NOT touched here, so a sibling that edits them (the View menu in the Feed bar, Browse) does not collide. The helper goes in `PlayerLayout.kt` rather than `AdaptiveLayout.kt` for that reason. The ADR 0073 file is touched by no other plan.

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #399`, except the last commit of this plan, which ends with `Closes #399`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: this plan adds none.
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (a wrapper that takes the lock), with targeted tasks; never `./gradlew`, never the full `check`.

### Where things are today (verified)
- `App.kt` `ExpandedPlayer(player, titleBar)` (~line 489): `Surface(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().windowInsetsPadding(bars)) { PlayerScreen(...) } }` with `bars = if (fullscreen) WindowInsets(0) else WindowInsets.systemBars.union(WindowInsets.displayCutout)`. So system bars and cutouts are already respected outside `PlayerScreen`; nothing to do there.
- `player/PlayerScreen.kt`, `fun PlayerScreen(player, onCollapse, titleBar)`:
  - line 285: `val window = currentWindowAdaptiveInfoV2()`; `val directive = calculatePaneScaffoldDirective(window)`; `multiPane = directive.maxHorizontalPartitions > 1`.
  - lines ~354-386: `val drawVideo: @Composable (Modifier) -> Unit = { m -> Box(m.background(Color.Black).pointerInput(...)...` the video box (surface, gestures, controls). It is wrapped in `movableContentOf` (`val video = remember { movableContentOf<Modifier> { m -> latest.value(m) } }`); keep it one call site shape.
  - lines ~462-510, the frame:
    ```kotlin
    val framed = !fullscreen
    Column(Modifier.fillMaxSize().background(if (framed) MaterialTheme.colorScheme.surfaceContainer else Color.Black)) {
        if (framed) {
            if (titleBar) WindowButtonStrip() else Spacer(Modifier.height(Spacing.sm))
        }
        SidePaneScaffold(
            ...
            modifier = Modifier.weight(1f).then(if (framed) Modifier.padding(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.sm) else Modifier),
            ...
            main = {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    if (fullscreen) {
                        video(Modifier.fillMaxSize())
                    } else {
                        Surface(Modifier.fillMaxSize(), shape = MaterialTheme.shapes.large) {
                            val inner = Spacing.md
                            val videoHeight = playerVideoHeight(maxWidth - inner * 2, maxHeight - inner * 2, s.theater)
                            val below = maxOf(maxHeight - videoHeight - inner, maxHeight / 2)
                            SideEffect { sheetHeight = below }
                            val videoWidth = minOf(maxWidth - inner * 2, videoHeight * 16f / 9f)
                            Column(Modifier.fillMaxSize().verticalScroll(page).padding(inner), horizontalAlignment = Alignment.CenterHorizontally) {
                                video(Modifier.height(videoHeight).width(videoWidth).clip(MaterialTheme.shapes.large))
                                if (n != null) Details(n, comments, seekFromPage, ..., page, Modifier.widthIn(max = Sizes.playerColumnMax).fillMaxWidth())
                            }
                        }
                    }
                }
            },
            side = { ... Surface(Modifier.fillMaxSize(), shape = if (levitated) RectangleShape else MaterialTheme.shapes.large, ...) ... },
    ```
  So the frame is: the top `Spacer`/`WindowButtonStrip`, the scaffold's 8dp side and bottom padding, the main `Surface` rounded `large`, the 16dp `inner` padding, and the video's `clip(large)` plus `videoWidth` capped at 16:9 of the height. `PlayerScreen.kt` already imports `RectangleShape`, `clip`, `Spacing`, `Sizes`, `playerVideoHeight` and `currentWindowAdaptiveInfoV2`.
- `player/PlayerLayout.kt`: `playerVideoHeight(width, height, theater = false) = minOf(width * 9f / 16f, if (theater) height else height * 0.85f)`; `PLAYER_MAX_HEIGHT_FRACTION`.
- Window size class: `WindowAdaptiveInfo.windowSizeClass` (window-core 1.5.0, `androidx.window.core.layout.WindowSizeClass`). Width helpers live in `AdaptiveLayout.kt` (`atLeastMedium` = `isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND)`). The height API is `isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)` (480dp; below it the height class is compact). No height helper exists yet in the repo.
- Tests: `PlayerPanesTest.player()` is the pattern: `runDesktopComposeUiTest(width, height) { setContent { TestHost(library, desktop = true) { ui = LocalPlayerUi.current; DisposableEffect(Unit) { ui.controller.open(PlayItem(RSS_SOURCE, "p", ContentType.VIDEO, "Tp", "https://x/p.mp4")); ui.platform.engine.pause(); ui.expanded = true; onDispose {} }; ExpandedPlayer(ui, titleBar = false) } } }`. Window size is the test window in px at density 1, so `runDesktopComposeUiTest(800, 360)` is an 800x360dp window and `currentWindowAdaptiveInfoV2()` reads it (400x800 gives one pane, 1300x900 two panes, in `PlayerPanesTest`). Insets are zero in these tests. `player-main-pane` is the main pane's tag (from `SidePaneScaffold`). The video box has no tag yet.
- Screen goldens: `ScreenshotTest` (`sharedUI/src/jvmTest/kotlin/screenshots`) renders Feed, Library, Browse and Subscriptions only (docs/testing.md "Screen goldens"; the player appears only as `testPlayerUi` plumbing). So no golden changes and no `recordScreenshots`.

Root cause: the page frame is chosen by `framed = !fullscreen` alone, never by window size, so a window that is only 360dp tall still gets the 8dp margins, the rounded card, the 16dp inner padding and a video width derived from the height cap.

### 1. Tests first (red)
Create `sharedUI/src/jvmTest/kotlin/PlayerCompactHeightTest.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedui`, `@OptIn(ExperimentalTestApi::class)`), with a private `SkikoComposeUiTest.player()` copied from `PlayerPanesTest` (`TestHost(library, desktop = true)`, open a PlayItem, pause, `ui.expanded = true`, `ExpandedPlayer(ui, titleBar = false)`, `waitForIdle()`). Interface it relies on (does not exist yet, so it fails to compile = red):
- `internal val WindowAdaptiveInfo.compactHeight: Boolean` in package `io.gitlab.marcosfariasdev.tyba.sharedui.player` (file `PlayerLayout.kt`).
- the test tag `"player-video"` on the video box.
Tests:
- `compactHeightIsUnderFourHundredEightyDp`: `windowInfo(800, 360).compactHeight` is true, `windowInfo(800, 480).compactHeight` false, `windowInfo(400, 800).compactHeight` false (`windowInfo(w, h)` is in `TestHost.kt`).
- `onAPhoneInLandscapeTheVideoSpansTheWindowWidth` = `runDesktopComposeUiTest(800, 360)`: `player()`; `val video = onNodeWithTag("player-video").fetchSemanticsNode().boundsInRoot`; assert `video.left == 0f` and `video.right == 800f` (tolerance 0.5); same for `player-main-pane` (`left == 0f`, `right == 800f`); the video's height is at most 360.
- `onATallWindowTheFrameStays` = `runDesktopComposeUiTest(800, 600)` (one pane, height medium): `video.left > 0f`, `video.right < 800f`, main pane `left > 0f` (the 8dp margin).
- `onATwoPaneWindowTheFrameStays` = `runDesktopComposeUiTest(1300, 900)`: `video.left > 0f` and the main pane's `left > 0f`.
Run: `tyba-gradle :sharedUI:jvmTest --tests '*PlayerCompactHeightTest*'` must fail to compile/fail (red). Commit `test(player): phone landscape video spans the window width` with `Refs #399`.

### 2. Implementation (green)
In `PlayerLayout.kt` add:
```kotlin
/** The window is under Material's medium height (480dp): a phone in landscape. The player page then drops its frame so the video can use the whole width (#399). */
internal val WindowAdaptiveInfo.compactHeight: Boolean get() = !windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
```
(imports `androidx.compose.material3.adaptive.WindowAdaptiveInfo`, `androidx.window.core.layout.WindowSizeClass`).

In `PlayerScreen.kt`:
- Tag the video: `Box(m.testTag("player-video").background(Color.Black)...` (import `androidx.compose.ui.platform.testTag` if missing; the file already uses `testTag`).
- Replace `val framed = !fullscreen` by two values: `val paged = !fullscreen` (page on the chrome, as before) and `val framed = paged && !window.compactHeight` (margins and rounded cards). Add `// why: #399, a phone in landscape gives the video the whole width; the frame is for windows with room` once.
- Column background and top strip: `background(if (paged) surfaceContainer else Color.Black)`; inside: `if (paged) { if (titleBar) WindowButtonStrip() else if (framed) Spacer(Modifier.height(Spacing.sm)) }` (a desktop window keeps its window buttons even when short).
- Scaffold `modifier`: keep `.then(if (framed) Modifier.padding(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.sm) else Modifier)` (it already reads `framed`).
- Main pane `Surface(Modifier.fillMaxSize(), shape = if (framed) MaterialTheme.shapes.large else RectangleShape)`.
- `val inner = if (framed) Spacing.md else 0.dp`.
- Video size: `val videoHeight = if (framed) playerVideoHeight(maxWidth - inner * 2, maxHeight - inner * 2, s.theater) else playerVideoHeight(maxWidth, maxHeight, theater = true)` (16:9 of the width, never taller than the pane: on 800x360 that is 360); `val videoWidth = if (framed) minOf(maxWidth - inner * 2, videoHeight * 16f / 9f) else maxWidth` (the box spans the width and the engine letterboxes the picture in black).
- `below` becomes `maxOf(maxHeight - videoHeight - inner, maxHeight / 2)` (unchanged formula; with inner 0 it is fine).
- Video modifier: `video(Modifier.height(videoHeight).width(videoWidth).then(if (framed) Modifier.clip(MaterialTheme.shapes.large) else Modifier))`.
- Details modifier: `Modifier.widthIn(max = Sizes.playerColumnMax).fillMaxWidth().then(if (framed) Modifier else Modifier.padding(Spacing.md))` so the text keeps its margin under a full-bleed video.
- Side panel `Surface` (multi-pane): leave as is (rounded). When `compactHeight` and the window is expanded wide (>= 840dp, two panes) the panel stays beside the video; only the main pane loses its frame. Make the panel flat too for consistency: `shape = if (levitated || !framed) RectangleShape else MaterialTheme.shapes.large`.
Do not change fullscreen, the `inPip` branch or `MusicPlayer`.
Run `tyba-gradle :sharedUI:jvmTest --tests '*PlayerCompactHeightTest*' --tests '*PlayerPanesTest*' --tests '*PlayerTitleBarTest*' --tests '*PlayerLayoutTest*'`; all green. Commit `feat(player): drop the page frame on a compact-height window` with `Refs #399`.

### 3. ADR amendment
In `docs/adr/0073-player-back-in-the-video-bar.md` append to the `Status:` line `; amended 2026-11-29 (issue #399)` and add to Decision a bullet: `- **Compact height:** on a window under 480dp tall (a phone in landscape) the page drops the pane margins, the rounded cards and the inner padding; the video spans the window width and the details sit below it, inside the system bar and cutout insets. Taller windows keep the frame.` Keep the Accepted status word. Run `sh scripts/check/docs.sh` (the ADR index does not change; if it reports a stale index run `sh scripts/check/adr-index.sh > docs/adr/README.md`). Commit `docs(adr): 0073 compact height drops the player frame` with `Closes #399`.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*PlayerCompactHeightTest*' --tests '*PlayerPanesTest*' --tests '*PlayerTitleBarTest*' --tests '*PlayerLayoutTest*' --tests '*VideoSurfaceIdentityTest*'
tyba-gradle :sharedUI:lintAndroidMain
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
```

## Risks
- Real devices: cutout and system-bar insets are applied by the unchanged `ExpandedPlayer` (zero in tests), so the "edge to edge apart from the cutout" part and the bar colour behind the insets cannot be checked here. Manual test on a phone in landscape (Flatpak desktop with a window under 480dp tall approximates it): the video spans the width, no double border, the controls clear the notch, rotating back to portrait restores the frame without recreating the video (the video stays one `movableContentOf` call).
- Resizing a desktop window across 480dp height switches the frame live; the video surface must survive it (the same call sites are used, only modifiers change). `VideoSurfaceIdentityTest` is in the acceptance run for this.
- A wide phone in landscape (>= 840dp) shows the side panel beside the video, so the video is the main pane's width, not the window's; that is by design (two panes). The tests use 800dp wide (one pane).
- `PlayerScreen` is a very long function: detekt may flag `LongMethod`/`CyclomaticComplexMethod` if the new branches push it over a limit; fix by moving the sizing into a small private function, not by suppressing.
- Desktop with a short window keeps `WindowButtonStrip` above the page (so the window buttons stay reachable); it is the only chrome left.
