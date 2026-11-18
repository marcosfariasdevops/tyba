---
id: 002.2
title: Fix desktop video going black (audio continues) after a SponsorBlock skip and a fullscreen toggle
wave: 002
depends_on: [001.3, 001.4]
---

## Goal
Grill item 5 (a bug). On desktop, after SponsorBlock auto-skips a segment and the user toggles fullscreen, the video renders black while audio keeps playing ("looks like a desync"). Find the root cause in the code, add a regression test where feasible, and fix it. No user repro steps beyond that are known.

## Scope
In: diagnosis in code, the fix, a regression test, a short `// why:` at the fix.
Not in: the layout cap (001.4, merged), the mini player scrim (001.3, merged), changing the mpv_kmp version or render mode unless the diagnosis proves it is the only fix (then explain in the commit body), Android's Media3 player unless the same cause is found there.

The interactive repro needs the desktop Flatpak (`mst flatpak`; the player only works there) and a display. This plan runs unattended: do the diagnosis by reading code and the mpv_kmp classes, prove it with a headless test, and leave the Flatpak check to the user (say so in your report with the exact steps: play a YouTube video with a sponsor segment, let it auto-skip, press F / the fullscreen button, then exit fullscreen; the picture must stay).

## Files
Likely (confirm by diagnosis; touch only what the fix needs):
- `ui/src/commonMain/kotlin/App.kt` (the expanded player block at the end of `App`)
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt` (the `video` lambda and the layout `when`)
- `desktop/src/jvmMain/kotlin/player/DesktopPlayerPlatform.kt` (`VideoSurface`, `setFullscreen`)
- `desktop/src/jvmMain/kotlin/player/MpvEngine.kt` (only if the cause is in seeking/state)
- `ui/src/jvmTest/kotlin/VideoSurfaceIdentityTest.kt` (new) and/or `desktop/src/jvmTest/kotlin/player/...Test.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/player-checklist.md`, `ui/src/commonMain/kotlin/player/PlayerPlatform.kt` (note: "Keep at most one [VideoSurface] on screen"), `desktop/src/jvmMain/kotlin/player/DesktopPlayerPlatform.kt`, `desktop/src/jvmMain/kotlin/player/MpvEngine.kt`, `core/src/commonMain/kotlin/player/Controller.kt` (the segment tick around `decideSkip`: a skip calls `engine.seekTo` and emits `PlayerNotice.Skipped`), `core/src/commonMain/kotlin/player/Segments.kt`, `ui/src/commonMain/kotlin/player/PlayerScreen.kt` (`PlayerScreen`: notices collector showing the "Skipped" snackbar, the `video` lambda, the final `when` that calls `video(...)` from three different branches), `ui/src/commonMain/kotlin/App.kt` (end of `App`: `if (window != null && !fullscreen) Column { WindowTitleBar(); Box { PlayerScreen(...) } } else PlayerScreen(...)`), `ui/src/commonMain/kotlin/DesktopShell.kt` (`FloatingPlayer` only composes a surface when `!player.expanded`), `ui/src/jvmTest/kotlin/TestHost.kt`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step (diagnosis notes can go in the fix commit's body).

1. Diagnose. Leading hypothesis from the planner's reading (verify, do not assume):
   - Toggling fullscreen changes which branch of App.kt's `if (window != null && !fullscreen)` runs, so `PlayerScreen` (and inside it the `VideoSurface` -> `MpvComposeView`) leaves the composition and a new one enters. Inside `PlayerScreen` the fullscreen branch of the layout `when` also calls `video(...)` from a different call site, recreating the surface a second time.
   - mpv_kmp 0.1.0's render views free mpv's render context in their `onDispose` (`MpvSoftwareRenderViewKt...onDispose` calls `SoftwareRenderContextSupport.freeRenderContext`; check `MpvHardwareRenderViewKt` too). mpv has one render context per handle. If the new view creates/attaches its context before the old view's `onDispose` runs, the old dispose frees the context the new view is using: the picture stays black, audio goes on.
   - Why SponsorBlock matters: the skip is a seek; while mpv is seeking (`seeking=yes`, no new frame yet) a recreated view may never get its first frame/update callback, or the "Skipped" snackbar/undo recomposition lines up with the toggle. Establish whether the bug needs the skip at all or whether any fullscreen toggle during/after a seek triggers it.
   Inspect the library with `/home/fedora/.local/opt/jdk21/bin/javap -c -p` on classes extracted from `~/.gradle/caches/modules-2/files-2.1/com.guyuuan.kmp.mpv/compose-jvm/0.1.0/*/compose-jvm.jar` (unzip into a temp dir outside the repo): `MpvComposeViewKt`, `MpvComposeView_jvmKt`, `MpvSoftwareRenderViewKt*`, `MpvHardwareRenderViewKt*`, `SoftwareRenderContextSupport`, `LocalMpvPlayer`. Find which `RenderMode` the app ends up in and what create/dispose do with the shared mpv handle. Write down the cause you confirm (one paragraph) for the commit body and your report. If the evidence points elsewhere (e.g. `MpvEngine` state after seek, `vid` reset, `applyCap` re-run on `track-list` change), follow it instead.
2. Regression test (headless, no mpv): `ui/src/jvmTest/kotlin/VideoSurfaceIdentityTest.kt` with its own `PlayerPlatform` fake whose `VideoSurface` counts enters/disposals with a `DisposableEffect` and whose `fullscreen` is a `MutableStateFlow` toggled by `setFullscreen`. Render the real expanded-player path (the smallest composable that contains the code path you fix: `PlayerScreen(playerUi, onCollapse = {})` inside `TestHost`, or the App.kt block if you extract it into an `internal` composable for this), make something "now playing" (copy how `PlayerGesturesTest`/`PartsTest` get a `NowPlaying`), toggle fullscreen on and off a few times, emit a seek, and assert: the surface was entered exactly once and never disposed, and never more than one surface was active at once. The test must fail before the fix (check it by running it first) and pass after. If the confirmed cause is not about composition identity, write the equivalent test at the level of the cause (e.g. a desktop `jvmTest` on a pure helper) and explain.
3. Fix at the root cause. If the hypothesis holds, the expected shape is: keep one `VideoSurface` instance alive across fullscreen and layout changes, e.g.
   - App.kt: keep `PlayerScreen` at a stable position in the composition (always the same `Column`, with `WindowTitleBar()` composed conditionally inside it) instead of two branches;
   - PlayerScreen.kt: create the video box once with `remember { movableContentOf { ... } }` (or hoist it so every layout branch places the same instance), so switching between fullscreen, side-by-side and stacked moves it instead of recreating it; keep 001.4's sizing modifiers;
   - DesktopPlayerPlatform.kt (defence in depth, only if the library lets you): ensure a stale surface's disposal cannot tear down a newer surface's render context (e.g. an owner token so only the latest `VideoSurface` keeps `MpvComposeView` composed).
   Keep `// why:` comments short and at the decision point.
4. Run the acceptance commands; run the new test once on the pre-fix code (e.g. `git stash` the fix) to confirm it fails, and note that in the commit body.
5. In the final report: the confirmed root cause, the fix, the test, and the manual Flatpak check the user should do (steps above).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*VideoSurfaceIdentityTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :desktop:compileKotlinJvm :ui:compileAndroidMain
```

## Risks
- If the confirmed cause needs a different test class name, keep the acceptance runnable by naming the test `VideoSurfaceIdentityTest` anyway, or update this plan's acceptance in the same commit and say why.
- `movableContentOf` must be remembered once per `PlayerScreen`; capturing changing state in its lambda freezes it. Pass changing values (modifier, `n`, `es`) as parameters of the movable content.
- `:ui:compileAndroidMain` needs the Android SDK (`ANDROID_HOME`); it guards the shared `PlayerScreen` change on Android.
- `desktop:jvmTest` excludes the screenshot tests (`*.shots.*`), so it runs headless.
