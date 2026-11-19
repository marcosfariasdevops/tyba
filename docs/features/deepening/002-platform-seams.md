---
id: 002.3
title: Split PlayerPlatform into WindowMode and Screenshots
wave: 002
depends_on: [001.2]
---

## Goal
`PlayerPlatform` (ui `player/PlayerPlatform.kt`) keeps only the engine and `VideoSurface`. Fullscreen and picture-in-picture move behind `WindowMode`; saving a frame moves behind `Screenshots`, and the file name comes from one core function `screenshotName` instead of two `SimpleDateFormat` copies (desktop: default locale; Android: `Locale.US`).

## Scope
In scope: the two new interfaces, `screenshotName` in core with a test, the Android and desktop platforms, the UI callers (`App.kt`, `PlayerScreen.kt`) and the test platforms.

Not in scope: the `DownloadHost` part of grill item 6 (`ManifestFetcher`, the desktop `unmetered()` fix). Sibling 002.2 owns it because it edits `Manager.kt`, `Host.kt`, `DesktopDownloadHost.kt`, desktop `Main.kt` and the fake hosts. Do not touch those files, `MpvEngine.kt` (keep calling its `screenshot(file)`), `UiShots.kt` (002.1) or `FakeHost.kt`. Keep the `DesktopPlayerPlatform(scope, window)` and `AndroidPlayerPlatform.get(context)` / `attach(activity)` signatures so desktop `Main.kt` and Android `MainActivity.kt` need no edit.

## Files
- `ui/src/commonMain/kotlin/player/PlayerPlatform.kt`
- `ui/src/commonMain/kotlin/player/WindowMode.kt`
- `core/src/commonMain/kotlin/player/Screenshots.kt`
- `core/src/commonTest/kotlin/player/ScreenshotNameTest.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `android/src/main/kotlin/player/AndroidPlayerPlatform.kt`
- `desktop/src/jvmMain/kotlin/player/DesktopPlayerPlatform.kt`
- `ui/src/jvmTest/kotlin/TestHost.kt`
- `ui/src/jvmTest/kotlin/VideoSurfaceIdentityTest.kt`
- `desktop/src/jvmTest/kotlin/shots/ShotsPlatform.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `core/src/commonMain/kotlin/player/Screenshots.kt`:
   ```kotlin
   /** "tyba-20261118-142233.png": the local time of [atMillis], digits only, so any locale gives the same name. */
   public fun screenshotName(atMillis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String
   ```
   (`DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)`; java.time is fine on Android minSdk 26.) Test `ScreenshotNameTest.kt`: a fixed instant in UTC gives the exact name; the same instant under `Locale.setDefault(Locale("ar"))` gives the same ASCII digits (restore the default after).
3. `ui/src/commonMain/kotlin/player/WindowMode.kt`:
   ```kotlin
   /** How the player's window shows. Desktop: the window's fullscreen placement. Android: landscape immersive, and picture-in-picture. */
   interface WindowMode {
       val fullscreen: StateFlow<Boolean>
       fun setFullscreen(on: Boolean)
       /** Always false on desktop. */
       val inPictureInPicture: StateFlow<Boolean>
   }
   /** Saves the current video frame. */
   fun interface Screenshots {
       /** Where the file went (shown to the user), or null on failure. */
       suspend fun save(): String?
   }
   ```
   `PlayerPlatform` becomes `engine`, `@Composable VideoSurface(modifier)`, `val windowMode: WindowMode`, `val screenshots: Screenshots` (keep the doc comments).
4. Desktop `DesktopPlayerPlatform.kt`: a private `DesktopWindowMode(window: () -> WindowState?)` with today's fullscreen/placement logic and a constant false PiP flow; `screenshots = Screenshots { ... }` writing `File(dir, screenshotName(System.currentTimeMillis()))` through `mpv.screenshot(file)` (keep the `// shortcut:` comment about ~/Pictures). Android `AndroidPlayerPlatform.kt`: an `AndroidWindowMode` holding the fullscreen and PiP flows and the activity reference that `attach` already sets (fullscreen orientation/insets code, PiP listener and params move with it; `attach(activity)` stays public on the platform and forwards); `screenshots` keeps the PixelCopy + MediaStore code with `screenshotName(System.currentTimeMillis())` as the file name.
5. UI callers: `App.kt` (`player.platform.inPictureInPicture` -> `player.platform.windowMode.inPictureInPicture`; `ExpandedPlayer`'s `fullscreen`), `PlayerScreen.kt` (`platform.fullscreen`, `inPictureInPicture`, every `setFullscreen` including `platform::setFullscreen` passed to `playerGestures`, and `platform.screenshot()` -> `platform.screenshots.save()`). `grep -rn 'setFullscreen\|inPictureInPicture\|\.fullscreen\b\|screenshot()' ui/src` must only show the new paths.
6. Test platforms: in `TestHost.kt`, `FakePlatform` gets a small `internal class FakeWindowMode : WindowMode` (MutableStateFlows; `setFullscreen` updates the flow) and `screenshots = Screenshots { null }`; `VideoSurfaceIdentityTest.kt`'s `CountingPlatform` uses `FakeWindowMode` and its toggles become `platform.windowMode.setFullscreen(...)`; `desktop/src/jvmTest/kotlin/shots/ShotsPlatform.kt` (created by 001.2) gets its own WindowMode (constant false flows) and `Screenshots { null }`.
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*ScreenshotNameTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f ui/src/commonMain/kotlin/player/WindowMode.kt
! grep -nE 'setFullscreen|inPictureInPicture|fun screenshot|val fullscreen' ui/src/commonMain/kotlin/player/PlayerPlatform.kt
! grep -rn 'SimpleDateFormat' android/src/main/kotlin/player desktop/src/jvmMain/kotlin/player
grep -rq 'screenshotName(' android/src/main/kotlin/player desktop/src/jvmMain/kotlin/player
```

## Risks
- `VideoSurfaceIdentityTest` guards that toggling fullscreen keeps one `VideoSurface`; reading `windowMode.fullscreen` in `ExpandedPlayer` must keep the single composition shape described there.
- Android code only compiles here (no device run); keep the moved PiP and fullscreen code byte-for-byte where possible.
- The desktop screenshot name used the default locale before; with a non-Latin-digit locale it now changes to ASCII digits, which is the intended fix.
