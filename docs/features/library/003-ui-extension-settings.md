---
id: 003.5
title: UI - Settings extension repos and PeerTube instance grants
wave: 003
depends_on: [002.5, 002.6]
---

## Goal
The extensions part of Settings: add a repo with a trust-on-first-use fingerprint prompt, browse and install/update/uninstall its extensions with domain approval, remove repos, and add/remove user-granted hosts (PeerTube instances) for extensions with `userDomains` (ADR 0003, 0005; grill §7).

## Scope
In: `ExtensionSettings.kt` (replace the 002.6 stub, same signature) and its strings file.
Not in: automatic daily update checks, onboarding, UI tests.

## Files
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_extensions.xml`

## Steps
Context: `:ui` package `io.gitlab.marcosfariasdev.tyba.ui`; `ExtensionSettings` sits inside `SettingsScreen`'s scrolling `Column`: plain `Column`s, no lazy lists. Every user-visible string in `strings_extensions.xml`, keys prefixed `ext_`. Core: package `io.gitlab.marcosfariasdev.tyba.core.extension` (002.5): `previewRepo(input): RepoPreview(url, index, key)`, `KeyCheck.FirstUse(fingerprint)` / `Trusted` / `Mismatch`, `trustRepo(preview)`, `removeRepo(url)`, `Repo.fingerprint()`, `install(repoUrl, entry, approved): InstallResult` (`Installed` / `NeedsApproval(domains)`), `uninstall(id)`, `InstalledExtension.parsedManifest()` (`Manifest.userDomains`, `domains`), `addGrant(extensionId, input)`, `removeGrant(extensionId, domain)`, `ExtensionRejected`; package `...core.library` (001.1): `db.extensions().observeRepos()`, `observeInstalled()`, `observeGrants()`. All core calls are suspend: run them in `rememberCoroutineScope()` with a busy flag and show failures (exception message after a localized prefix). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. **Extension repos** section:
   - "Add repo": `OutlinedTextField` + button -> `previewRepo`. `FirstUse` -> `AlertDialog` showing the URL and the fingerprint (monospace) and "Only trust a repo whose fingerprint you got from its author" -> Trust -> `trustRepo`. `Trusted` -> message "Already added". `Mismatch` -> error "This repo's key changed; remove and re-add it to trust the new key".
   - Each repo: URL, fingerprint, "Remove" with confirm (warns that its extensions are uninstalled), and an expandable "Extensions" list loaded on expand via `previewRepo(repo.url)` (shows each `IndexEntry` name + version and the installed version if any) with Install / Update buttons. `NeedsApproval(domains)` -> `AlertDialog` listing the domains ("This extension will be able to reach:") -> Approve -> `install(…, approved = true)`.
2. **Installed extensions**: name, version, repo; "Uninstall" with confirm.
3. **Instances** (PeerTube and other federated sources): for every installed extension whose `parsedManifest().userDomains` is true, a subsection titled with its name: its grants (`observeGrants()` filtered by id) each with a remove `IconButton` (`Icons.Default.Delete`, localized content description), and an "Add instance" `OutlinedTextField` + button -> `addGrant` (errors such as an invalid host shown inline). When none qualifies, hide the section.
4. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/ExtensionSettings.kt
```

## Risks
- The fingerprint prompt is the TOFU security step: never auto-trust, and show the exact `KeyCheck.FirstUse.fingerprint`.
- Prefix string keys with `ext_`. Do not edit `SettingsScreen.kt`, `App.kt` or `strings.xml`.
