---
id: 002.2
title: "Backups and peers: new repos come unticked, a custom DoH URL from elsewhere waits for the user"
wave: 002
depends_on: []
---

## Goal
First part of Forgejo issue #369 (the last commit message ends with `Refs #369`; plan 003.2 closes the issue). Two decided fixes:
1. **Restore pre-ticks NEW repos.** `RestoreRepo.trustedByDefault` (`sharedLogic/src/commonMain/kotlin/extension/Trust.kt`, about lines 176-179) is true for `NEW` and `SAME_KEY`. A crafted plain backup therefore pins a repo the user never added, and the restore then installs its extension with the domains the file lists (`reinstallExtensions`/`restoreExtension` in `sharedLogic/src/commonMain/kotlin/library/BackupTables.kt`, about lines 451-480). **Decided:** NEW repos come unticked in the restore dialog; SAME_KEY stays ticked; OTHER_KEY stays unticked. Amend ADR 0013.
2. **The DoH URL travels.** `DohPref` (`net.doh`) and `DohUrlPref` (`net.doh.url`) are synced settings (`sharedLogic/src/commonMain/kotlin/network/Network.kt`, about lines 117-118), so a tampered plain backup or a malicious peer can route all of the app's DNS to its resolver. **Decided:** a preset resolver (Cloudflare, Google, Quad9 and the other built-in presets, or Off) arriving from a backup restore or a peer applies as today. A custom URL arriving from a backup restore or a peer is never applied silently: it is held as pending, the device keeps its current resolver, and the user confirms it (the URL is shown) before it takes effect. A custom URL the user types on this device needs no confirmation. Amend ADR 0024.

## Scope
In scope: the default of the restore dialog's repo checkboxes; a device-only record of which custom URL this device accepted and which resolver it actually uses; the pending row in Settings > Network with Use and Keep current; strings; tests; ADR 0013 and 0024 amendments.
Not in scope: synced extension rows (`SyncStore.accepts`, plan 003.2); the extension domains a restore applies once the user ticked a repo (the tick is the approval); the proxy (device-only already).

## Files
- `sharedLogic/src/commonMain/kotlin/extension/Trust.kt`
- `sharedLogic/src/commonMain/kotlin/network/Network.kt`
- `sharedLogic/src/commonMain/kotlin/network/NetworkPreferences.kt`
- `sharedLogic/src/commonTest/kotlin/library/RestoreTrustTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/BackupTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/BackupTablesTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/BackupMappingTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/ReposTest.kt`
- `sharedLogic/src/commonTest/kotlin/network/NetworkPreferencesTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `sharedUI/src/commonMain/kotlin/NetworkSettings.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_network.xml`
- `sharedUI/src/jvmTest/kotlin/NetworkSettingsTest.kt`
- `docs/adr/0013-restore-repo-trust.md`
- `docs/adr/0024-proxy-and-dns-over-https.md`
- `docs/PRD.md`

## Steps
Commit per step (`fix(backup): ...`, `fix(network): ...`, `test(...)`, `docs(adr): ...`); `./gradlew spotlessApply` before each commit. Only `why:` comments; KDoc on every new public item. No mocks. Read and write prefs with `pref`, `set`, `prefValue` or `rememberPref`; do not add a function that only forwards to a public `Pref` (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref` fails the gate on one).

1. Repos, test first: `RestoreTrustTest.previewMarksRepos` expects `listOf(true, false, true)` for `trustedByDefault` sorted by url (new, other, same); change it to `listOf(false, false, true)`. Add `restoreWithDefaultsLeavesANewRepoOut`: restoring `source()` with the default `trusted` set (`previewRestore(...).repos.filter { it.trustedByDefault }`, the default of `restoreBackup` in `BackupRestore.kt`) does not insert the NEW repo and installs none of its extensions. Then in `Trust.kt` make `trustedByDefault` true only for `SAME_KEY` and update its KDoc (`[trustedByDefault]: SAME_KEY only; a new repo needs the user's tick`). The restore dialog (`sharedUI/src/commonMain/kotlin/BackupDialogs.kt`) already reads `trustedByDefault`; no change there. Existing tests that restore a backup with repos onto a device that has never pinned them, with the default picks, and expect the repo or its extensions back (likely in `BackupTest`, `BackupTablesTest`, `BackupMappingTest`, `ReposTest`; also check `ExternalIdsTest`, `VolumesTest`, `SeriesTest`, `PendingProgressTest`) now pass `trusted = setOf(<that url>)` explicitly to `restoreBackup(preview, trusted = ...)`; do not weaken their other assertions. If one of the four not listed in Files needs an edit, it is still safe (no sibling in wave 002 touches it), but name it in the commit.
2. DoH model, in `Network.kt` (or `NetworkPreferences.kt`), with KDoc:
   - `public data class DohChoice(val provider: DohProvider, val url: String = "")` with `encode()`/`decode` (for example `provider.name` or `"CUSTOM " + url`; anything that does not decode reads as null).
   - Device-only prefs: `public val DohTrustedUrlPref: Pref<String?> = optionalStringPref("device.net.doh.trusted", PrefScope.DEVICE)` (the custom URL this device accepted: typed here or confirmed; null until first seeded) and `public val DohActivePref: Pref<DohChoice?> = Pref("device.net.doh.active", PrefScope.DEVICE, null, { it?.encode().orEmpty() }, DohChoice::decode)` (the resolver this device uses). Add both to `AllPrefs` in `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt` next to `DohPref`, `DohUrlPref`.
   - A pure function `public fun resolveDoh(wanted: DohProvider, wantedUrl: String, trusted: String?, active: DohChoice?): DohResolution` with `public data class DohResolution(val use: DohChoice, val pending: String?)`: a preset or Off -> `use = DohChoice(wanted)`, no pending; CUSTOM whose `parseDohUrl(wantedUrl)` equals `trusted` -> use it, no pending; CUSTOM with any other URL -> `use = active ?: DohChoice(DohProvider.OFF)`, `pending = wantedUrl`.
3. Wiring, in `Network.kt`/`NetworkPreferences.kt`:
   - `applyNetwork()` (startup) first seeds once: when `DohTrustedUrlPref` is null, set it to the stored URL if `DohPref` is CUSTOM (an existing install keeps the resolver it had), else to `""`; when `DohActivePref` is null, set it to `resolveDoh(...).use`. Then it applies `resolveDoh(...).use` to `AppNetwork` (proxy and tunnel unchanged).
   - `watchNetwork()` combines `DohPref`, `DohUrlPref`, `DohTrustedUrlPref`, `DohActivePref` (with the proxy prefs and tunnel as today), applies `resolveDoh(...).use`, and writes `DohActivePref` when it is not pending and differs. `NetworkSettings` keeps its fields; fill `doh`/`dohUrl` from the resolved `use`.
   - `setCustomDohUrl(text)` also writes `DohTrustedUrlPref` (and `DohActivePref`) in the same immediate transaction, so a URL typed here applies at once with no prompt.
   - `public fun Library.pendingDohUrl(): Flow<String?>` (the pending URL or null), `public suspend fun Library.confirmDohUrl()` (sets `DohTrustedUrlPref` to the pending URL; the watcher then applies it), `public suspend fun Library.keepCurrentDoh()` (writes `DohPref`/`DohUrlPref` back from `DohActivePref` in one transaction, so the pending choice is gone here and the group learns this device's choice).
4. Tests in `NetworkPreferencesTest` (`runTest`, `testLibrary()`; no sleeps): `resolveDoh` cases (preset from elsewhere applies; custom typed here applies; custom from elsewhere is pending and keeps the active one); writing `net.doh = CUSTOM` and `net.doh.url = https://evil.example/dns-query` straight into the settings table (`db.settings().put(Setting(DohPref.key, DohPref.encode(DohProvider.CUSTOM)))` etc., as a restore or a peer does) after the device used Cloudflare: `applyNetwork()` leaves `AppNetwork.settings.doh == CLOUDFLARE`, `pendingDohUrl().first()` is that URL; after `confirmDohUrl()` and `applyNetwork()` it is CUSTOM with that URL; `keepCurrentDoh()` instead puts `net.doh` back to CLOUDFLARE and clears the pending URL. A first start with an existing custom URL (seeding) keeps it applied with nothing pending. Reset `AppNetwork` at the end of each test that applies settings (`AppNetwork.apply(NetworkSettings())`) because it is a process-wide object.
5. UI in `NetworkSettings.kt` (`NetworkRows`): when `pendingDohUrl()` is not null, show a row under the DoH choice: text "A backup or another device set the resolver to %1$s. It is not used until you allow it." with two buttons, Use (`confirmDohUrl`) and Keep current (`keepCurrentDoh`); test tags `doh-pending`, `doh-pending-use`, `doh-pending-keep`. Use the file's existing row and button components; follow M3 (the same pattern as other notes and actions in Settings). Strings in `strings_network.xml` (en, pt, zh): `net_doh_pending` = above / "Um backup ou outro aparelho definiu o resolvedor como %1$s. Ele só é usado quando você permitir." / "备份或其他设备将解析服务器设为 %1$s。在你允许之前不会使用。"; `net_doh_pending_use` = "Use" / "Usar" / "使用"; `net_doh_pending_keep` = "Keep current" / "Manter o atual" / "保留当前设置".
6. `NetworkSettingsTest` (`runComposeUiTest`, `testLibrary()`): with a pending custom URL written into the settings table and `applyNetwork()` run, the pending row shows the URL; clicking Use clears it and `DohTrustedUrlPref` is that URL; with Keep current `DohPref` returns to the active choice. Assert right after the click and `waitForIdle()`; the existing `waitUntil` in this file (around line 372) is for a dialog flow and may stay.
7. ADRs and PRD (titles unchanged, so `docs/adr/README.md` needs no update):
   - `docs/adr/0013-restore-repo-trust.md`: change the decision bullet "The dialog checks new and same-key repos by default..." to "The dialog checks same-key repos by default and leaves new and different-key ones unchecked...", and append `## Amendment (2026-11-28): new repos start unchecked` (one bullet: a backup is untrusted input, so a repo this device has never pinned needs the user's tick; issue #369).
   - `docs/adr/0024-proxy-and-dns-over-https.md`: append `## Amendment (2026-11-28): a custom resolver from elsewhere waits` with bullets: the resolver choice still syncs and is backed up; a preset or Off from a restore or a peer applies at once; a custom URL from a restore or a peer is held as pending (`device.net.doh.active` keeps the resolver in use, `device.net.doh.trusted` the custom URL this device accepted) and Settings > Network shows it with Use and Keep current; a URL typed on this device applies at once.
   - `docs/PRD.md`, the DNS-over-HTTPS line (around line 89): add "a custom resolver set by a backup or another device waits for confirmation".
8. Last commit body ends with `Refs #369`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.RestoreTrustTest' --tests '*library.Backup*' --tests '*extension.ReposTest' --tests '*library.ExternalIdsTest' --tests '*library.VolumesTest' --tests '*library.SeriesTest' --tests '*library.PendingProgressTest' --tests '*network.NetworkPreferencesTest' --tests '*library.PrefTest' --tests '*library.PrefRoutingTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*NetworkSettingsTest' --tests '*StringResourcesTest' --tests '*BackupDialogsTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :testing:jvmTest --tests '*ArchitectureTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:lintAndroidMain
sh scripts/check/docs.sh
```

## Risks
- `AppNetwork` is a process-wide object; tests that apply settings must restore it, or later tests in the same JVM see a resolver.
- A pending URL is visible only in Settings > Network. That is the decided scope; the user is not prompted elsewhere.
- `PrefRoutingTest` checks that `device.` prefs stay out of backups and sync; the two new prefs must be `PrefScope.DEVICE` with the `device.` prefix.
- If `BackupDialogsTest` does not exist under that name, drop that `--tests` filter rather than inventing a test; the dialog code does not change.
