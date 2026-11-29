---
id: 001.3
title: "Pairing: ask before pairing from a tyba://pair link that did not come from the in-app scanner"
wave: 001
depends_on: []
---

## Goal
First part of Forgejo issue #368 (the last commit message ends with `Refs #368`; plan 003.1 closes the issue). Android registers `tyba://pair` with a `BROWSABLE` intent filter (`androidApp/src/main/AndroidManifest.xml`, the filter with `android:host="pair"`), so any web page can open it. `MainActivity.openFrom` (`androidApp/src/main/kotlin/MainActivity.kt`, about lines 131-141) writes the link into the `pairLink` flow, `App` (`sharedUI/src/commonMain/kotlin/App.kt`, about lines 292-300) opens `PairDialog(library, link)`, and `PairDialog` (`sharedUI/src/commonMain/kotlin/DevicesSettings.kt`, about lines 492-510) at once calls `sync.openPairing()` (starts the sync server) and `sync.pairTo(link)` (dials the link's addresses). So a page can make the phone start its server and dial an attacker with no prompt.

Fix: a link that did not come from the in-app scanner (ADR 0034) first shows "Pair with <name> at <address>?". Only after the user says Pair does the dialog start the server and dial. A link from the in-app scanner pairs at once, as now (the user just pointed the camera at it). A link typed or pasted in the address field is the user's own input and needs no prompt.

## Scope
In scope: tell scanned links from opened ones on Android, the confirmation step in the pairing dialog, its strings in three languages, a UI test, and a short amendment of ADR 0030.
Not in scope: the desktop (it has no `tyba://` handler and does not pass `pairLink`); the sync service itself (plan 003.1); removing the `BROWSABLE` category (the system camera app opens the link through it, ADR 0030).

## Files
- `androidApp/src/main/kotlin/MainActivity.kt`
- `sharedUI/src/commonMain/kotlin/App.kt`
- `sharedUI/src/commonMain/kotlin/DevicesSettings.kt`
- `sharedUI/src/commonMain/kotlin/QrScanner.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_devices.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_devices.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_devices.xml`
- `sharedUI/src/jvmTest/kotlin/DevicesSettingsTest.kt`
- `docs/adr/0030-pairing-qr-and-network-check.md`

## Steps
Commit per step (`fix(pairing): ...`, `test(ui): ...`, `docs(adr): ...`); `./gradlew spotlessApply` before each commit. Only `why:` comments; KDoc on new public API.

1. Test first (red) in `DevicesSettingsTest` with `runComposeUiTest` (v2) and `testLibrary()`, by text or test tag, no `waitUntil` for Room-loaded state (docs/testing.md, "Hunting a bug" 3):
   - `anOpenedLinkAsksBeforePairing`: `PairDialog(library, PairRequest(link, scanned = false)) {}` with a link from `PairLink("id1", "Phone", listOf("10.0.0.5:47110")).encode()`: the confirmation text names `Phone` and `10.0.0.5:47110`, `library.deviceSync.isRunning` is false and `pairing.value` is null. Clicking the Pair button (test tag `pair-confirm`) starts pairing (`isRunning` true; `pairing.value` becomes `Connecting` or `Failed`, since nothing listens there). Clicking Cancel (tag `pair-cancel`) calls `onDismiss` and leaves sync off.
   - `aScannedLinkPairsAtOnce`: with `scanned = true` no confirmation shows and pairing starts.
   - A link that does not parse as a `PairLink` (`PairLink.parse` returns null) with `scanned = false` shows no confirmation and does not dial: the dialog stays in its open state, as for an empty address.
2. `sharedUI`: add a public request type next to `QrScanner` in `QrScanner.kt`: `public data class PairRequest(val link: String, val scanned: Boolean)` with KDoc ("a pairing link pushed by the platform; [scanned]: it came from the in-app scanner, so the dialog pairs without asking").
3. `App`: the parameter `pairLink: MutableStateFlow<String?>?` becomes `MutableStateFlow<PairRequest?>?`; pass the request on to `PairDialog`. Keep the `why:` comment that the link waits in the flow while the app is locked (ADR 0017: something opened from outside waits for the unlock; the confirmation therefore also appears only after the unlock).
4. `PairDialog(library, request: PairRequest? = null, onDismiss)`: when `request != null && !request.scanned`, parse it with `PairLink.parse`; if it parses, show the confirmation first (an `AlertDialog` text "Pair with %1$s at %2$s?" with the link's `name` and its first address, buttons Pair and Cancel); only on Pair run `sync.openPairing()` and `sync.pairTo(request.link)`. Today's `LaunchedEffect(Unit) { sync.openPairing(); if (link != null) sync.pairTo(link) }` must not run before that. A scanned request keeps today's behaviour. `pairFromTray` and the Settings entry keep calling `PairDialog(library)`. Follow the M3 dialog pattern the file already uses (`AlertDialog`, `TextButton` for Cancel, `FilledTonalButton` or `TextButton` for Pair, `semantics { heading() }` on the title).
5. `MainActivity`: the flow becomes `MutableStateFlow<PairRequest?>`; the scanner's result (`scanned` launcher, about line 64) writes `PairRequest(text, scanned = true)`; `openFrom` (an intent with `tyba://pair`) writes `PairRequest(uri.toString(), scanned = false)`.
6. Strings in `strings_devices.xml` (en, pt, zh): `pair_link_confirm` = "Pair with %1$s at %2$s?" / "Parear com %1$s em %2$s?" / "要与位于 %2$s 的 %1$s 配对吗？"; `pair_link_confirm_action` = "Pair" / "Parear" / "配对"; reuse an existing cancel string if the file or `strings.xml` has one, else add `pair_link_cancel` = "Cancel" / "Cancelar" / "取消". `StringResourcesTest` checks that every key exists in all three.
7. `docs/adr/0030-pairing-qr-and-network-check.md`: append `## Amendment (2026-11-28): an opened link asks first` with one bullet: a `tyba://pair` link opened from outside the app (a web page, another app, the system camera) shows "Pair with <name> at <address>?" and starts the server and dials only after the user agrees; a link read by the in-app scanner (ADR 0034) or typed in the address field pairs at once. The title does not change, so `docs/adr/README.md` needs no update.
8. Last commit body ends with `Refs #368`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*DevicesSettingsTest' --tests '*StringResourcesTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:lintAndroidMain
sh scripts/check/docs.sh
```

## Risks
- `App`'s signature changes; every caller of `App(...)` with `pairLink =` must follow (only `MainActivity` passes it today; check with a search for `pairLink =`).
- `PairDialog` closes and reopens across the in-app scanner (`why:` comment at the scan button); a scanned request must still arrive as `scanned = true` after that.
- The screenshot goldens (`:sharedUI:verifyScreenshots`) do not show the pairing dialog; if one does, record it again (`./gradlew :sharedUI:recordScreenshots`) and commit the changed PNGs.
