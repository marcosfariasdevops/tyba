---
id: 001.2
title: Extension trust fixes: grants, downgrades, changed repo keys, zip size
wave: 001
depends_on: []
---

## Goal
Four trust defects in extension handling, grouped because they share files (`Repos.kt`, `Manual.kt`, `ExtensionSettings.kt`):
- A. Domain grants outlive uninstall / repo removal, so a later unsigned install with the same id inherits them without a prompt.
- B. An older version is offered as an "update" and `install()` accepts downgrades.
- C. The trusted-repo listing in settings ignores a changed repo key (`KeyCheck.Mismatch`) and still lists that repo's extensions.
- D. `unzip` caps each entry at 16 MB but not the archive total.

## Scope
In scope: the core fixes, the settings screen changes, tests. Do one commit per part (A, B, C, D).

Not in scope: DB schema changes (the `grants` table stays without a foreign key), backup restore behaviour (grants restored from a backup must still apply to a later **repo** install), new strings (C reuses `ext_key_mismatch`), `TrustTest.kt`, `Fixtures.kt`, `Http.kt`, `Chat.kt`, `RateLimit.kt` (other siblings).

## Files
- `core/src/commonMain/kotlin/library/ExtensionDao.kt`
- `core/src/commonMain/kotlin/extension/Repos.kt`
- `core/src/commonMain/kotlin/extension/Manual.kt`
- `core/src/commonMain/kotlin/extension/Compat.kt`
- `core/src/commonTest/kotlin/extension/ManualTest.kt`
- `core/src/commonTest/kotlin/extension/ReposTest.kt`
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/jvmTest/kotlin/ExtensionOffersTest.kt` (new)

## Steps
A. Grants
1. `ExtensionDao.kt`: add `@Query("DELETE FROM grants WHERE extensionId = :extensionId") public suspend fun deleteGrantsOf(extensionId: String)`.
2. `Repos.kt`: `uninstall(id)` calls `deleteGrantsOf(id)` then `deleteInstalled(id)`. `removeRepo(url)` first reads `installedFrom(url)`, calls `deleteGrantsOf` for each id, then `deleteRepo(url)` (extensions cascade). Wrapping each in `db.useWriterConnection { it.immediateTransaction { ... } }` (pattern in `library/Queue.kt`) is welcome.
3. `Manual.kt` `installUnsigned`: when `existing == null`, call `dao.deleteGrantsOf(m.id)` right before `upsertInstalled` (only on the path that installs, not when returning `NeedsApproval`). Leave `install()` (repo path) not deleting grants, so restored grants still apply there.
4. Tests. `ManualTest`: new `grantsDoNotOutliveUninstall`: install unsigned (approved), `addGrants(listOf(Grant("test.ext", "video.example.org")))` through the DAO, `uninstall`, assert `grantsOf("test.ext")` is empty; then add a stale grant for the not-installed id, `installUnsigned(approved = true)`, assert grants empty. `ReposTest`: in `runtimeStoreAndRemove` (or a new test) add a grant before `removeRepo(url)` and assert it is gone after; new `restoredGrantsApplyToRepoInstall`: add a grant for `test.ext` while not installed, trust + `install(url, entry(), approved = true)`, assert the grant is still there.

B. Downgrades
5. `Compat.kt`: add `public fun isNewerVersion(candidate: String, installed: String): Boolean` = `semver(candidate) > semver(installed)`, returning false when either is not a valid `x.y.z` (catch `ExtensionRejected`). The private `compareTo` on `Triple` is already in that file.
6. `Repos.kt` `install()`: after `existing` is read, if `existing != null && semver(m.version) < semver(existing.version)` throw `ExtensionRejected("${m.id} ${m.version} is older than the installed ${existing.version}")`. Equal versions stay allowed (reinstall). Use the verified manifest's `m.version`, not the index entry's.
7. `ExtensionSettings.kt` (Installed section, the `val update = ...` line, currently `it.entry.version != ext.version`): offer only `isNewerVersion(it.entry.version, ext.version)`. Extract that to `internal fun updateFor(ext: InstalledExtension, offered: List<Available>?): Available?` (returns null for local extensions) so it can be unit-tested.
8. Tests. `ReposTest` new `refusesDowngrade`: trust, install approved; set `man = manifest().copy(version = "0.9.0")`, assert `install(url, entry(), approved = true)` throws `ExtensionRejected` and the installed version is still `1.0.0`; `man = manifest().copy(version = "1.1.0")` installs. Also assert `isNewerVersion("1.10.0", "1.9.0")`, `!isNewerVersion("1.0.0", "1.0.0")`, `!isNewerVersion("0.9.0", "1.0.0")`, `!isNewerVersion("bad", "1.0.0")`.

C. Changed repo key in the listing
9. `ExtensionSettings.kt`: make `Available` `internal`. Add `internal fun offersFrom(previews: List<RepoPreview>): Pair<List<Available>, List<String>>`: extensions of previews whose `key` is not `KeyCheck.Mismatch`, and the urls of those that are. In the `LaunchedEffect(repos)`, collect each repo's `previewRepo(repo.url)` (keep the per-repo try/catch that sets `r.error`), then set `offered` and a new `var mismatched by remember { mutableStateOf<List<String>>(emptyList()) }` from `offersFrom`. Reset `mismatched` with `offered` at the top of the effect.
10. In the REPOS section, for each url in `mismatched`, show `SettingNote("${host(url)}: ${stringResource(Res.string.ext_key_mismatch)}", MaterialTheme.colorScheme.error)` (no new string resources; `host()` is at the bottom of the file).
11. New `ui/src/jvmTest/kotlin/ExtensionOffersTest.kt` (package `io.gitlab.marcosfariasdev.tyba.ui`): `offersFrom` with one Trusted and one Mismatch `RepoPreview` (build `RepoIndex("k", listOf(IndexEntry(...)))` directly) returns only the trusted repo's entries and the mismatched url; `updateFor` returns the entry only when strictly newer, and null for an older or equal one and for a local extension (`repoUrl = LOCAL_REPO`).

D. Zip total
12. `Manual.kt` `unzip`: keep a running total of the entry sizes read; when it exceeds `MAX_BYTES` throw `ExtensionRejected("archive is larger than 16 MB")`.
13. `ManualTest` new `zipTotalIsCapped`: a zip with two entries of 9 MB each (`ByteArray(9 shl 20)` written as bytes; the existing `zip()` helper writes strings, so add a byte variant or use `"a".repeat(9 shl 20)`) plus a manifest: `readExtensionArchive` throws `ExtensionRejected`.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*ManualTest*' --tests '*ReposTest*' --tests '*TrustTest*' --offline -q
./gradlew :ui:jvmTest --tests '*ExtensionOffersTest*' --offline -q
```
Proving tests: `ManualTest.grantsDoNotOutliveUninstall` and the `removeRepo` grant assertion (A), `ReposTest.refusesDowngrade` and `ExtensionOffersTest` `updateFor` cases (B), `ExtensionOffersTest` `offersFrom` case (C), `ManualTest.zipTotalIsCapped` (D).

## Risks
- `Manifest` must be a data class for `.copy(version = ...)`; if it is not, construct it with the same arguments as `Fixtures.manifest()` inside `ReposTest` (do not edit `Fixtures.kt`).
- `entry()` in `ReposTest` signs `man` and takes its version, so changing `man` is enough for the index entry.
- An extension installed with a version that `semver` rejects cannot exist (`requireLoadable` checks it), so the `install()` comparison can call `semver` directly.
- ADR 0003 (extension trust) and ADR 0009 (manual installs) apply: this tightens trust, it does not change the model, so no new ADR.
