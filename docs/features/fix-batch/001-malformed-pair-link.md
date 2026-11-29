---
id: 001.3
title: A malformed tyba://pair link shows an error and starts nothing
wave: 001
depends_on: []
---

## Goal
Issue #421. Opening or scanning a `tyba://pair?...` link that `PairLink.parse` cannot read must show "This pairing link is not valid" and must not start the pairing server or dial anything. Today the pairing dialog opens, starts the server and shows nothing about the bad link.

## Scope
In: `PairDialog` (shared, used by Android and desktop), one string in three locales, tests, the existing test that pins the old behaviour.
Not in: `PairLink.parse` itself (Reach.kt), `SyncService`, the platform entry points (they already hand every link to the shared `App(pairLink = ...)` flow, so they stay thin and unchanged), and the valid-link paths (an opened link still asks "Pair with ...?", a scanned one still pairs at once).
Desktop note: `desktopApp/.../Main.kt` has no `tyba://` URI handler or `main` args today, so on desktop a pair link reaches the app only through `App(pairLink)`, which desktop does not pass; the desktop pair dialog (tray, Devices settings) is the same `PairDialog` and is covered by the shared test. Do not add a desktop URI handler.

## Files
- `sharedUI/src/commonMain/kotlin/DevicesSettings.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_devices.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_devices.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_devices.xml`
- `sharedUI/src/jvmTest/kotlin/DevicesSettingsTest.kt`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #421`, except the last commit of this plan, which ends with `Closes #421`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>`, with targeted tasks; never the full `check`. No mocks: use the real `testLibrary()` as the neighbouring tests do.

### Where things are today (verified)
- `sharedLogic/src/commonMain/kotlin/sync/Reach.kt:48` `PairLink.parse(text): PairLink?`: null unless the trimmed text starts with `tyba://pair?`, has a non-blank `id` and at least one `a` address that `parseAddress` accepts. `SyncService.pairTo(text)` (SyncService.kt:375) parses and, when null, falls back to `pair(text)` as a plain address (which fails with UNREACHABLE after `start()` has already started the server).
- Entry points (all go into one `MutableStateFlow<PairRequest?>` that `App` collects; `PairRequest(link: String, scanned: Boolean)` is in `sharedUI/src/commonMain/kotlin/QrScanner.kt:15`):
  - Android opened link: `androidApp/src/main/kotlin/MainActivity.kt:138-141` in `openFrom`, `it.scheme == "tyba" && it.host == "pair"` -> `pairLink.value = PairRequest(uri.toString(), scanned = false)`.
  - Android scanner: `MainActivity.kt:66` `PairRequest(it, scanned = true)`; `ScanActivity.kt:111` only returns text starting with `tyba://pair?`, but not text that parses, so a scanned malformed link also reaches the dialog.
  - `App.kt:294-301`: `val request = pairLink?.collectAsState()?.value; if (pairLink != null && request != null) { DisposableEffect(request) { navigator.openSettings(SettingsCategory.DEVICES) }; PairDialog(library, request) { pairLink.value = null } }`. The tray's `PairDialog(library)` passes no request.
  - Desktop: no tyba:// handling (see Scope).
- `sharedUI/src/commonMain/kotlin/DevicesSettings.kt:496` `PairDialog(library, request: PairRequest? = null, onDismiss)`. Lines ~509-517 (added in #412, commit d3e7dcf3):
```kotlin
val asked = remember(request) { request?.takeIf { !it.scanned }?.let { PairLink.parse(it.link) } }
var confirmed by remember(request) { mutableStateOf(false) }
val started = asked == null || confirmed
LaunchedEffect(started) {
    if (!started) return@LaunchedEffect
    sync.openPairing()
    if (request != null && (request.scanned || asked != null)) sync.pairTo(request.link)
}
DisposableEffect(Unit) { onDispose { sync.closePairing() } }
if (asked != null && !confirmed) { AlertDialog(... pair_link_confirm ...) ; return }
```
  Root cause: for a malformed opened link `asked == null`, so `started` is true and `openPairing()` starts the server and shows the normal dialog; a malformed scanned link also runs `pairTo` (server started, UNREACHABLE failure with the generic text). Nothing tells the user the link was bad.
- Existing tests in `sharedUI/src/jvmTest/kotlin/DevicesSettingsTest.kt` (~line 118-170): helper `showPair(library, request, onDismiss)`, `phoneLink`, and `anUnparsableOpenedLinkShowsNoConfirmationAndDialsNobody`, which asserts the OLD behaviour (`pair-dialog` exists, `pairing.value == PairingState.Open`). `library.deviceSync.isRunning` and `.pairing` are readable. Strings `pair_link_confirm`, `pair_close` ("Close") already exist in `strings_devices.xml` (lines 30, 48).

### 1. Tests first (red)
In `DevicesSettingsTest.kt`:
- Replace `anUnparsableOpenedLinkShowsNoConfirmationAndDialsNobody` with `aMalformedOpenedLinkShowsAnErrorAndStartsNothing`: `showPair(library, PairRequest("tyba://pair?junk", scanned = false))`, `waitForIdle()`, assert `onNodeWithText("This pairing link is not valid").assertExists()`, `onNodeWithTag("pair-invalid").assertExists()`, `onNodeWithTag("pair-dialog").assertDoesNotExist()`, `onNodeWithTag("pair-confirm").assertDoesNotExist()`, `assertFalse(library.deviceSync.isRunning)`, `assertNull(library.deviceSync.pairing.value)`.
- Add `aMalformedScannedLinkShowsTheSameError` (scanned = true, same asserts), and `aLinkWithoutAnAddressIsNotValid` (`PairRequest("tyba://pair?id=x&n=Phone", scanned = false)`, same asserts).
- Add `closingTheInvalidLinkMessageDismisses`: click the node with text "Close" (`pair_close`) inside the invalid dialog (tag `pair-invalid-close`), `dismissed == 1`, still not running.
Run them: they fail (no such text).

### 2. Implementation (green)
In `PairDialog`:
- `val link = remember(request) { request?.let { PairLink.parse(it.link) } }` and `val invalid = request != null && link == null`. Keep `asked` as is (it can reuse `link`: `asked = link.takeIf { request?.scanned == false }`).
- `val started = !invalid && (asked == null || confirmed)`; the `LaunchedEffect(started)` already returns when not started, so a malformed link starts no server and `pairTo` is never called. Keep the `request.scanned || asked != null` condition.
- The `DisposableEffect` that calls `sync.closePairing()` stays (a no-op when nothing opened).
- Before the confirmation `if`, add: `if (invalid) { AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(Res.string.pair_title), Modifier.semantics { heading() }) }, text = { Text(stringResource(Res.string.pair_link_invalid), Modifier.testTag("pair-invalid")) }, confirmButton = { TextButton(onDismiss, Modifier.testTag("pair-invalid-close")) { Text(stringResource(Res.string.pair_close)) } }); return }`.
- Strings in `strings_devices.xml`, next to `pair_link_confirm_action`: `pair_link_invalid` = en "This pairing link is not valid", pt "Este link de pareamento não é válido", zh "此配对链接无效".
- Update the KDoc of `PairDialog` to say a link that cannot be read shows an error and starts nothing.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*DevicesSettingsTest*' --tests '*StringResourcesTest*'
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- Android platform glue (`MainActivity.openFrom`, `ScanActivity`) is unchanged and cannot run here; the shared `PairDialog` is the tested seam, fed the same `PairRequest` those entry points build. Manual test: open `adb shell am start -a android.intent.action.VIEW -d 'tyba://pair?junk'` and expect the message and no sync server (Devices shows sync off); open a valid link and expect the "Pair with ...?" confirmation as before.
- Desktop has no URI entry point, so only the shared dialog is covered there.
- `App` still navigates to Settings > Devices behind the error dialog; acceptable.
- Existing tests `anOpenedLinkAsksBeforePairing`, `cancellingTheConfirmationDismissesWithoutPairing`, `aScannedLinkPairsAtOnce` must keep passing (valid links unchanged).
