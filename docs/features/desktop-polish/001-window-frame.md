---
id: 001.1
title: Undecorated desktop window - the header is the title bar (drag, double-click maximize, window buttons, resize edges)
wave: 001
depends_on: []
---

## Goal
Grill Q1: the desktop window drops the system frame. The `DesktopShell` header becomes the title bar: drag it to move the window, double-click it to maximize/restore, minimize/maximize/close buttons at its right end, and app-drawn resize edges (an undecorated Compose window has no system resize border). Android is unchanged.

## Scope
In: the desktop `Window` setup, a `WindowControls` seam between `:desktop` and `:ui`, window buttons and drag in the header, a slim title bar where there is no header (rail layout below 1100dp, and over the expanded player), resize handles, restoring the maximized state after fullscreen, and the navigation doc.
Not in: the header search behaviour (003.2), the player controls (001.2), Android. No new dependencies.

## Files
- `desktop/src/jvmMain/kotlin/Main.kt`
- `desktop/src/jvmMain/kotlin/WindowFrame.kt` (new)
- `desktop/src/jvmMain/kotlin/player/DesktopPlayerPlatform.kt`
- `ui/src/commonMain/kotlin/DesktopShell.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/composeResources/values/strings_shell.xml`
- `docs/features/ui/navigation.md`

## Steps
Context: read `AGENTS.md`, `desktop/src/jvmMain/kotlin/Main.kt`, `ui/src/commonMain/kotlin/DesktopShell.kt` (`TopNavShell`, `Header`, `SearchField`, `FloatingPlayer`) and `ui/src/commonMain/kotlin/App.kt` (the `topNav` / `rail` / bottom-bar branches and the `player.expanded` overlay at the end) in full first. `:ui` has only `commonMain` (targets JVM and Android), so it cannot call Compose-desktop APIs such as `WindowDraggableArea`; those stay in `:desktop`, behind an interface `:ui` defines. `:desktop` has Compose foundation (via `:ui`'s `api`) but not material3. Package `io.gitlab.marcosfariasdev.tyba.ui` / `...tyba.desktop`. All UI text from compose resources (`Res.string.*`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `DesktopShell.kt`: the seam.
   ```kotlin
   /** The undecorated desktop window's frame controls; null on Android and when the window keeps its system frame. */
   interface WindowControls {
       /** Compose state: reading it recomposes when the window is maximized or restored. */
       val maximized: Boolean
       fun minimize()
       fun toggleMaximize()
       fun close()
       /** Drag moves the window, double-click toggles maximize; children that consume the press (buttons, fields) keep working. */
       @Composable fun DragArea(modifier: Modifier, content: @Composable () -> Unit)
   }
   internal val LocalWindowControls = staticCompositionLocalOf<WindowControls?> { null }
   ```
   Add `@Composable private fun WindowButtons(controls: WindowControls)`: three `IconAction`s (`Icons.Default.Remove` minimize, `Icons.Default.CropSquare` / `Icons.Default.FilterNone` maximize/restore by `controls.maximized`, `Icons.Default.Close` close), tint `onSurfaceVariant`. Strings in `strings_shell.xml`: `shell_minimize` = `Minimize`, `shell_maximize` = `Maximize`, `shell_restore` = `Restore`, `shell_close` = `Close`.
2. `Header`: read `LocalWindowControls.current`. When non-null, wrap the header `Row` in `controls.DragArea(Modifier.fillMaxWidth())` and append `Spacer(Modifier.width(Spacing.sm))` + `WindowButtons(controls)` after the Settings action. Null: unchanged.
3. `DesktopShell.kt`: `@Composable internal fun WindowTitleBar(modifier: Modifier = Modifier)`: renders nothing when `LocalWindowControls.current` is null; otherwise a `DragArea` around a `Row` 40dp high, `surfaceContainer` background, horizontal padding `Spacing.lg`: the wordmark (`shell_wordmark`, `titleMedium`, `FontWeight.Black`, `primary`), `Spacer(weight 1f)`, `WindowButtons`.
4. `App.kt`: new parameter `fun App(library: Library, player: PlayerUi, desktop: Boolean = false, window: WindowControls? = null)` (Android and `UiShots` keep compiling with the default). Add `LocalWindowControls provides window` to the existing `CompositionLocalProvider`. Rail branch: wrap it in a `Column(Modifier.fillMaxSize())` whose first child is `WindowTitleBar()` and whose second is the existing `Row` with `Modifier.weight(1f)`. Bottom-bar branch: same, `WindowTitleBar()` first (a narrow desktop window). Expanded player overlay: when `window != null` and the platform is not fullscreen (`player.platform.fullscreen.collectAsState()`), put `WindowTitleBar()` above `PlayerScreen` in a `Column` inside the `Surface`, `PlayerScreen` in a `Box(Modifier.weight(1f))`; otherwise unchanged.
5. `desktop/src/jvmMain/kotlin/WindowFrame.kt`:
   - `class DesktopWindowControls(private val scope: FrameWindowScope, private val state: WindowState, private val onClose: () -> Unit) : WindowControls`: `maximized` = `state.placement == WindowPlacement.Maximized`; `minimize()` sets `state.isMinimized = true`; `toggleMaximize()` flips between `Maximized` and `Floating`; `close()` = `onClose()`; `DragArea` = `with(scope) { WindowDraggableArea(modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggleMaximize() }) }) { content() } }` (`androidx.compose.foundation.window.WindowDraggableArea`).
   - `@Composable fun FrameWindowScope.ResizeEdges(state: WindowState)`: draws nothing when `state.placement != WindowPlacement.Floating`. Otherwise a `Box(Modifier.fillMaxSize())` holding 8 handles aligned to the window's edges and corners: edges 5dp thick, corners 12dp square. Each handle has `Modifier.pointerHoverIcon(PointerIcon(java.awt.Cursor(<N/S/E/W/NE/NW/SE/SW>_RESIZE_CURSOR)))` and a `pointerInput` drag: on drag start record `java.awt.MouseInfo.getPointerInfo().location` and `window.bounds`; on each drag event read the pointer location again and compute the new bounds from the start values (screen coordinates, so the window moving under the pointer causes no feedback); left/top handles move `x`/`y` and shrink width/height; clamp to `window.minimumSize`; apply with `window.setBounds(...)`. Consume the changes.
6. `Main.kt`:
   - `val decorated = System.getenv("TYBA_DECORATED") == "1"` (escape hatch: keeps the system frame and passes `window = null`).
   - `Window(..., undecorated = !decorated)`; inside: `LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(640, 480) }`; `val controls = remember { if (decorated) null else DesktopWindowControls(this, state) { platform.engine.release(); exitApplication() } }`; content `Box(Modifier.fillMaxSize()) { App(library, player, desktop = true, window = controls); if (controls != null) ResizeEdges(state) }` (handles drawn last so they sit on top).
7. `DesktopPlayerPlatform.setFullscreen`: remember the placement before entering fullscreen and restore it on exit (today it always returns to `Floating`, which un-maximizes the window).
8. `docs/features/ui/navigation.md`, section "Desktop header": add that the desktop window is undecorated, the header (or a slim title bar below 1100dp and over the expanded player) is the title bar: drag, double-click to maximize, window buttons, app-drawn resize edges; `TYBA_DECORATED=1` keeps the system frame.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:jvmTest
grep -q 'undecorated' desktop/src/jvmMain/kotlin/Main.kt
grep -q 'interface WindowControls' ui/src/commonMain/kotlin/DesktopShell.kt
grep -q 'WindowDraggableArea' desktop/src/jvmMain/kotlin/WindowFrame.kt
grep -q 'RESIZE_CURSOR' desktop/src/jvmMain/kotlin/WindowFrame.kt
grep -q 'shell_maximize' ui/src/commonMain/kotlin/DesktopShell.kt
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/DesktopShell.kt ui/src/commonMain/kotlin/App.kt
```

## Risks
- The mpv video is a heavyweight canvas: Compose handles drawn over it get no events and are not drawn. Where the expanded player's video touches a window edge, that edge cannot resize; the other edges and corners still do. Do not try to fix this with AWT listeners.
- If `WindowDraggableArea` starts a drag when pressing a header button, check that the button consumes the press; the drag area must wrap the row, not sit on top of it.
- On some X11 window managers, `Maximized` on an undecorated window covers the panel. If maximize or resize turns out to be impossible on the platform, keep the system frame there (the `TYBA_DECORATED` path as the default for it) and record why in `navigation.md` (grill assumption).
- Do not touch `PlayerScreen.kt` (001.2 owns it) or `BrowseScreen.kt`.
