---
id: 003.1
title: Reduce or turn off animations across the UI
wave: 003
depends_on: [001.1, 002.1]   # wave 003 because it edits files 002.* own (Media.kt, Components.kt, App.kt, PlaylistsSection.kt)
---

## Goal
Grill decision 3: when `LocalAccessibility.current.reduceMotion` is true (the user chose Off, or Follow system while the OS removes animations), the app shows no screen transitions, no list/layout animations, no pulsing or animated hover tones, and scroll-to-top jumps instead of gliding. 001.1 already swapped the Material motion scheme for a no-motion one; this plan covers the animations that do not go through it.

## Scope
In: navigation transitions (`App.kt`), `hoverTone` (`Media.kt`), `ScrollToTopOnReselect` (`Components.kt`), every `Modifier.animateItem()` (`LibraryScreen.kt`, `PlaylistsSection.kt`, `player/QueuePanel.kt`), `PulsingLiveDot` (`TypeArt.kt`), the player controls' `AnimatedVisibility` (`player/PlayerScreen.kt`), small helpers in `Accessibility.kt`, a ui test.
Not in: the setting/dialog (002.3, merged), `LoadingIndicator` and progress bars (they convey state; keep them), skeletons (already static: there is no shimmer to remove), Android's own system animator scale handling.

## Files
- `ui/src/commonMain/kotlin/Accessibility.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/Components.kt`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`
- `ui/src/commonMain/kotlin/player/QueuePanel.kt`
- `ui/src/commonMain/kotlin/TypeArt.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/jvmTest/kotlin/ReduceMotionTest.kt` (new)

## Steps
Context (merged before this wave): 002.1 (PlaylistsSection renders `MediaEntry` in a `Box(Modifier.animateItem())`), 001.1 (`Accessibility`, `LocalAccessibility`, `TybaTheme(accessibility)` with a no-motion `MotionScheme`, `ui/src/jvmTest/kotlin/TestHost.kt` with `TestHost(library, accessibility, shell)` and `testShell(reselected = ...)`), 002.3 (the dialog writes the setting). Read `AGENTS.md`, `docs/features/accessibility/grill.md`, `ui/src/commonMain/kotlin/Accessibility.kt`, then each file above around the lines found by `grep -n "animate\|AnimatedVisibility\|InfiniteTransition" ui/src/commonMain/kotlin -r`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Accessibility.kt` helpers:
   ```kotlin
   @Composable internal fun reduceMotion(): Boolean = LocalAccessibility.current.reduceMotion
   /** animateItem() unless motion is reduced. */
   @Composable internal fun LazyGridItemScope.itemMotion(): Modifier = if (reduceMotion()) Modifier else Modifier.animateItem()
   @Composable internal fun LazyItemScope.itemMotion(): Modifier = if (reduceMotion()) Modifier else Modifier.animateItem()
   internal fun navEnter(reduce: Boolean): EnterTransition = if (reduce) EnterTransition.None else fadeIn(tween(700))
   internal fun navExit(reduce: Boolean): ExitTransition = if (reduce) ExitTransition.None else fadeOut(tween(700))
   ```
   (`fadeIn(tween(700))`/`fadeOut(tween(700))` are navigation-compose's defaults; check `NavHost`'s defaults in navigation 2.10 and match them.)
2. `App.kt`: `val reduce = reduceMotion()` inside `TybaTheme`; `NavHost(nav, startDestination = Routes.FEED, enterTransition = { navEnter(reduce) }, exitTransition = { navExit(reduce) }, popEnterTransition = { navEnter(reduce) }, popExitTransition = { navExit(reduce) }) { ... }`.
3. `Media.kt` `hoverTone`: compute the target; `if (reduceMotion()) target else animateColorAsState(target).value`. Keep the call order stable: call `animateColorAsState` unconditionally and return `if (reduce) target else animated` so the composable's slot table does not change shape when the setting flips.
4. `Components.kt` `ScrollToTopOnReselect`: `val reduce = reduceMotion()`; key the `LaunchedEffect` on `reduce` too; `if (reduce) state.scrollToItem(0) else state.animateScrollToItem(0)`.
5. `LibraryScreen.kt`, `PlaylistsSection.kt`, `player/QueuePanel.kt`: replace each `Modifier.animateItem()` with `itemMotion()` (grid scope in the first two, `LazyColumn` item scope in `QueuePanel`). `PlaylistsSection` wraps `MediaEntry` in `Box(Modifier.animateItem())` since 002.1: make it `Box(itemMotion())`.
6. `TypeArt.kt` `PulsingLiveDot`: when reduced, draw the dot at full alpha with no `rememberInfiniteTransition` (branch before creating the transition; this is a leaf composable, so the branch is fine).
7. `player/PlayerScreen.kt`: the controls' `AnimatedVisibility` gets `enter = if (reduce) EnterTransition.None else fadeIn() + expandIn()` and `exit = if (reduce) ExitTransition.None else shrinkOut() + fadeOut()` (those are `AnimatedVisibility`'s defaults; check and match them), with `val reduce = reduceMotion()` at the top of the composable.
8. `ReduceMotionTest.kt`:
   - `navEnter(true) == EnterTransition.None`, `navExit(true) == ExitTransition.None`, `navEnter(false) != EnterTransition.None`.
   - `runComposeUiTest`: `TestHost(lib, Accessibility(reduceMotion = true), testShell(reselected = flow))` with a `LazyVerticalGrid` of 200 tagged items using `rememberLazyGridState(initialFirstVisibleItemIndex = 150)` and `ScrollToTopOnReselect(Routes.LIBRARY, state)`; set `mainClock.autoAdvance = false`, `flow.tryEmit(Routes.LIBRARY)`, `mainClock.advanceTimeByFrame()` twice, assert `state.firstVisibleItemIndex == 0`. With `reduceMotion = false` and the same two frames, it is not yet 0 (the animated scroll takes longer).
   - `PulsingLiveDot()` composes under both settings (smoke).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ReduceMotionTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -rn 'Modifier.animateItem()' ui/src/commonMain/kotlin --include=*.kt | grep -v 'Accessibility.kt'
grep -q 'navEnter(reduce)' ui/src/commonMain/kotlin/App.kt
grep -q 'reduceMotion()' ui/src/commonMain/kotlin/TypeArt.kt
```

## Risks
- The "not yet 0" half of the scroll test depends on frame timing; if it is flaky, drop that half and keep the reduced-motion half.
- `LaunchedEffect` lambdas cannot call composables: read `reduceMotion()` outside and capture the value.
- Do not edit `DesktopShell.kt`, `SettingsScreen.kt`, `*Settings.kt`, `SubscriptionsScreen.kt`, `GroupsScreen.kt`, `ChannelScreen.kt`, the other `player/*.kt` files or any `strings*.xml` (003.2 owns them in this wave).
