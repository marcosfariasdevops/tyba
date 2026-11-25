---
id: 004.1
title: Mihon import: the mapping screen
wave: 004
depends_on: [003.1]
---

## Goal
Last part of #173. The commit ends with `Closes #173`.

Picking a `.tachibk` in Settings > Data > Subscriptions > Import opens a mapping screen before anything is written (ADR 0087). It has:
- Sources, with how each was matched, a consent step to fetch the source lists, and a picker per source.
- Categories, each to a tag (new or existing), a status, or skip.
- A "Follow new chapters" switch.
- The backup's extension repos, offered unticked.
- The works that will not be imported.

Import runs `importMihon`, then adds the ticked repos that are Tyba repos, and reports the result. Update the PRD's Import line.

## Scope
In scope:
- A plain state holder `MihonImportDraft` (unit-tested without Compose), the screen, the DataSettings hook, strings in three locales, a compose test, and the PRD line.

Not in scope: core changes (if one is truly needed, keep it minimal and test it), tracker login (#182).

## Files
- `ui/src/commonMain/kotlin/MihonImportDraft.kt` (new)
- `ui/src/commonMain/kotlin/MihonImportScreen.kt` (new)
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_mihon.xml`, `values-pt/strings_mihon.xml`, `values-zh/strings_mihon.xml` (new)
- `ui/src/commonMain/composeResources/values*/strings_data.xml` (only `data_import_hint`)
- `ui/src/jvmTest/kotlin/MihonImportDraftTest.kt` (new)
- `ui/src/jvmTest/kotlin/MihonImportScreenTest.kt` (new)
- `docs/PRD.md`

## Steps
1. `MihonImportDraft.kt`: a class with snapshot state and no Compose UI imports (as `GroupDraft` in `GroupDraft.kt` does):
   ```kotlin
   /** What the Mihon mapping screen edits (ADR 0087), before anything is written. */
   internal class MihonImportDraft(val preview: MihonPreview, val extensions: List<ImportExtension>, val tags: List<String>) {
       var hosts: SourceHosts? by mutableStateOf(null); private set
       val picks: SnapshotStateMap<Long, SourcePick?>        // Mihon source id -> pick
       val categories: SnapshotStateMap<Long, CategoryTarget> // starts at preview.defaultCategoryTargets()
       var follow: Boolean by mutableStateOf(true)
       val repos: SnapshotStateMap<String, RepoCheck>         // url -> state; absent: unticked
       fun matched(matches: Map<Long, SourcePick?>, hosts: SourceHosts?)  // keeps a PICKED choice the user made
       fun pick(sourceId: Long, extensionId: String?)          // PICKED, or null to skip
       val notImported: List<Pair<MihonSource, String>>       // works of sources with no pick: (source, title)
       val importable: Int                                    // works whose source has a pick
       fun mapping(): MihonMapping
   }
   internal sealed interface RepoCheck { data object Checking; data class Ready(val preview: RepoPreview); data class Refused(val reason: String) }
   ```
   Tests in `MihonImportDraftTest.kt`. Build the preview with `testLibrary().previewMihon(sampleMihonBackup())` (`runBlocking`).
   - Defaults are every category as `Tag(name)` and follow on.
   - `pick(1001, "x")` gives PICKED.
   - `matched()` afterwards keeps that PICKED, but replaces non-PICKED picks.
   - `pick(3003, null)` puts Gamma in `notImported`.
   - `mapping()` carries `baseUrls` from `hosts` and the category targets.
2. `MihonImportScreen.kt`: `internal fun MihonImportDialog(library: Library, preview: MihonPreview, onDismiss: () -> Unit, onDone: (MihonImportResult, reposAdded: Int) -> Unit)`.
   - The container follows `TrackingDialog.kt:182-191`: `BasicAlertDialog` with `usePlatformDefaultWidth = false` at medium width and up, else `ModalBottomSheet`. It has a top bar with a close icon, the title `mihon_title`, and an Import button (test tag `mihon-import`) enabled when `importable > 0` and not busy. The body is a `LazyColumn`.
   - On open, load `library.importExtensions()`, the existing tags (`trackTags(library.trackedWorks().first())`), and `library.matchMihonSources(preview, null)` into the draft.
   - **Summary**: `mihon_summary` ("%1$d works, %2$d categories, %3$d sources").
   - **Sources**:
     - The consent card shows while `hosts == null` and `preview.repos` is not empty. Text `mihon_fetch_body` ("To match sources by their address, Tyba downloads the source lists of these repositories. Nothing in them is installed or run."), the repo URLs, and a button `mihon_fetch` (test tag `mihon-fetch`). The button calls `fetchMihonSourceHosts` then `matchMihonSources(preview, hosts)` then `draft.matched(...)`, with a progress indicator; failed repos are listed with `mihon_fetch_failed`.
     - Without repos, show `mihon_no_repos` ("This backup lists no repositories; sources are matched by name.").
     - One row per source (test tag `mihon-source-<id>`): name, works count (plural `mihon_works`), and the match label (`mihon_match_domain` "Matched by address", `mihon_match_name` "Matched by name", `mihon_match_picked` "Picked by you", `mihon_match_none` "Not matched: its works are not imported"). A menu button with the extension name or `mihon_skip` opens a `DropdownMenu` of `extensions` plus "Skip".
   - **Categories**: one row per category (test tag `mihon-category-<order>`) with name, count, and a menu button labelled with the target. The labels are:
     - `mihon_target_tag` "Tag: %1$s";
     - a status, via `trackStatusLabel(status, ContentType.COMIC)` (`TrackingSection.kt:139`);
     - `mihon_skip`.
     The menu offers:
     - `mihon_new_tag` "New tag…", which opens a small `AlertDialog` with a text field prefilled with the category name;
     - each existing tag;
     - each `TrackStatus`;
     - Skip.
   - **Follow**: `SwitchRow(stringResource(Res.string.mihon_follow), stringResource(Res.string.mihon_follow_hint), draft.follow)`. Wrap it in a Box with test tag `mihon-follow`. Hint: "Adds each work to Subscriptions; its chapters load on the next refresh."
   - **Repositories**, if any: title `mihon_repos`, hint `mihon_repos_hint` ("Repositories from Mihon. Tyba adds one only if it is a Tyba repository."). One checkbox row per repo (test tag `mihon-repo-<index>`), unticked. Ticking it launches `previewRepo(url)` and sets the state:
     - `Checking`, then `Ready`, showing the fingerprint of `KeyCheck.FirstUse`, or `mihon_repo_added_already` for `Trusted`;
     - `Refused`, for `ExtensionRejected` or any parse error (`mihon_repo_not_tyba` "Not a Tyba repository"), or for `Mismatch` (`mihon_repo_key_changed`).
     A refused row unticks itself.
   - **Not imported**, if any: title `mihon_not_imported` with the count, then up to 50 "Title · Source" lines and `mihon_and_more` for the rest.
   - **Import**:
     1. `busy` on; run `library.importMihon(preview, draft.mapping())`.
     2. For each `Ready` repo with `FirstUse`, call `library.trustRepo(it.preview)` and count it.
     3. `onDone(result, count)`.
     4. Errors show inline with `common_failed`.
3. `DataSettings.kt`:
   - Add state `var mihon by remember { mutableStateOf<MihonPreview?>(null) }` and `var mihonResult by remember { mutableStateOf<MihonImportResult?>(null) }`.
   - In the `importer` launcher, when `isMihonBackup(file.name)`, launch `mihon = library.previewMihon(file.readBytes())`; a `BackupRejected` shows `common_failed`. Otherwise keep today's `importFile` path.
   - Render `MihonImportDialog` while `mihon != null`. `onDone` shows the notice `mihon_result` ("Imported %1$d works, %2$d already in the library; %3$d not imported") plus `mihon_result_repos` when repos were added, and sets `mihonResult` when `notImported` is not empty.
   - That opens a small `AlertDialog` listing them with the reason (`mihon_reason_no_source` "No extension for its source", `mihon_reason_not_recognised` "The extension does not recognise its link").
4. Strings: `strings_mihon.xml` in `values`, `values-pt` and `values-zh` with every key above (translate pt and zh yourself). Update `data_import_hint` in the three `strings_data.xml` files: "OPML, Takeout CSV, FreeTube, NewPipe or Mihon backup".
5. `MihonImportScreenTest.kt`: `runDesktopComposeUiTest`, as `BackupDialogsTest` does.
   - The library has the `ms.ext` fake extension, installed as in `MihonImportTest` (copy the helper; the ui tests depend on `:testing`), and an http `MockEngine` serving `SAMPLE_MIHON_INDEX`.
   - Open the dialog on the sample preview:
     - the source row 1001 reads "Matched by name";
     - click `mihon-fetch`, and it reads "Matched by address";
     - Gamma is in the not-imported list;
     - set category 3's target to a status through the menu;
     - toggle `mihon-follow` off;
     - click `mihon-import`.
   - Then the `onDone` result has `added == 1` (only Alpha's source is installed here), no subscription was added, and the tracked row of Alpha exists.
   - A second test: ticking `mihon-repo-0` with the mock returning 404 for its Tyba index shows "Not a Tyba repository" and unticks it.
6. `docs/PRD.md`, Library > Import line: "Import: OPML, YouTube Takeout `subscriptions.csv`, FreeTube export, NewPipe export, and a Mihon backup: works become tracked comics, categories become tags or statuses, sources are matched by address, read chapters wait until each work's chapters load, and tracker links are kept ([ADR 0087](adr/0087-importing-a-mihon-backup.md))."
7. Run the acceptance commands; commit with `Closes #173`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*MihonImportDraftTest*' --tests '*MihonImportScreenTest*' --tests '*BackupDialogsTest*' --tests '*SettingsSearch*'
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
grep -q 'isMihonBackup' ui/src/commonMain/kotlin/DataSettings.kt
test -f ui/src/commonMain/composeResources/values-pt/strings_mihon.xml
test -f ui/src/commonMain/composeResources/values-zh/strings_mihon.xml
grep -q '0087-importing-a-mihon-backup' docs/PRD.md
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- A big library makes `importMihon` slow (one `resolveUrl` per work). Keep the dialog open with a progress indicator and disable Import while busy; do not run it on the UI thread.
- The ui tests need an installed fake extension; reuse the signing helper pattern from `LinkResolverTest` (`Keys`, `upsertInstalled`). If `Keys` is not reachable from ui tests, install through whatever helper the ui tests already use for extensions (grep `upsertInstalled` in `ui/src/jvmTest`).
- No verify-tyba journey can pick a file, so the PR proof is the compose test plus screenshots from it if wanted; say so in the PR.
- `scripts/check.sh` may exceed 600 s; give it a longer timeout rather than skipping it.
