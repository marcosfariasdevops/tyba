---
id: 001.5
title: Per-extension settings page opened from its row; instances move there and the Instances section goes
wave: 001
depends_on: []
---

## Goal
Grill feature 2 / Q1. Tapping an installed extension's row in Settings > Extensions opens that extension's own settings page. Its instance list (the user-granted domains, ADR 0005; for YouTube these are Piped API instances) moves to that page, and the separate "Instances" section at the bottom of the Extensions settings is removed. The page is the home for future per-extension settings.

## Scope
In: `ExtensionSettings.kt` (row click, remove the Instances section, show the page), a new `ExtensionPage.kt`, strings.
Not in: icons (002.1 replaces the letter avatar with the extension's icon on the rows and on this page), a navigation route (the page is local state inside the Extensions category, like a drill-down; it needs no `App.kt` change), any change to grant logic in core (`addGrant`/`removeGrant` stay as they are).

## Files
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/kotlin/ExtensionPage.kt` (new)
- `ui/src/commonMain/composeResources/values/strings_extensions.xml`

## Steps
Context: read `ui/src/commonMain/kotlin/ExtensionSettings.kt` (all), `ui/src/commonMain/kotlin/SettingsScreen.kt` (`SettingsScreen` two-pane vs drill-down, `SettingsPage`, `SettingRow`, `SettingNote`, `BackHandler` use), `ui/src/commonMain/kotlin/Components.kt` (`Avatar`, `SectionHeader`, `IconAction`), `core/src/commonMain/kotlin/extension/Repos.kt` (`parsedManifest`, `addGrant`, `removeGrant`), `docs/adr/0005-user-granted-domains.md`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `ExtensionSettings.kt`:
   - Add `var openId by rememberSaveable { mutableStateOf<String?>(null) }`. When `openId` names an installed extension, render `ExtensionPage(library, ext, grants.filter { it.extensionId == ext.id }, onBack = { openId = null })` instead of the list and return (the confirm/approval/trust dialogs below can stay composed; they are null then). If the extension disappears (uninstalled elsewhere), reset `openId` to null.
   - Installed rows: pass `onClick = { openId = ext.id }` to `SettingRow`. Keep the trailing Update and Uninstall actions as they are.
   - Delete the whole `federated` / Instances block (the `SectionHeader(ext_instances_title)` and the per-extension grants and `InputRow`).
   - Make `InputRow` and `ActionRunner`/`rememberActionRunner` `internal` (not private) so `ExtensionPage.kt` can reuse them; do not duplicate them.
2. `ExtensionPage.kt` (new, package `io.gitlab.marcosfariasdev.tyba.ui`):
   ```kotlin
   @Composable
   internal fun ExtensionPage(library: Library, ext: InstalledExtension, grants: List<Grant>, onBack: () -> Unit)
   ```
   - `BackHandler { onBack() }` (`androidx.compose.ui.backhandler.BackHandler`, `@OptIn(ExperimentalComposeUiApi::class)` as in `SettingsScreen.kt`). It is composed after the category's own handler, so system back closes the page first.
   - Header row (padding `Spacing.gutter`): `IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back), onBack)`, `Avatar(ext.name)`, then a column with `ext.name` (`titleLarge`) and `stringResource(Res.string.ext_meta, ext.version, <repo host>)` (move the private `host(url)` helper to `internal` if needed).
   - Parse the manifest once: `val m = remember(ext.manifest) { runCatching { ext.parsedManifest() }.getOrNull() }`.
   - Section `ext_page_domains_title` ("Can reach"): one `SettingRow` per `m.domains` entry, monospace not required; if empty, `SettingNote(ext_page_no_domains)`.
   - When `m?.userDomains == true`: section `ext_instances_title` ("Instances"), `SettingNote(ext_instances_hint)`, one `SettingRow(g.domain)` per grant with the existing remove `IconAction` (`ext_remove_instance`, `library.removeGrant(ext.id, g.domain)`), then the `InputRow` (`ext_instance_label`, `ext_add_instance`) calling `library.addGrant(ext.id, host)` and clearing the field, both through an `ActionRunner` so failures show `SettingNote(stringResource(Res.string.common_failed, it), error colour)`; show the runner's error the same way the list does.
   - When the extension has no user domains: `SettingNote(ext_page_no_settings)`.
3. `strings_extensions.xml`: add `ext_instances_hint` "Servers this extension may use, tried in the order added", `ext_page_domains_title` "Can reach", `ext_page_no_domains` "Only the servers you add below", `ext_page_no_settings` "This extension has no settings yet", `ext_open` "Open %1$s settings" (use it as the row's `onClickLabel` if `SettingRow` grows one; otherwise leave it unused and delete it). Keep `ext_instances_title`, `ext_instance_label`, `ext_add_instance`, `ext_remove_instance` (now used by the page).
4. Check by hand in a run if possible (`./gradlew :desktop:run` with an extension that takes user domains), otherwise rely on 003.1's screenshots: tapping the row opens the page; back (arrow, Escape/system back) returns to the list; on a wide window the page replaces the Extensions content in the right pane.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'fun ExtensionPage' ui/src/commonMain/kotlin/ExtensionPage.kt
grep -q 'openId = ext.id' ui/src/commonMain/kotlin/ExtensionSettings.kt
! grep -q 'ext_instances_title' ui/src/commonMain/kotlin/ExtensionSettings.kt
grep -q 'ext_instances_title' ui/src/commonMain/kotlin/ExtensionPage.kt
grep -q 'name="ext_page_no_settings"' ui/src/commonMain/composeResources/values/strings_extensions.xml
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/ExtensionPage.kt ui/src/commonMain/kotlin/ExtensionSettings.kt
```

## Risks
- 002.1 edits both `ExtensionSettings.kt` and `ExtensionPage.kt` next wave (icons); keep the `Avatar(ext.name)` calls as single, easy-to-replace expressions.
- `SettingsPage` wraps the category in a `verticalScroll` column; the page must not use a `LazyColumn` (nested scroll crash). Plain `Column` content only.
- The Instances section used to list every grant of every federated extension; the page lists only the opened extension's grants (`grants.filter { it.extensionId == ext.id }`).
- `UiShots` has `settings-extensions` and `empty-settings-extensions` shots: the list must still render the same rows (only the Instances section disappears).
