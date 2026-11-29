---
id: 002.1
title: "#323 UI: server, text and secret fields on the extension page, with the cleartext warning"
wave: 002
depends_on: [001.1]
---

## Goal
Issue #323, ADR 0121. The extension page (Settings › Extensions › Installed › an extension) shows the declared settings of the three types from plan 001.1:
- `server`: an address field that validates and normalises on save;
- `text`: a one-line field;
- `secret`: a masked field. The saved value is never shown, and it is stored with `extensionSecretPref`.

The page warns, without blocking, when a `secret` would go to an `http` server outside a private network. This plan's final commit closes #323.

## Scope
In scope:
- New branches in `DeclaredSettingRow` (`ExtensionPage.kt`).
- A new file of field composables.
- One new strings file in three locales.
- One new UI test.

Out of scope:
- any sharedLogic change; plan 001.1 already added `normalizeServerUrl`, `sendsSecretInClear`, `extensionSecretPref`, `SETTING_SERVER`, `SETTING_TEXT` and `SETTING_SECRET`. If one is missing, 001.1 is not merged: stop;
- `ExtensionSettings.kt`, `strings_extensions.xml`, `Trust.kt` and `Repos.kt` (sibling plan 002.2 owns them);
- `docs/adr/README.md`, and new ADRs.

## Files
- `sharedUI/src/commonMain/kotlin/ExtensionPage.kt` (`DeclaredSettingRow` and its call site only)
- `sharedUI/src/commonMain/kotlin/ExtensionSettingFields.kt` (new)
- `sharedUI/src/commonMain/composeResources/values/strings_extension_fields.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-pt/strings_extension_fields.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-zh/strings_extension_fields.xml` (new)
- `sharedUI/src/jvmTest/kotlin/ExtensionSettingFieldsTest.kt` (new)

## Steps
Package `io.gitlab.marcosfariasdev.tyba.sharedui`; resources come from `io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res`.

1. **Strings (`strings_extension_fields.xml`, new, in values, values-pt and values-zh).** Give real Portuguese (pt-BR) and Simplified Chinese translations. Do not use `\'` (`StringResourcesTest`). Every key must be used, or Android Lint fails on unused resources.
   - `ext_server_invalid` = "Enter an address that starts with http:// or https://, such as http://192.168.1.10:8096"
   - `ext_secret_saved` = "Saved on this device. Type a new one to replace it."
   - `ext_secret_unset` = "Not set"
   - `ext_secret_cleartext` = "%1$s uses plain http, so this password crosses the network unencrypted. Use https, or a server on your own network."

   Reuse the existing `common_save` and `common_clear` for the buttons.
2. **`ExtensionSettingFields.kt` (new).** The file name must not end in `Settings` (`ArchitectureTest.noSettingsFileWritesARowFromAResourceTitle`). It holds:
   - `@Composable internal fun SettingFieldRow(title: String, hint: String?, value: String, onValue: (String) -> Unit, tag: String, masked: Boolean, keyboard: KeyboardType, canSave: Boolean, onSave: () -> Unit, onClear: (() -> Unit)?, note: String? = null, noteIsError: Boolean = false)`. A `Column(Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.sm))` holding:
     - an `OutlinedTextField(value, onValue, Modifier.fillMaxWidth().testTag(tag), label = { Text(title) }, supportingText = hint?.let { { Text(it) } }, singleLine = true, visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None, keyboardOptions = KeyboardOptions(keyboardType = keyboard))`;
     - then a `Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End))` with a `TextButton(common_clear)` (tag `"$tag-clear"`, only when `onClear != null`) and a `FilledTonalButton(common_save)` (tag `"$tag-save"`, `enabled = canSave`);
     - then `note`, when set, in `MaterialTheme.colorScheme.error` when `noteIsError`, else `onSurfaceVariant`.

     Copy `PasswordVisualTransformation`/`KeyboardType` usage from `NetworkSettings.kt` around lines 590-595.
   - `@Composable internal fun TextSettingField(title: String, hint: String?, stored: String?, tag: String, save: (String?) -> Unit)`. The draft is `remember(stored) { mutableStateOf(stored.orEmpty()) }`. Save is enabled when `draft.trim() != stored.orEmpty()`. It calls `save(draft.trim().ifEmpty { null })`. Clear appears when `stored != null` and calls `save(null)`.
   - `@Composable internal fun ServerSettingField(title: String, hint: String?, stored: String?, tag: String, save: (String?) -> Unit)`. Like the text field, but uses `KeyboardType.Uri`, and on Save:
     - `runCatching { normalizeServerUrl(draft) }` on success calls `save(it)`, sets `draft = it` and clears the error;
     - on failure it sets an error flag that shows `ext_server_invalid` as an error note;
     - a blank draft calls `save(null)`.
   - `@Composable internal fun SecretSettingField(library: Library, extensionId: String, spec: SettingSpec, title: String, hint: String?, cleartextHost: String?)`.
     - `val secret = rememberPref(library, extensionSecretPref(extensionId, spec.key))`;
     - the draft starts empty and is never filled from the stored value;
     - `masked = true` and `KeyboardType.Password`;
     - Save is enabled when the draft is not empty. It calls `secret.set(draft)` (not trimmed) and empties the draft;
     - Clear appears when `secret.value != null` and calls `secret.set(null)`.
     - The supporting `hint` is the spec's hint if any. The note is `ext_secret_saved` when stored, `ext_secret_unset` otherwise.
     - When `cleartextHost != null`, show an extra `SettingNote(stringResource(Res.string.ext_secret_cleartext, cleartextHost), MaterialTheme.colorScheme.error)` below. Never render `secret.value`.
   - `@Composable internal fun rememberCleartextServer(library: Library, extensionId: String, specs: List<SettingSpec>): String?`. For each spec of type `SETTING_SERVER` (iterate the list; wrap each in `key(spec.key)`), read `rememberPref(library, extensionSettingPref(extensionId, spec.key)).value`. Return the host (text between `://` and the next `/`) of the first value for which `sendsSecretInClear(value)` is true, else null.
3. **`ExtensionPage.kt`.**
   - Change `DeclaredSettingRow(library, extensionId, spec)` to also take `specs: List<SettingSpec>`, and pass `m?.settings.orEmpty()` from the call site (`m?.settings.orEmpty().forEach { DeclaredSettingRow(library, ext.id, it, m.settings) }`).
   - Add branches to the `when (spec.type)`:
     - `SETTING_TEXT -> TextSettingField(title.orEmpty(), hint, stored, "ext-setting-${spec.key}", ::save)`
     - `SETTING_SERVER -> ServerSettingField(title.orEmpty(), hint, stored, "ext-setting-${spec.key}", ::save)`
     - `SETTING_SECRET -> SecretSettingField(library, extensionId, spec, title.orEmpty(), hint, rememberCleartextServer(library, extensionId, specs))`
   - Unknown types still render nothing. Import the new constants.
   - Do not build a row from `stringResource(Res.string.…)` directly inside a `SettingRow(`/`SwitchRow(` call in a `*Settings` file (the ArchitectureTest rule); `ExtensionPage.kt` is not such a file, but keep the pattern anyway.
4. **`ExtensionSettingFieldsTest` (new, `sharedUI/src/jvmTest/kotlin`).** Copy the setup of `ExtensionTitlesLanguageTest`. Use `runDesktopComposeUiTest(400, 1600)`, `testDatabase()` and `testLibrary(db)`; insert `Repo("https://r/index.json", "k")` and `InstalledExtension("e", "https://r/index.json", "Ext", "1", manifest, "", "sig", 0)`; render `SettingsScreen(library, SettingsSection.INSTALLED, { }, null)` in `TestHost`; click "Ext".
   - The manifest is `{"id":"e","name":"Ext","version":"1","minApi":"1.33.0","domains":[],"userDomains":true,"capabilities":[],"settings":[{"key":"server","type":"server","title":"Server"},{"key":"user","type":"text","title":"User name"},{"key":"password","type":"secret","title":"Password"}]}`.
   - Reach each field with `performScrollTo()` before input. Tests:
     - `aServerAddressIsNormalisedOnSave`: type `HTTP://NAS:8096/` into `ext-setting-server` and click `ext-setting-server-save`. Then `prefValue(extensionSettingPref("e","server")) == "http://nas:8096"`.
     - `aBadServerAddressShowsTheHintAndSavesNothing`: type `nas:8096` and save. The `ext_server_invalid` text exists and the pref is still null.
     - `textSavesAndClears`: type `alice` and save; the pref is `"alice"`. Click `ext-setting-user-clear`; the pref is null.
     - `aSecretIsStoredOnTheDeviceAndNeverShown`: type `hunter2` into `ext-setting-password` and save. Then:
       - `prefValue(extensionSecretPref("e","password")) == "hunter2"`;
       - `prefValue(extensionSettingPref("e","password")) == null`;
       - `onNodeWithText("hunter2", substring = true).assertDoesNotExist()`;
       - the `ext_secret_saved` text exists.
     - `aSecretForAPublicHttpServerIsWarnedAbout`: set `extensionSettingPref("e","server")` to `http://media.example.com` before `setContent`. The text `ext_secret_cleartext` with `media.example.com` exists. A second case with `http://192.168.1.10:8096` shows no warning.

   Read strings with `runBlocking { getString(Res.string.x) }`, as `ExtensionSettingsTest` does. No `waitUntil` for prefs; `waitForIdle()` covers Room (docs/testing.md).
5. Run `./gradlew spotlessApply`. Commit: `feat(extensions): text, server and secret fields on the extension page`. The message's last line is `Closes #323`.

## Acceptance
```sh
./gradlew :sharedUI:jvmTest --tests '*ExtensionSettingFieldsTest' --tests '*ExtensionTitlesLanguageTest' --tests '*ExtensionPageScrollTest' --tests '*StringResourcesTest'
./gradlew :testing:jvmTest --tests '*ArchitectureTest'
./gradlew spotlessCheck
./gradlew :sharedUI:detektMainJvm :sharedUI:detektTestJvm
./gradlew :sharedUI:lintAndroidMain
grep -q 'ext_secret_cleartext' sharedUI/src/commonMain/composeResources/values-pt/strings_extension_fields.xml
grep -q 'ext_secret_cleartext' sharedUI/src/commonMain/composeResources/values-zh/strings_extension_fields.xml
grep -q 'SETTING_SECRET' sharedUI/src/commonMain/kotlin/ExtensionPage.kt
```

## Risks
- **Lint.** Android Lint (`lintAndroidMain`, warnings as errors) fails on an unused string or an unused import; use every new key.
- **Compose detekt rules.**
  - Wrap each `rememberPref` inside the loop in `key(spec.key)`. The manifest's list is stable, so the composable call count is stable.
  - Compose state reads must not happen in non-composable lambdas.
- **Password semantics.** A masked `OutlinedTextField` may still expose the raw text through semantics while typing. Assert that the value is absent only after save, when the draft is cleared.
- **Scrolling in the test.** The extension page can be taller than the test window; use `performScrollTo()` on each tagged field. If a field does not scroll into view, raise the test window height rather than adding waits.
- **Sibling plan 002.2** edits `ExtensionSettings.kt` (where `InputRow` lives) and adds `strings_official_repo.xml`. Do not touch them; this plan does not use `InputRow`.
