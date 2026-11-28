---
id: 001.6
title: "App lock: opens from outside wait for the unlock, navigator survives the lock, tray requests and notices are kept; close-to-tray keeps audio"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #377 (end the last commit message with `Closes #377`) and one item of #378 that lives in the same desktop file (put `Refs #378` in that commit; plan 001.7 closes #378).

Decided by the user (grill.md): while locked, an open from a notification, the tray or a link shows the lock first and starts the item only after unlock, and is dropped if the user cancels. What already plays keeps playing. PiP staying on under the lock is not a bug (ADR 0017, "Expanding PiP asks to unlock"): leave the PiP branch of `App.kt` (about lines 212-216) as it is. Amend ADR 0017: locking never stops anything, but nothing new starts from outside while locked.

Items:
1. `androidApp/src/main/kotlin/MainActivity.kt` `openFrom` (about lines 137-141) and `desktopApp/src/main/kotlin/Main.kt` `watchUploads` callback (about lines 124-129) call `player.open` while the app is locked.
2. `sharedUI/src/commonMain/kotlin/App.kt` (about lines 228-243): `overlays` and the `Navigator` are remembered below the lock gate (`if (lockUi != null && lockState != LockState.OPEN) { ...; return@TybaTheme }`), so every unlock rebuilds them and the Settings section is lost; `navigator.onStackChanged()` is a state write during composition.
3. `App.kt` (about lines 259-269): the tray's `openFeed`/`openDevices` collectors sit below the gate, so a tray request while locked is dropped; `LaunchedEffect(library) { library.startupNotices.collect { ... } }` (about line 332) is cancelled at the lock transition and can lose the notice it was showing.
4. (#378) `desktopApp/src/main/kotlin/Main.kt` close handler (about line 214): `CloseAction.Hide -> platform.engine.pause()` also pauses music and podcasts, which play fine with the window hidden.

## Scope
In scope: the four items, ADR 0017 and the PRD line about the lock. Not in scope: PiP under the lock, the lock screen itself, how unlocking works.

## Files
- `sharedLogic/src/commonMain/kotlin/lock/AppLock.kt`
- `sharedLogic/src/commonTest/kotlin/lock/AppLockTest.kt`
- `sharedUI/src/commonMain/kotlin/App.kt`
- `sharedUI/src/jvmTest/kotlin/AppLockScreenTest.kt`
- `androidApp/src/main/kotlin/MainActivity.kt`
- `desktopApp/src/main/kotlin/Main.kt`
- `docs/adr/0017-app-lock-gates-ui.md`
- `docs/PRD.md`

## Steps
1. Tests first (red):
   - `AppLockTest` for a new `AppLock.whenOpen(action: () -> Unit)`: OPEN runs the action at once; CHECKING or LOCKED holds it and runs it once when the state becomes OPEN (`unlock()`, or `configure(false, ...)`); a second `whenOpen` while held replaces the first (latest wins); `away()` that starts a new away period (it was not already away) drops the held action; a held action never runs twice.
   - `AppLockScreenTest` (sharedUI, `runComposeUiTest`): with the app on Settings > a section, lock then unlock: the same section shows again (the navigator was kept). A desktop `openDevices` request emitted while locked opens Devices after the unlock. Use the existing harness in that test for building `App` with a lock.
2. `AppLock.whenOpen`: keep one pending action in a field; run it when `_state` becomes OPEN (in `unlock()`, in `configure` when it sets OPEN, and immediately when already OPEN); clear it in `away()` only on the transition that sets `awaySince`. KDoc: why (ADR 0017: nothing new starts from outside while locked; what plays keeps playing). The class KDoc line "it never touches playback" stays true.
3. Android `openFrom`: wrap the notification branch: `l.whenOpen { lifecycleScope.launch { lib.feedItem(source, itemId)?.let { player?.open(it.toPlayItem()) } } }` with the activity's lock (`lock`, created in `onCreate`; if it can be null at that point, open directly). The tracker-auth and pairing branches stay as they are (pairing already waits in `pairLink`). Grep `androidApp/src/main` for other `player.open(`/`player?.open(` calls that come from an intent and wrap them the same way.
4. Desktop `watchUploads`: `visibility.raise()` first (the window shows the lock), then `lock.whenOpen { ... player.open(...) or feedRequests.tryEmit(Unit) ... }` (find the desktop's `AppLock` instance in `Main.kt`; if there is none when the lock is off, call directly). Grep `desktopApp/src/main` for other external opens (command-line or `tyba://` link arguments) and route them through `whenOpen` too.
5. `App.kt`: move `overlays` and the `rememberSaveable` `Navigator` above the PiP and lock early returns (they need only `nav` and `player`). Replace the in-composition `navigator.onStackChanged()` (and the `nav.currentBackStackEntryAsState().value` read that exists only to trigger it) with `LaunchedEffect(nav, navigator) { nav.currentBackStackEntryFlow.collect { navigator.onStackChanged() } }`. Move the `desktop?.openFeed` and `desktop?.openDevices` collectors and the `startupNotices` collector above the gate; inside each, wait for `lock?.state?.first { it == LockState.OPEN }` before acting (no lock: act at once), so requests and notices queue during the lock instead of being dropped. `pairFromTray` and `requestedDevicePage` must then be state above the gate too. Keep the Compose rules (ADR 0108): no state writes during composition, effects keyed on what they read.
6. Desktop close-to-tray: `CloseAction.Hide -> if (player.controller.nowPlaying.value?.let { it.audioOnly || it.showsMusicPlayer } != true) platform.engine.pause()`; adjust the `why:` comment (the video surface goes with the hidden window; audio does not need it). Check how `Main.kt` reaches the controller (`player`), and treat a podcast (`ContentType.PODCAST`) as audio too.
7. ADR 0017: in the Decision bullet "Locking never stops anything", add: "Nothing new starts from outside while locked: an item opened from a notification, the tray or a link waits for the unlock and is dropped when the app goes away again without one." Add a dated line under the status if the ADR has such lines (Status line style: `Amended 2026-11-28 (#377): ...`). In `docs/PRD.md` (the app lock line, about line 88) add "and an item opened from outside waits for the unlock".
8. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*lock.AppLockTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*AppLockScreenTest' --tests '*NavigatorTest' --tests '*PipOverlayTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:lintAndroidMain
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:detekt :desktopApp:detektMain
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :androidApp:detekt :androidApp:detektDebug :androidApp:lintDebug
grep -q 'Nothing new starts from outside while locked' docs/adr/0017-app-lock-gates-ui.md
```

## Risks
- Hoisting the navigator above the PiP branch means it is also kept across PiP; that is wanted.
- On Android a notification tap brings `onStart` (`lock.back()`, which may lock) before `onNewIntent`; the held action then waits for the unlock as decided. A cold start goes through CHECKING first; `whenOpen` waits through it.
- Desktop focus loss counts as away (`WindowLock.kt`); clicking outside the window while the lock screen shows drops the held item. That is the "cancel" of the decision.
- `currentBackStackEntryFlow` emits the current entry first; `onStackChanged` must be idempotent (check `Navigator`).
- `Main.kt` is only edited here in wave 001; plan 001.7 leaves it alone for that reason.
