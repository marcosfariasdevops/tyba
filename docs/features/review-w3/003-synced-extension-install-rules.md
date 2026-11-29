---
id: 003.2
title: "Sync: a peer's extension row follows the install rules (id and version match the manifest, no repo switch, no downgrade)"
wave: 003
depends_on: [002.2]
---

## Goal
Second and last part of Forgejo issue #369 (the last commit message ends with `Closes #369`; plan 002.2 did the restore and DoH parts). `SyncStore.accepts` (`sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`, the `"extensions"` branch, about lines 323-331 on `dev` before this batch; plan 002.1 added a `"sync_devices"` branch to the same function) applies a peer's `extensions` row when its signature verifies against the pinned key of the row's `repoUrl`. It does not check that the row's `id` and `version` are the ones the signed manifest names, that the row does not move an installed extension to another repo, or that it is not older than the installed one. A peer (or anything that speaks as one) can therefore overwrite extension X with another signed extension's code, from another repo, under X's id, and that code inherits X's grants and `extension_store` rows. A local install refuses all of that (`checkInstall` in `sharedLogic/src/commonMain/kotlin/extension/Trust.kt`, about lines 86-96).

## Scope
In scope: the same rules as `checkInstall`, applied in `accepts` for a peer's `extensions` upsert, with tests and an ADR 0028 note.
Not in scope: domain approval (a paired device is trusted to have approved the domains, ADR 0028 "Extensions follow the group"); deletions (a peer's uninstall still applies, except for a manual install as today); restore (plan 002.2).

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncStoreTest.kt`
- `docs/adr/0028-device-sync.md`

## Steps
Commit per step (`fix(sync): ...`, `test(sync): ...`, `docs(adr): ...`); `./gradlew spotlessApply` before each commit. Only `why:` comments. No mocks: real `testLibrary()` sides and real signatures, as the existing extension tests in `SyncStoreTest` do (about lines 195-222: a key pair, `keys.sign(manifest, code)`, `Repo`, `InstalledExtension`).

1. Tests first (red), in `SyncStoreTest`, each building a signed row on side A and applying A's changes on B (the file's existing pattern):
   - A row whose `id` differs from the signed manifest's `id` is rejected (B has no row under that id).
   - A row whose `version` differs from the manifest's `version` is rejected.
   - B has `ext` installed from repo R1; A's row for `ext` comes from repo R2 (also pinned on B, validly signed by R2's key): rejected, B keeps the R1 row, its grants and its `extension_store` rows.
   - B has `ext` 2.0.0; A's row is 1.0.0 (validly signed): rejected. A row 2.1.0 is applied.
   - The existing happy-path test (`good` applied, `forged` rejected) still passes; if its manifest's `id` is not `good`, change the fixture so the manifest names the row's id rather than loosening the check.
2. `SyncStore.accepts`, `"extensions"` branch, for an upsert (not `ch.deleted`): after the manual-install check and `signed(...)`, parse the row's `manifest` (`lenientJson`/`Manifest` decoding as `InstalledExtension.parsedManifest()` does in `sharedLogic/src/commonMain/kotlin/extension/Repos.kt`; a manifest that does not parse rejects the row) and require: `manifest.id == row id == key[0]`; `manifest.version == row version`; when a row with that id is installed here (read `repoUrl` and `version` with a prepared statement on the transaction's connection `c`, as the manual-install check does): same `repoUrl`, and `semver(row version) >= semver(installed version)` (the `semver` helper in `sharedLogic/src/commonMain/kotlin/extension/Compat.kt` is `internal` in the same module). Reuse `checkInstall` itself if it can be called with what `accepts` has (it throws `ExtensionRejected`; catch that one type and reject), otherwise keep the checks side by side with a `why:` comment pointing at `checkInstall`, so the two stay the same rules.
3. `docs/adr/0028-device-sync.md`, section Trust, the bullet "Extensions follow the group": after "An extension row is applied only if its signature verifies against the pinned key of its repo." add "and it passes the install rules: its id and version are the signed manifest's, it does not move an installed extension to another repo, and it is not older than the installed one." Append to the amendment list at the end, or add `## Amendment (2026-11-28): synced extensions follow the install rules` with the same sentence and issue #369. The title does not change, so `docs/adr/README.md` needs no update.
4. Last commit body ends with `Closes #369`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncStoreTest' --tests '*sync.SyncServiceTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:lintAndroidMain
sh scripts/check/docs.sh
```

## Risks
- A group whose devices hold different versions of one extension stops spreading the older row; the newer row still spreads. That is the intent.
- `accepts` runs inside the apply transaction for every extension row; parsing a manifest is cheap, but do not fetch anything over the network there.
- `SyncStore.kt` was changed by plans 001.1 and 002.1 in earlier waves; edit only the `"extensions"` branch and helpers it needs.
