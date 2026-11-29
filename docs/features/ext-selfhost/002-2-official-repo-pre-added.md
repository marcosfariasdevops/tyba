---
id: 002.2
title: "#322: the official extension repo is pre-added with a pinned key, removable and re-addable"
wave: 002
depends_on: [001.1]
---

## Goal
Issue #322, ADR 0120 (`docs/adr/0120-official-extension-repo.md`, which amends ADR 0003). The app pre-adds the official repo on first run and on upgrade:
- URL: `https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json`;
- Ed25519 public key (base64): `YWMBT5N16kYiNiggoVWeCOisk4KEmsg5DGfS5k+fG6E=`.

The key is pinned, so there is no trust-on-first-use prompt. Nothing is installed by default. If the user removes the repo, a persisted flag keeps it removed until they re-add it with one action in Settings › Extensions › Repositories. A failed fetch (Pages not live yet) behaves like any unreachable repo: one failure note, no loop, nothing blocked.

This plan sits in wave 002 only because it shares `PrefRegistry.kt` with 001.1; it does not use 001.1's code.

## Scope
In scope:
- In `Trust.kt`:
  - the constants;
  - a device flag pref;
  - `seedOfficialRepo` and `addOfficialRepo`;
  - `removeRepo` sets the flag;
  - `compareRepos` never offers the official URL with another key.
- `Repos.kt`: `previewRepo` treats the built-in key as pinned for the official URL when no row exists, so typing the URL by hand can never pin another key.
- `Startup.kt`: seed at start.
- The UI on the Repositories page:
  - the official repo shows by name;
  - while it is absent, an "Add" row re-adds it;
  - typing its URL re-adds it without a prompt.
- One new strings file.
- Tests.
- Docs that describe the present: `docs/PRD.md` and the three READMEs.

Out of scope:
- publishing `index.json` (done in the `tyba-official-extensions` repo);
- installing anything by default;
- first-run onboarding changes;
- `ExtensionPage.kt` and `strings_extension_fields.xml` (sibling plan 002.1);
- `docs/adr/README.md`, new ADRs, and edits to ADR 0003/0120 (they already say this).

## Files
- `sharedLogic/src/commonMain/kotlin/extension/Trust.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Repos.kt` (`previewRepo` only)
- `sharedLogic/src/commonMain/kotlin/library/Startup.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt` (`AllPrefs` only)
- `sharedLogic/src/commonTest/kotlin/extension/OfficialRepoTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/library/StartupTest.kt` (one new test)
- `sharedUI/src/commonMain/kotlin/ExtensionSettings.kt` (the `ExtPage.REPOS` branch only)
- `sharedUI/src/commonMain/kotlin/OfficialRepo.kt` (new)
- `sharedUI/src/commonMain/composeResources/values/strings_official_repo.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-pt/strings_official_repo.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-zh/strings_official_repo.xml` (new)
- `sharedUI/src/jvmTest/kotlin/OfficialRepoSettingsTest.kt` (new)
- `docs/PRD.md` (line 11), `README.md`, `README.pt-BR.md`, `README.zh-CN.md` (the "no sources of its own" line 5 and the "Add a repo" line 28 in each)

## Steps
1. **`Trust.kt`** (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.extension`; every repo write goes through this file).
   - `public const val OFFICIAL_REPO_URL: String = "https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json"` and `public const val OFFICIAL_REPO_KEY: String = "YWMBT5N16kYiNiggoVWeCOisk4KEmsg5DGfS5k+fG6E="`. Add KDoc citing ADR 0120: the key is release-critical, and rotating it means an app release.
   - `internal val OfficialRepoRemovedPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}repos.officialRemoved", PrefScope.DEVICE, false)`. Add a `// why:` comment: a removal is the user's choice on this device and must survive upgrades. It is device-scoped, so it is neither synced nor backed up.
   - `public suspend fun Library.seedOfficialRepo()`: `if (prefValue(OfficialRepoRemovedPref)) return`, then `db.extensions().insertRepos(listOf(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY, clock())))`. `insertRepos` is `OnConflictStrategy.IGNORE`, so an existing row is kept.
   - `public suspend fun Library.addOfficialRepo()`: `set(OfficialRepoRemovedPref, false)`, then `seedOfficialRepo()`.
   - `removeRepo(url)`: inside the transaction, after `dropRepo`, `if (url == OFFICIAL_REPO_URL) set(OfficialRepoRemovedPref, true)`. Calling `set` after the transaction block is fine too. Do not change `dropRepo`, which the restore also uses.
   - `trustRepo(preview)`: in the `KeyCheck.Trusted` branch, `if (preview.url == OFFICIAL_REPO_URL && db.extensions().repo(preview.url) == null) addOfficialRepo()`.
   - `compareRepos`: after decoding `presented`, `if (r.url == OFFICIAL_REPO_URL && !presented.contentEquals(decodeKey(OFFICIAL_REPO_KEY))) return@mapNotNull null`. A backup is untrusted input and must not pin another key for the official URL.
   - Imports: `prefValue`, `set`, `boolPref`, `Pref`, `PrefScope` and `DEVICE_PREFIX` from `...sharedlogic.library`.
   - Add `OfficialRepoRemovedPref` to `AllPrefs` in `PrefRegistry.kt`, next to `TrackingSeededPref`, with its import.
2. **`Repos.kt`, `previewRepo`.** Change `val pinned = db.extensions().repo(url)?.publicKey?.let(::decodeKey)` to `val pinned = (db.extensions().repo(url)?.publicKey ?: OFFICIAL_REPO_KEY.takeIf { url == OFFICIAL_REPO_URL })?.let(::decodeKey)`, with a `// why:` comment (ADR 0120: the official repo's key ships with the app, so it never asks for trust on first use). The result:
   - the official index with its real key is `Trusted`;
   - one with another key is `Mismatch`.
3. **`Startup.kt`.** As the first line inside the `scope.launch { ... }` block of `Library.start`, add `attempt { seedOfficialRepo() }`, with a comment: "ADR 0120: pre-added on first run and on upgrade unless the user removed it". It runs before the refresh and needs no network.
4. **`OfficialRepoTest` (new, `sharedLogic/src/commonTest/kotlin/extension`).** Use `testLibrary()` with `runTest`/`runBlocking`, as in `ReposTest`.
   - `theUrlIsNormalAndTheKeyIsValid`:
     - `normalizeRepoUrl(OFFICIAL_REPO_URL) == OFFICIAL_REPO_URL`;
     - `decodeKey(OFFICIAL_REPO_KEY).size == 32`;
     - `fingerprint(...)` does not throw.
   - `seedingAddsItOnceWithThePinnedKey`: seed twice. `listRepos()` holds one row with the URL and the key.
   - `aRemovedRepoStaysRemovedUntilReAdded`: `seedOfficialRepo()`, `removeRepo(OFFICIAL_REPO_URL)`, `seedOfficialRepo()`, and the row is absent. Then `addOfficialRepo()`: the row is present and `prefValue(OfficialRepoRemovedPref)` is false.
   - `removingAnotherRepoDoesNotSetTheFlag`.
   - `previewTrustsOnlyTheBuiltInKey`. Build `testLibrary(http = HttpClient(MockEngine { respond(indexJson) }))` serving an index whose `publicKey` is:
     - `OFFICIAL_REPO_KEY`: with no row, `previewRepo(OFFICIAL_REPO_URL).key == KeyCheck.Trusted`, and `trustRepo(preview)` inserts the row;
     - another valid key (generate one as `ReposTest` does): `KeyCheck.Mismatch`.

     Copy the index-building helpers from `ReposTest`/`Fixtures.kt`.
   - `aBackupCannotPinAnotherKeyForTheOfficialUrl`: `compareRepos(listOf(BRepo(OFFICIAL_REPO_URL, otherKey, …)))` is empty. With `OFFICIAL_REPO_KEY` after a removal it is offered as `NEW`. `BRepo` is internal in `library`; if it cannot be reached from this package, put the test in `sharedLogic/src/commonTest/kotlin/library/RestoreTrustTest.kt` instead, following that file.
   - In `StartupTest`, add `theOfficialRepoIsPreAddedAtStart`, following the existing `startupTest { scope -> ... l.start(scope, backupFolder = MemoryBackupFolder()) }` pattern. It waits for the repo with `l.db.extensions().observeRepos().first { it.isNotEmpty() }` inside `withTimeout`, as the file does elsewhere. A second case sets `OfficialRepoRemovedPref` true first: after the start-up work has run, the repo is still absent. Use the file's existing way of waiting for start-up work.

   Commit: `feat(extensions): pre-add the official repo with its pinned key`.
5. **Strings (`strings_official_repo.xml`, new, in values, values-pt and values-zh).** Give real pt-BR and zh-CN translations. Do not use `\'`. Use every key.
   - `ext_official_repo_name` = "Tyba official extensions"
   - `ext_official_repo_hint` = "Sources for servers you run and public-domain media. Nothing is installed until you pick it."

   Reuse the existing `ext_add_repo` ("Add repo") for the button.
6. **`OfficialRepo.kt` (new, sharedUI, package `io.gitlab.marcosfariasdev.tyba.sharedui`).** The name must not end in `Settings`, so the ArchitectureTest row rule does not apply to it.
   - `@Composable internal fun repoTitle(url: String): String = if (url == OFFICIAL_REPO_URL) stringResource(Res.string.ext_official_repo_name) else url`.
   - `@Composable internal fun OfficialRepoOffer(busy: Boolean, onAdd: () -> Unit)`. It renders `SettingRow(name, hint) { FilledTonalButton(onAdd, Modifier.testTag("official-repo-add"), enabled = !busy) { Text(stringResource(Res.string.ext_add_repo)) } }`, with `name` and `hint` read into `val`s from `stringResource` first.
7. **`ExtensionSettings.kt`, the `ExtPage.REPOS` branch only.**
   - Above the `if (repos.isEmpty()) SettingNote(ext_no_repos)` line, add `if (repos.none { it.url == OFFICIAL_REPO_URL }) OfficialRepoOffer(r.busy) { r.run { library.addOfficialRepo() } }`.
   - In `repos.forEach`, change `SettingRow(repo.url, …)` to `SettingRow(repoTitle(repo.url), …)`. Keep the fingerprint hint and the delete action, which works for the official repo as for any other.
   - In the `InputRow` action's `KeyCheck.Trusted` branch, `if (repos.none { it.url == p.url }) library.trustRepo(p) else message = Res.string.ext_already_added`. The official URL typed by hand after removal is re-added with no prompt (step 1 `trustRepo`).
   - Leave the `LaunchedEffect(repos)` fetch as it is. A 404 or an offline official repo sets `loadError` once per change of the repo list, the same as any unreachable repo. Do not add retries.
8. **`OfficialRepoSettingsTest` (new, `sharedUI/src/jvmTest/kotlin`).** Copy the setup style of `ExtensionTitlesLanguageTest` and `ExtensionSettingsTest`: `testLibrary()` and `TestHost`, rendering `SettingsScreen(library, SettingsSection.REPOS, { }, null)`.
   - `theSeededRepoShowsByNameAndTheOfferIsHidden`: `runBlocking { lib.seedOfficialRepo() }`. The `ext_official_repo_name` text exists and `official-repo-add` does not. The default MockEngine 404 only adds a failure note; assert that the page still renders.
   - `removingThenAddingBringsItBack`:
     - seed;
     - click the remove icon (content description `ext_remove`), then confirm with the `ext_remove` button in the dialog;
     - `waitForIdle()`;
     - the repo is gone from `db.extensions().listRepos()` and `official-repo-add` exists;
     - click it. The repo is back and `official-repo-add` is gone.

   No `waitUntil` for Room rows (docs/testing.md).
9. **Docs (describe the present).**
   - `docs/PRD.md` line 11: "The app has no scraping code and no default repo." becomes "The app has no scraping code. It ships one repo pre-added, the official one, limited to own-server and public-domain sources; users add any other repo." Link ADR 0120 (`adr/0120-official-extension-repo.md`) next to the existing links.
   - `README.md`:
     - line 5: "they come from signed extensions in a repo you add" becomes "they come from signed extensions: the official repo (your own servers and public-domain media) is pre-added, and you can add others";
     - line 28: "Add a repo in Settings › Extensions." becomes "The official repo is already in Settings › Extensions › Repositories; add others there.";
     - mirror both lines in `README.pt-BR.md` and `README.zh-CN.md` (same line numbers, same meaning).
   - Keep link targets that exist; `scripts/check/docs.sh` runs in CI, not here.

   Commit: `docs: the official repo ships pre-added`.
10. Run `./gradlew spotlessApply`. Final commit: `feat(extensions): re-add the official repo in one action`, whose last line is `Closes #322`. Order the commits so that this UI commit comes last.

## Acceptance
```sh
./gradlew :sharedLogic:jvmTest --tests '*OfficialRepoTest' --tests '*StartupTest' --tests '*ReposTest' --tests '*RestoreTrustTest' --tests '*TrustRulesTest' --tests '*PrefTest' --tests '*PrefRoutingTest'
./gradlew :sharedUI:jvmTest --tests '*OfficialRepoSettingsTest' --tests '*ExtensionSettingsTest' --tests '*StringResourcesTest'
./gradlew :testing:jvmTest --tests '*ArchitectureTest'
./gradlew spotlessCheck
./gradlew :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
./gradlew :sharedUI:detektMainJvm :sharedUI:detektTestJvm
./gradlew :sharedUI:lintAndroidMain
grep -q 'YWMBT5N16kYiNiggoVWeCOisk4KEmsg5DGfS5k+fG6E=' sharedLogic/src/commonMain/kotlin/extension/Trust.kt
grep -q 'https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json' sharedLogic/src/commonMain/kotlin/extension/Trust.kt
grep -q 'seedOfficialRepo' sharedLogic/src/commonMain/kotlin/library/Startup.kt
grep -q 'ext_official_repo_name' sharedUI/src/commonMain/composeResources/values-pt/strings_official_repo.xml
grep -q 'ext_official_repo_name' sharedUI/src/commonMain/composeResources/values-zh/strings_official_repo.xml
! grep -q 'no default repo' docs/PRD.md
```

## Risks
- **The pref registry.** `PrefTest.everyDeclaredPrefIsListedAndScoped` fails unless `OfficialRepoRemovedPref` is in `AllPrefs`. Plan 001.1 (wave 001) also edited `PrefRegistry.kt`, so rebase on it first.
- **The architecture row rule.** `ExtensionSettings.kt` ends in `Settings`, so `ArchitectureTest.noSettingsFileWritesARowFromAResourceTitle` flags `SettingRow(stringResource(Res.string.…))` there. Put resource-titled rows in `OfficialRepo.kt` and call `repoTitle(...)`.
- **Other tests that start the app.** `Library.start` now writes a repo row. Tests that call `start` (`StartupTest`, `UiShots`, anything rendering `App`) see one repo, and its fetch fails against the test MockEngine with a caught error. If another test asserted an empty repo list after `start`, update that assertion; do not skip the seed in tests.
- **The `restoreTrust` path.** `RepoRestore.OTHER_KEY` calls `dropRepo` directly, not `removeRepo`. That is intended: a replaced key is not a user removal. The `compareRepos` guard keeps a foreign key off the official URL anyway.
- **Pages not live yet.** Until the official `index.json` is published, the Add page shows a single "Failed: …" note for it. That is the expected behaviour for an unreachable repo (grill.md), not an error to fix.
- **Sibling plan 002.1** owns `ExtensionPage.kt` and `strings_extension_fields.xml`; do not touch them.
- **`ANDROID_HOME`.** If the worktree has no `local.properties`, run `export ANDROID_HOME=$HOME/.local/opt/android-sdk` before Gradle.

### Critical Files for Implementation
- /home/fedora/Projects/tyba.worktrees/feat-322-ship-the-official-extension-repo-pre-add/sharedLogic/src/commonMain/kotlin/extension/Runtime.kt
- /home/fedora/Projects/tyba.worktrees/feat-322-ship-the-official-extension-repo-pre-add/sharedLogic/src/commonMain/kotlin/extension/Compat.kt
- /home/fedora/Projects/tyba.worktrees/feat-322-ship-the-official-extension-repo-pre-add/sharedLogic/src/commonMain/kotlin/extension/Trust.kt
- /home/fedora/Projects/tyba.worktrees/feat-322-ship-the-official-extension-repo-pre-add/sharedUI/src/commonMain/kotlin/ExtensionPage.kt
- /home/fedora/Projects/tyba.worktrees/feat-322-ship-the-official-extension-repo-pre-add/sharedUI/src/commonMain/kotlin/ExtensionSettings.kt
