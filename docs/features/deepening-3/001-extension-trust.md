---
id: 001.1
title: Extension trust module (install rules, grants, host matching, restore prompt)
wave: 001
depends_on: []
---

## Goal
One core file, `core/src/commonMain/kotlin/extension/Trust.kt`, owns every Extension trust rule from ADR 0003, 0005 and 0009: repo key pinning, local vs repo ownership of an id, downgrade refusal, the new-domain approval diff, grant normalisation and validation, grant cleanup on every removal path, and host matching. Every write to the `repos`, `extensions` and `grants` tables goes through it, including Backup restore, which today writes grants and repos straight through the DAO (`library/Backup.kt:284-286`).

Restore gains a repo prompt (grill answers 1, 7, 8, 9): core previews the backup's repos (new, same key as pinned, different key) and the restore dialog lets the user pick which to trust. Bad grants in a backup are dropped and counted, not fatal (answer 2); grants for an extension not installed yet stay pending and are checked when it is installed (answer 10). A bad stored grant no longer stops an Extension from loading (answer 3).

## Scope
In scope:
- New `Trust.kt` (package `io.gitlab.marcosfariasdev.tyba.core.extension`). Move these into it unchanged in signature and behaviour, so no call site needs an import change (same package):
  - `LOCAL_REPO`, `Repo.isLocal`, `InstalledExtension.isLocal` from `Manual.kt:13-17`.
  - `normalizeDomain`, `addGrant`, `removeGrant` from `Repos.kt:101-113`; `trustRepo` (`:48-54`); `install` (`:63-81`); `uninstall` (`:83-89`, with its `// why:`); `removeRepo` (`:91-97`).
  - `installUnsigned` from `Manual.kt:91-103` (with its `// why:`).
  - `requireDomain`, `requireGrantable`, `domainsNeedingApproval` and the `DOMAIN` regex from `Compat.kt:12,65-75` (`requireLoadable` keeps calling `requireDomain`).
  - `hostAllowed`, `isAllowed` from `Http.kt:33-42`; `isAllowedChatUrl` from `Chat.kt:31-35`.
  - `KeyCheck`, `checkRepoKey` from `Signing.kt:52-62`.
- `Runtime.kt:175`: skip non-grantable grants instead of throwing.
- `library/Backup.kt`: two-step restore that delegates repos and grants to `Trust.kt`.
- `ui/.../DataSettings.kt`: the restore dialog with the repo list; restored message with the dropped count.
- New ADR `docs/adr/0013-restore-repo-trust.md` (restore is a new way to pin or replace a repo key, which ADR 0003 says has "no path in v1").
- Replace the four `e.message ?: e::class.simpleName` copies in ui with core `errorText()` (`io.gitlab.marcosfariasdev.tyba.core.extension.errorText`, `Call.kt:7`): `ExtensionSettings.kt:69` and `:119`, `ManualInstall.kt:49`, `RemotePlaylistScreen.kt:93`. Folded in from rejected item 4; nothing else changes in those files.

Not in scope:
- `ExtensionSettings.kt` behaviour, `ExtensionPage.kt`, `ManualInstall.kt` behaviour: their calls (`install`, `installUnsigned`, `uninstall`, `removeRepo`, `trustRepo`, `addGrant`, `removeGrant`) keep their signatures.
- `AllowlistedHttp` stays in `Http.kt`, `ChatUrlRejected` and the connectors in `Chat.kt`, `verifyExtension` / `fingerprint` / `decodeKey` in `Signing.kt`, `previewRepo` / `RepoPreview` / `InstallResult` / `openRuntime` / `DbExtensionStore` / `parsedManifest` in `Repos.kt`, archive parsing in `Manual.kt`.
- `ExtensionDao.kt` keeps its methods (tests and `desktop/.../UiShots.kt` seed through it).
- Backup wire format: `BACKUP_VERSION = 1` and every `@Serializable` class stay byte-compatible. Export is unchanged.

## Files
- `core/src/commonMain/kotlin/extension/Trust.kt` (new)
- `core/src/commonMain/kotlin/extension/Repos.kt`
- `core/src/commonMain/kotlin/extension/Manual.kt`
- `core/src/commonMain/kotlin/extension/Compat.kt`
- `core/src/commonMain/kotlin/extension/Http.kt`
- `core/src/commonMain/kotlin/extension/Chat.kt`
- `core/src/commonMain/kotlin/extension/Signing.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonTest/kotlin/extension/TrustRulesTest.kt` (new)
- `core/src/commonTest/kotlin/extension/ReposTest.kt`
- `core/src/commonTest/kotlin/extension/ManualTest.kt`
- `core/src/commonTest/kotlin/extension/RuntimeTest.kt`
- `core/src/commonTest/kotlin/library/RestoreTrustTest.kt` (new)
- `core/src/commonTest/kotlin/library/BackupTest.kt`
- `core/src/commonTest/kotlin/library/BackupMappingTest.kt`
- `core/src/commonTest/kotlin/library/PrefTest.kt` (only if it stops compiling)
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_data.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_data.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_data.xml`
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/kotlin/ManualInstall.kt`
- `ui/src/commonMain/kotlin/RemotePlaylistScreen.kt`
- `docs/adr/0013-restore-repo-trust.md` (new)

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step. Read `docs/adr/0003-extension-trust.md`, `0005-user-granted-domains.md` and `0009-manual-install.md` first: this module enforces them.

2. Move, no behaviour change. Create `Trust.kt` with a KDoc header naming ADR 0003, 0005, 0009 and saying "every write to repos, extensions and grants goes through this file". Move the declarations listed under Scope verbatim (keep every `// why:` comment). Delete them from their old files and drop imports that become unused there. `./gradlew :core:jvmTest` must pass unchanged at this point. Commit.

3. The install rules as one pure function, in `Trust.kt`:
   ```kotlin
   /**
    * Whether [incoming] may be installed over [existing] from [repoUrl] ([LOCAL_REPO] for a manual install).
    * Throws [ExtensionRejected] when the id belongs to another repo (or to a repo, for a manual install) or when a repo install
    * is older than the installed version; returns the domains that still need approval, or null to go ahead.
    */
   internal fun checkInstall(existing: InstalledExtension?, incoming: Manifest, repoUrl: String, approved: Boolean): InstallResult.NeedsApproval?
   ```
   Rules, exactly today's (read `Repos.kt:72-76` and `Manual.kt:96-98` before deleting them):
   - `existing != null && existing.repoUrl != repoUrl`: manual install over a repo one -> `"${id} is installed from a repo; uninstall it first"`; otherwise `"${id} is installed from another repo"`.
   - Repo install (`repoUrl != LOCAL_REPO`) with `semver(incoming.version) < semver(existing.version)` -> `"${id} ${new} is older than the installed ${old}"`. A manual install may go back a version (ADR 0009: installing again replaces).
   - `domainsNeedingApproval(existing?.parsedManifest(), incoming)` non-empty and `!approved` -> `NeedsApproval(domains)`.
   `install` and `installUnsigned` call it and keep their own fetching / verification and writes. In `installUnsigned`, keep `if (existing == null) dao.deleteGrantsOf(m.id)` (a manual install never inherits pending grants: no repo vouches for it, ADR 0009).
   Pending grants (answer 10): in `install` (repo installs), in the same transaction as `upsertInstalled`, check the id's stored grants against the new manifest with `acceptGrant`; delete each one that throws, and replace one whose normalised form differs. So a grant restored before its extension was installed applies only if the trusted repo's manifest accepts it.

4. Grants, in `Trust.kt`:
   ```kotlin
   /** [input] normalised ([normalizeDomain]) and checked for [m] ([requireGrantable]); throws [ExtensionRejected]. */
   internal fun acceptGrant(m: Manifest, input: String): String
   /** The stored grants [m] may use: the grantable ones, in order; the rest are ignored (a manifest update can drop userDomains). */
   public fun usableGrants(m: Manifest, grants: List<String>): List<String>
   ```
   `addGrant` uses `acceptGrant`. `Runtime.kt:175`: replace `grantedDomains.forEach { requireGrantable(ext.manifest, it) }` with `val grants = usableGrants(ext.manifest, grantedDomains)` and use `grants` for `allowed` and for the `__host.grants` function (`:189`). Update the KDoc of `load` if it mentions throwing.

5. Non-transactional writers. Room transactions must not nest, so split each multi-row writer into an `internal suspend fun` taking the `ExtensionDao` that does the rows, and the public one that wraps it in `db.useWriterConnection { tx -> tx.immediateTransaction { ... } }`:
   - `dropExtension(dao, id)`: `deleteGrantsOf(id)` then `deleteInstalled(id)` (public `uninstall`).
   - `dropRepo(dao, url)`: `deleteGrantsOf` for each `installedFrom(url)`, then `deleteRepo(url)` (the FK cascades the extensions and their store; public `removeRepo`).

6. Restore, in `Trust.kt` (the repo/grant half) and `Backup.kt` (the rest):
   ```kotlin
   // Trust.kt
   public enum class RepoRestore { NEW, SAME_KEY, OTHER_KEY }
   /** A repo in a backup, compared with the key pinned on this device. [trustedByDefault]: NEW and SAME_KEY. */
   public data class RestoreRepo(val url: String, val fingerprint: String, val status: RepoRestore) {
       val trustedByDefault: Boolean get() = status != RepoRestore.OTHER_KEY
   }
   internal suspend fun Library.compareRepos(repos: List<BRepo>): List<RestoreRepo>
   /** Inside the restore transaction. Returns how many backup grants were dropped. */
   internal suspend fun Library.restoreTrust(dao: ExtensionDao, repos: List<BRepo>, grants: List<BGrant>, trusted: Set<String>, addedAtMillis: Long): Int
   ```
   - `compareRepos`: skip `LOCAL_REPO` and any repo whose key does not decode (`decodeKey` throws): it is never offered and never restored. Status from `checkRepoKey(pinned, presented)`: `FirstUse` -> NEW, `Trusted` -> SAME_KEY, `Mismatch` -> OTHER_KEY. `fingerprint` is `fingerprint(presented)`.
   - `restoreTrust` (answers 2, 7, 8):
     1. For each offered repo whose url is in `trusted`: NEW -> `insertRepos(Repo(url, key, addedAtMillis))`; SAME_KEY -> nothing; OTHER_KEY -> `dropRepo(dao, url)` then insert with the backup's key (same outcome as remove and re-add: the extensions installed under the old key go). Offered repos not in `trusted` are not restored and their pinned key, if any, stays.
     2. `deleteAllGrants()` (restore replaces grants, as today).
     3. For each backup grant: normalise it with `normalizeDomain` and drop it (count +1) when `requireDomain` rejects the result. Then, if its extension is installed (after 6.1): drop it (count +1) when the extension is installed from an offered repo that is not in `trusted` (answer 7) or `acceptGrant(ext.parsedManifest(), domain)` throws. If the extension is not installed, keep it as a pending grant (answer 10: a grant row holds only extensionId + domain, so its repo is unknowable offline; it is safe because the extension can only be installed later from a pinned repo, and `install` validates pending grants against that manifest, step 4). Write kept grants with `addGrants(Grant(id, normalised))`. Duplicates after normalisation collapse (the insert ignores conflicts) and are not counted as dropped.
   - `Backup.kt`:
     ```kotlin
     /** A read backup, checked, waiting for the user to pick the repos to trust. */
     public class RestorePreview internal constructor(internal val backup: Backup, public val repos: List<RestoreRepo>)
     public data class RestoreResult(val droppedGrants: Int)
     /** Reads and checks [bytes] (throws [BackupRejected]) and compares its repos with the pinned ones. Writes nothing. */
     public suspend fun Library.previewRestore(bytes: ByteArray): RestorePreview
     /** Restores [preview], trusting only the repos in [trusted]. */
     public suspend fun Library.restoreBackup(preview: RestorePreview, trusted: Set<String> = preview.repos.filter { it.trustedByDefault }.map { it.url }.toSet()): RestoreResult
     /** [previewRestore] then [restoreBackup] with the default picks (tests, scripts). */
     public suspend fun Library.restoreBackup(bytes: ByteArray): RestoreResult
     ```
     In the transaction body (`Backup.kt:274-305`) replace lines 284-286 with `dropped = restoreTrust(db.extensions(), b.repos, b.grants, trusted, b.createdAtMillis)`; everything else stays. Update the KDoc at `:271` (repos: only the trusted ones; grants: only those an installed extension accepts). Update the `TableMapping("repos", ...)` excluded note only if its text becomes wrong; the mapping test must stay green.

7. ADR `docs/adr/0013-restore-repo-trust.md` ("Status: accepted, 2026-11-18. Amends [0003] and [0005]."), short, in the style of 0009: Context (restore used to insert every backed-up repo silently and replace grants verbatim); Decision (the five rules of step 6 and the dialog defaults; a checked different key replaces the pinned one like remove and re-add; an unchecked repo is not restored and the grants of extensions installed from it are dropped; grants for installed extensions are restored only when the extension accepts them; grants for extensions not installed stay pending and are checked against the manifest when the extension is installed from a trusted repo, and a manual install never inherits them); Consequences.

8. UI, `DataSettings.kt:116-123`:
   - The restore picker now reads the file and previews it inside `launchOp`-style error handling (a `BackupRejected` shows as today's failure notice): `pendingRestore` becomes `RestorePreview?`.
   - No repos in the preview (answer 9): the same `ConfirmDialog` as today.
   - Repos present: an `AlertDialog` with the same title, body and confirm label, plus a "Extension repositories" header and one row per repo: a `Checkbox` (initial `trustedByDefault`), the URL, the fingerprint in `FontFamily.Monospace` (as `ExtensionSettings.kt:233`), and the status line (new / same key / different key, the last in `MaterialTheme.colorScheme.error`). Make the list scroll if long.
   - Confirm runs `library.restoreBackup(preview, checked)` and shows `data_restored` when `droppedGrants == 0`, else `data_restored_dropped` with the count.
   - New strings in `values/strings_data.xml`, with Portuguese (`values-pt`) and Simplified Chinese (`values-zh`) translations: `data_restore_repos` ("Extension repositories"), `data_restore_repo_new` ("New: trust this key"), `data_restore_repo_same` ("Same key as trusted now"), `data_restore_repo_changed` ("Different key from the one trusted now; checking it removes extensions installed under the old key"), `data_restored_dropped` ("Backup restored. %1$d domain grants were dropped"). No `\'` escapes (`StringResourcesTest`).

9. `errorText()` swaps at the four sites listed under Scope; import `io.gitlab.marcosfariasdev.tyba.core.extension.errorText` where needed. Keep each site's surrounding text (`ManualInstall.kt:49` keeps the `"$name: "` prefix).

10. Tests.
   - New `TrustRulesTest.kt` (extension package; use `manifest()` / `Keys` from `Fixtures.kt`, `InstalledExtension` rows built in the test): `installMatrix` as one table of rows `(existing repoUrl/version/domains or none, incoming repoUrl/version/domains, approved) -> expected` where expected is `Ok`, `Approval(setOf(...))` or `Rejected`, covering at least: fresh repo install unapproved -> approval of all domains; approved -> ok; fresh manual install -> approval; repo update same domains -> ok; repo update with a new domain -> approval of only it; repo downgrade (even approved) -> rejected; same version reinstall -> ok; other repo -> rejected; manual over repo -> rejected; repo over manual -> rejected; manual downgrade -> ok; manual with a new domain -> approval. Also `acceptGrantNormalises` (`"https://Video.Example.org:8080/x"` -> `"video.example.org"`; manifest without `userDomains` -> rejected; `"bad/host"` after normalising to an invalid domain -> rejected) and `usableGrantsFilters`.
   - `ReposTest.kt`: add `noOrphanGrants`: after each of `uninstall`, `removeRepo`, a restore with that repo unchecked, and a restore with the repo's key changed and checked, no grant of the removed or replaced extensions remains, except pending grants the backup itself carried. Keep `restoredGrantsApplyToRepoInstall` (`:133-139`) passing unchanged (answer 10), and add `pendingGrantCheckedAtInstall`: seed pending grants `"video.example.org"` and `"bad/host"`-style invalid one for `test.ext`, install a manifest without `userDomains` -> both deleted; with `userDomains` -> the valid one kept, the invalid one deleted.
   - `ManualTest.kt`: `grantsDoNotOutliveUninstall` stays as is (it seeds through the DAO on purpose).
   - `RuntimeTest.kt`: rewrite `grantsNeedUserDomainsManifest` (`:101-106`) as `badStoredGrantsAreSkipped`: loading with a grant for a manifest without `userDomains`, and with `"bad/host"` for one with it, succeeds; `grants.domains` is empty; a fetch to the skipped host is refused.
   - New `RestoreTrustTest.kt` (library package; repos with real keys from `Keys().public` base64): `previewMarksRepos` (NEW / SAME_KEY / OTHER_KEY, defaults true / true / false, a bad-key repo and `local:` are not listed, a backup without repos gives an empty list); `uncheckedRepoNotRestored` (NEW unchecked: no row; SAME_KEY unchecked: row kept, grants of its extensions dropped); `checkedOtherKeyReplaces` (pinned key replaced, extensions from the old key gone, their old grants deleted; the backup's grants for those ids come back as pending); `badGrantsDroppedAndCounted` (an invalid domain, a grant for an installed extension without `userDomains`, a grant for an installed extension from an unchecked repo: all dropped, `droppedGrants == 3`; a good one for an installed `userDomains` extension restored normalised); `pendingGrantsKept` (a grant for an extension not installed survives the restore normalised, not counted, and applies after `install` from a trusted repo); `nothingWrittenOnPreview`.
   - `BackupTest.kt` and `BackupMappingTest.kt` round trips: they seed repo keys `"key"` / `"pk"` and a grant for an extension that is not installed. Give the repo a valid key (`Base64.encode(ByteArray(32) { it.toByte() })`) so it is offered and restored; the grant survives as a pending grant (answer 10), so the snapshots still compare equal. Keep every column covered.
11. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*TrustRulesTest*' --tests '*RestoreTrustTest*' --tests '*ReposTest*' --tests '*ManualTest*' --tests '*RuntimeTest*' --tests '*BackupTest*' --tests '*BackupMappingTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f core/src/commonMain/kotlin/extension/Trust.kt
test -f docs/adr/0013-restore-repo-trust.md
test "$(grep -rlE '(extensions\(\)|dao)\.(insertRepos|deleteRepo|upsertInstalled|deleteInstalled|addGrants|removeGrant|deleteGrantsOf|deleteAllGrants)\(' core/src/commonMain ui/src/commonMain)" = "core/src/commonMain/kotlin/extension/Trust.kt"
! grep -nE 'fun (Library\.)?(hostAllowed|isAllowed|isAllowedChatUrl|normalizeDomain|requireGrantable|requireDomain|domainsNeedingApproval|checkRepoKey|install|installUnsigned|uninstall|removeRepo|addGrant|removeGrant|trustRepo)\(' core/src/commonMain/kotlin/extension/Repos.kt core/src/commonMain/kotlin/extension/Manual.kt core/src/commonMain/kotlin/extension/Compat.kt core/src/commonMain/kotlin/extension/Http.kt core/src/commonMain/kotlin/extension/Chat.kt core/src/commonMain/kotlin/extension/Signing.kt
! grep -n 'requireGrantable' core/src/commonMain/kotlin/extension/Runtime.kt
grep -q 'previewRestore' ui/src/commonMain/kotlin/DataSettings.kt
grep -q 'data_restored_dropped' ui/src/commonMain/composeResources/values-pt/strings_data.xml
grep -q 'data_restored_dropped' ui/src/commonMain/composeResources/values-zh/strings_data.xml
! grep -n 'simpleName' ui/src/commonMain/kotlin/ExtensionSettings.kt ui/src/commonMain/kotlin/ManualInstall.kt ui/src/commonMain/kotlin/RemotePlaylistScreen.kt
```

## Risks
- Pending grants (answer 10, supersedes the not-installed part of answer 2): a backup restored on a fresh device keeps a `userDomains` extension's hosts until the user reinstalls it; `install` then keeps only the ones the trusted manifest accepts. Grants are therefore not always tied to an installed extension: tests must not assert "every grant has an installed extension" in general.
- Room transactions do not nest: only the public wrappers open `useWriterConnection`; `restoreTrust` runs inside `restoreBackup`'s transaction and must call the internal non-transactional helpers.
- `RestorePreview` holds the decoded backup in memory between the two steps (at most 64 MB, `MAX_BACKUP_BYTES`); the dialog drops it on dismiss.
- The DAO-write grep only sees `db.extensions().x(` and `dao.x(`; keep that naming in `Trust.kt` (`val dao = db.extensions()`), or the check can pass while a writer hides elsewhere.
- Moving declarations between files of one package keeps every import valid; if the IDE adds explicit imports elsewhere, remove them.
- Sibling 001.2 owns `ui/.../player/PlayerScreen.kt`, `MusicPlayer.kt`, `core/.../player/*` and `testing/.../FakeEngine.kt`; sibling 001.3 owns `Media.kt`, `player/PlayerActions.kt`, `DownloadsSection.kt`, `PlaylistsSection.kt` and `library/ItemActions.kt`. Do not edit them.
