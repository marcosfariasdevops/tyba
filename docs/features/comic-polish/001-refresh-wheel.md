---
id: 001.2
title: Desktop - the mouse wheel never pulls to refresh
wave: 001
depends_on: []
---

## Goal
Grill Q4: on desktop, scrolling the mouse wheel up at the top of a list starts pull to refresh today. A wheel (or touchpad scroll reported as a scroll event) must never trigger it; a touch drag still does, and refresh by key or button stays as is.

## Scope
In: `RefreshBox` (every screen uses it or `RoundRefreshBox`), its test.
Not in: the screens that use it, keyboard refresh shortcuts, the Material `PullToRefreshBox` itself.

## Files
- `ui/src/commonMain/kotlin/RefreshBox.kt`
- `ui/src/jvmTest/kotlin/RefreshBoxTest.kt`

## Steps
Context: read `AGENTS.md` and `docs/features/comic-polish/grill.md`. Package `io.gitlab.marcosfariasdev.tyba.ui` (ui) / `io.gitlab.marcosfariasdev.tyba.core.library` (core), Material 3, explicit API mode in core. Comments follow the repo style (`// why:` lines, KDoc on non-obvious internals). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not touch files owned by the other plans of this batch (listed under Risks).

Reading list: `RefreshBox.kt` (wraps Material3 `PullToRefreshBox`), `RefreshBoxTest.kt`, and how `Media.kt` `mediaGestures` observes raw pointer events with `awaitPointerEvent(PointerEventPass.Initial)` (pattern only; do not edit `Media.kt`).

Why it happens: Material's pull-to-refresh is a `NestedScrollConnection` that reacts to `NestedScrollSource.UserInput` overscroll, and a mouse wheel scroll is also `UserInput`, so the leftover delta of a wheel scroll at the top reaches it.

1. In `RefreshBox`, inside the `PullToRefreshBox` content (so between the scrollable list and the pull-to-refresh connection), wrap `content` in a `Box(Modifier.fillMaxSize()...)` that:
   - observes pointer events at `PointerEventPass.Initial` without consuming them (`pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); ... } } }`): set a flag `wheel = true` on `PointerEventType.Scroll` and `wheel = false` on `PointerEventType.Press`;
   - adds a `nestedScroll` connection whose `onPostScroll` returns `available` (consumes the leftover) and whose `onPreFling`/`onPostFling` returns `Velocity.Zero`/`available` when the last input was the wheel, so nothing reaches the pull-to-refresh connection. When the last input was a press/drag it returns `Offset.Zero` and the pull works as before.
   Keep `BoxScope` for `content` (callers use `align`): the inner Box gives a `BoxScope`, so `Box(...) { content() }` keeps the signature.
   Add a `// why:` line: a mouse wheel at the top of a list is not a pull (grill Q4).
2. `RefreshBoxTest.kt`:
   - `theMouseWheelNeverRefreshes`: `RefreshBox(false, { refreshed++ }) { list() }`; `onNodeWithTag("list").performMouseInput { scroll(-600f) }` (wheel up at the top; repeat a few times with `waitForIdle()`), then also a downward and upward scroll; assert `refreshed == 0`. Use `runDesktopComposeUiTest` or `runComposeUiTest` as the other desktop tests do, and `androidx.compose.ui.test.performMouseInput` / `scroll`.
   - `aTouchPullAfterTheWheelStillRefreshes`: wheel scroll first, then `performTouchInput { swipeDown() }`; assert `refreshed == 1`.
   - The existing three tests still pass.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*RefreshBoxTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm
```

## Risks
- If the test's wheel event does not reach the pull-to-refresh before the fix, the new test would pass without it: first write the test, run it against the unchanged `RefreshBox` and confirm it fails (red), then fix.
- The connection must not eat scrolls the list itself needs: only consume in `onPostScroll` (the leftover after the list scrolled), never in `onPreScroll`.
- Do not edit any screen file; every screen gets the fix through `RefreshBox`.
