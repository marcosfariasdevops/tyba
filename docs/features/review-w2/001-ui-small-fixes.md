---
id: 001.7
title: "UI small fixes: refresh outlives the Feed, Today follows the date, selection and targets for accessibility, localised label colon"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #378 (end the last commit message with `Closes #378`). Its desktop close-to-tray item (`desktopApp/.../Main.kt`, pauses music and podcasts) is done in plan 001.6, which owns that file in this wave; do not touch `Main.kt` here.
1. `sharedUI/src/commonMain/kotlin/FeedScreen.kt` `refresh(mode)` (about lines 225-231) launches `library.refresh(mode)` on the screen's `rememberCoroutineScope`; leaving the Feed cancels the round, and a cancelled caller cancels it "without its finish" (`sharedLogic/.../library/Refresh.kt`, the `catch (e: CancellationException)` in `round`), so its stats and retries are not stored.
2. `FeedScreen.kt` (about line 305): `remember(current) { groupByDay(current, LocalDate.now(zone), zone) { ... } }` keys only on `current`; after midnight "Today" and "Yesterday" stay on the old date until the list changes.
3. Accessibility: `TrackerLinkDialog.kt` `MatchRow` (about lines 174-189) and `DownloadsSection.kt` `SeriesTile` (about lines 345-353) show selection only by background colour; `ShortcutsSettings.kt` add-key box (about lines 183-190) is a 28 dp target with no role; `DesktopShell.kt` `Wordmark` (about lines 219-230) is clickable without a role.
4. `TrackingStatsPage.kt` (about line 246) and `WatchStatsView.kt` (about line 328) build content descriptions as `"$label: $n"` with an ASCII colon, which is wrong for zh.

## Scope
In scope: the items above. Not in scope: the close-to-tray pause (plan 001.6), visual changes (the 48 dp touch target keeps the 28 dp drawn box); the Feed goldens may change only in their day headers (see Risks).

## Files
- `sharedLogic/src/commonMain/kotlin/library/Startup.kt`
- `sharedLogic/src/commonTest/kotlin/library/StartupTest.kt`
- `sharedUI/src/commonMain/kotlin/FeedScreen.kt`
- `sharedUI/src/commonMain/kotlin/TrackerLinkDialog.kt`
- `sharedUI/src/commonMain/kotlin/DownloadsSection.kt`
- `sharedUI/src/commonMain/kotlin/ShortcutsSettings.kt`
- `sharedUI/src/commonMain/kotlin/DesktopShell.kt`
- `sharedUI/src/commonMain/kotlin/TrackingStatsPage.kt`
- `sharedUI/src/commonMain/kotlin/WatchStatsView.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_watch_stats.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_watch_stats.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_watch_stats.xml`
- `new: sharedUI/src/jvmTest/kotlin/FeedRefreshTest.kt`
- `sharedUI/src/jvmTest/screenshots/golden`
- `sharedUI/src/jvmTest/kotlin/TrackerLinkDialogTest.kt`
- `sharedUI/src/jvmTest/kotlin/DownloadsSeriesTest.kt`
- `sharedUI/src/jvmTest/kotlin/ShortcutsSettingsTest.kt`

## Steps
1. Tests first (red):
   - `StartupTest`: a new `Library.refreshAndReport(mode)` runs the round in `Library.scope`; cancelling the caller's scope does not cancel it; a round with failures sends `StartupNotice.RefreshFailed` on `startupNotices`.
   - `FeedRefreshTest` (`runComposeUiTest`, `testLibrary()`): pull or press refresh on the Feed, navigate away before the round ends (a fake extension or HTTP engine that holds the refresh until released), release it: the round finishes (`library.updates` shows it not running and the subscription's refreshed time is stored).
   - `FeedRefreshTest`: with a library clock at 23:59 local and an item from that day, the section header reads Today; move the clock past midnight and advance the test clock: the header reads Yesterday without the list changing.
   - `TrackerLinkDialogTest`: the selected match row has `SemanticsProperties.Selected` true and the role `Role.RadioButton` (or `Role.Tab`, whichever `selectable` gets); the others false. `DownloadsSeriesTest`: the same for a selected series tile. `ShortcutsSettingsTest`: the add box has `Role.Button` and a touch size of at least 48 dp (`assertTouchHeightIsAtLeast(48.dp)`).
2. `Startup.kt`: `public fun Library.refreshAndReport(mode: RefreshMode = RefreshMode.SMART): Job` that does `scope.launch { refresh(mode).notices().forEach { startupChannel.send(it) } }`, with KDoc (the round must outlive the screen; its notices go where the startup ones go, which `App.kt` shows). `FeedScreen.refresh(mode)` calls it instead of the local `scope.launch`; the `if (refreshing) return` guard and `followNewest = true` stay.
3. Today: compute `today` from the library clock (`Instant.ofEpochMilli(library.clock()).atZone(zone).toLocalDate()`) in a `produceState` that re-reads it at the next local midnight (`delay` until then, in a loop), and key the `remember` on `current` and `today`. Pass `today` to `groupByDay`. No `LocalDate.now` left in `FeedScreen.kt`.
4. Accessibility: `MatchRow` and `SeriesTile` use `Modifier.selectable(selected = on/selected, onClick = onClick)` (with a role) instead of `clickable`, keeping the background colour. The add-key `Box` uses `.minimumInteractiveComponentSize()` around the 28 dp drawn box (or a 48 dp clickable `Box` containing the 28 dp box) and `clickable(role = Role.Button, onClickLabel = ...)`. `Wordmark` passes `role = Role.Button` to `clickable`.
5. Colon: add `stats_label_value` to the three `strings_watch_stats.xml` files: en `%1$s: %2$s`, pt `%1$s: %2$s`, zh `%1$s：%2$s`. Use `stringResource(Res.string.stats_label_value, label, n.toString())` in `TrackingStatsPage.kt` and `WatchStatsView.kt` (resolve the string in composition, outside the `semantics` lambda).
6. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.StartupTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*FeedRefreshTest' --tests '*TrackerLinkDialogTest' --tests '*DownloadsSeriesTest' --tests '*ShortcutsSettingsTest' --tests '*StringResourcesTest' --tests '*FeedScrollTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:verifyScreenshots
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm :sharedUI:lintAndroidMain
! grep -n 'LocalDate.now' sharedUI/src/commonMain/kotlin/FeedScreen.kt
```

## Risks
- The Feed golden: `ScreenshotTest` builds its library with `clock = { NOW }` while the day headers came from the real `LocalDate.now`. After step 3 the headers follow `NOW`, so the Feed goldens may change once. Then run `./gradlew :sharedUI:recordScreenshots`, check that only the day headers differ in the changed PNGs, and commit them; `verifyScreenshots` must pass afterwards.
- `selectable` merges the row's semantics; tests that found the row by its title text still find it.
- `refreshAndReport` returns the `Job`; `refreshLater` (which drops failures) stays for its callers.
- `App.kt` (plan 001.6) moves the `startupNotices` collector above the lock gate; this plan only sends to the channel, so the two merge in any order.
