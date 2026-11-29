---
id: 001.2
title: Titles language per source
wave: 001
depends_on: []
---

## Goal
Issue #400. Each source's extension page gets a "Titles language" row: Use default (the global `content.titlesLanguage`), App language, Original, or a language (romanized tags such as `ja-ro` included). The runtime for that source receives the override as `contentLanguage`. The override syncs.

## Scope
In scope:
- A per-source pref, keyed by extension id (the `source` key used everywhere), scope `PrefScope.SYNCED`.
- The runtime opened for that extension receives the resolved value as `contentLanguage`.
- The UI row on the extension page.
- ADR 0117, which amends 0041.

Out of scope:
- A per-source reading-languages override (the per-work pick covers it).
- Picking English or romaji alternative titles inside MangaDex. That is the MangaDex extension's job in tyba-extensions (ADR 0003: no source code here); mention it in the PR body as a follow-up there.
- Editing `Language.kt` (plan 001.1 owns it; plan 002.1 removes the language-list copy made here), `docs/adr/README.md` (plan 002.1), `Setting.kt`, `SettingsScreen.kt`, or any existing `strings_*.xml`.

## Files
- `sharedLogic/src/commonMain/kotlin/extension/ContentLanguage.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Repos.kt` (`openRuntime`, the `contentLanguage =` line around 107)
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `sharedLogic/src/commonTest/kotlin/extension/ContentLanguageTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/SourceTitlesLanguageTest.kt` (new)
- `sharedUI/src/commonMain/kotlin/TitlesLanguageRow.kt` (new)
- `sharedUI/src/commonMain/kotlin/ExtensionPage.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_titles_language.xml`, `values-pt/…`, `values-zh/…` (new)
- `sharedUI/src/jvmTest/kotlin/ExtensionTitlesLanguageTest.kt` (new)
- `docs/adr/0117-titles-language-per-source.md` (new)
- `docs/adr/0041-titles-in-a-preferred-language.md` (Status line only; use the real file name from `ls docs/adr/0041-*`)

## Steps
1. **`ContentLanguage.kt`.** Add:
   - `public fun sourceTitlesLanguagePref(extensionId: String): Pref<String> = stringPref("content.source.$extensionId.titlesLanguage", PrefScope.SYNCED)`, with KDoc: empty follows `TitlesLanguagePref` (ADR 0117), otherwise the same values as `TitlesLanguagePref` (`APP_LANGUAGE`, `ORIGINAL_TEXT` or a tag).
   - `public fun titlesLanguagePick(sourcePick: String, globalPick: String): String = sourcePick.ifEmpty { globalPick }`.

   Do not add a function that only reads the pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
2. **`Repos.kt`, `openRuntime`.** Change to `contentLanguage = contentLanguageFor(titlesLanguagePick(prefValue(sourceTitlesLanguagePref(extensionId)), prefValue(TitlesLanguagePref)), java.util.Locale.getDefault().toLanguageTag())`.
3. **`PrefRegistry.kt`.** Add `"ContentLanguageKt.sourceTitlesLanguagePref"` to `CoreFamilies` and `sourceTitlesLanguagePref(SAMPLE_ID)` to `AllPrefs` next to `TitlesLanguagePref`, plus the import. The test that uses this registry (find it with `grep -rln 'CoreFamilies\|AllPrefs' sharedLogic/src`) must pass.
4. **Tests.**
   - `ContentLanguageTest`: `titlesLanguagePick("", "original") == "original"`; `titlesLanguagePick("ja-ro", "original") == "ja-ro"`.
   - `SourceTitlesLanguageTest` (new, `runTest` or `runBlocking` as in neighbours): with `testLibrary()`, install two unsigned extensions whose `search` returns `contentLanguage` as the item id (bundle as in `ContentLanguageTest`; install as in `sharedUI/src/jvmTest/kotlin/SeriesLanguagesTest.kt` with `installUnsigned(parseUnsignedExtension(...))`). Set `TitlesLanguagePref` to `"en"`, `sourceTitlesLanguagePref("a.ext")` to `ORIGINAL_TEXT` and `sourceTitlesLanguagePref("b.ext")` to `"en"`. Assert that `openRuntime("a.ext")` sees `"original"` and `b.ext` sees `"en"`. Clear `a.ext`'s pref and assert it follows the global again.
5. **`strings_titles_language.xml` (new, three locales).** Keys:
   - `ext_titles_language` = "Titles language"
   - `ext_titles_language_hint` = "Language this source is asked to show titles and descriptions in"
   - `ext_titles_default` = "Use default (%1$s)"
   - `ext_titles_romanized` = "%1$s (romanized)"

   Real pt/zh translations; no `\'`.
6. **`TitlesLanguageRow.kt` (new).** Add `@Composable internal fun TitlesLanguageRow(library: Library, extensionId: String, sourceLanguages: List<String>)`:
   - Reads `rememberPref(library, sourceTitlesLanguagePref(extensionId))` and the global `rememberPref(library, TitlesLanguagePref)`.
   - Options for `ChoiceRow(title, hint, options, selected) { pref.set(it) }`, as in `ExtensionPage.RateLimitRow`:
     - `""` → `ext_titles_default` with the global's label;
     - `APP_LANGUAGE` → `playback_captions_app` with `displayLanguage(Locale.current.language)`;
     - `ORIGINAL_TEXT` → `lang_titles_original`;
     - then languages sorted by label.
   - The language list is `(sourceLanguages + TITLE_LANGUAGES + romanized + current).distinct()`:
     - `TITLE_LANGUAGES` is a private copy of the 20 codes in `Language.kt`'s `CAPTION_LANGUAGES`, with a `// shortcut:` comment that plan 002.1 replaces it with `CAPTION_LANGUAGES`;
     - `romanized` is `"$base-ro"` for each of `ja`, `ko`, `zh` present in the list;
     - `current` is the stored value when it is a tag.
   - Labels: a tag ending in `-ro` is `ext_titles_romanized` with `languageName(base)`, because `languageName("ja-ro")` would say "Japanese (Romania)". Other tags use `languageName(tag)`.
   - The global's label for `ext_titles_default` maps `""`/`APP_LANGUAGE` → the app-language label, `ORIGINAL_TEXT` → "Original", and a tag → its name.
   - `Modifier.testTag("ext-titles-language")` if `ChoiceRow` accepts a modifier; otherwise find it by text in tests.
7. **`ExtensionPage.kt`.** In the `SettingsGroup` under `ext_settings_title`, after `RateLimitRow`, add `TitlesLanguageRow(library, ext.id, m?.sources.orEmpty().flatMap { it.languages.orEmpty() }.ifEmpty { m?.languages.orEmpty() })`. Check the real field names in `extension-api/src/commonMain/kotlin/Api.kt` (`Manifest.languages`, `SourceSpec.languages`, also `Manifest.languagesOf` in `ContentFilter.kt`).
8. **`ExtensionTitlesLanguageTest` (new, `sharedUI/src/jvmTest/kotlin`).** Build the page as `ExtensionPageScrollTest` or `ExtensionOriginBadgeTest` do. Open the "Titles language" row, pick "Original" and assert the pref is `"original"`. Pick "Use default" and assert it is `""`. A manifest listing `ja` shows a "Japanese (romanized)" option.
9. **ADR 0117** `docs/adr/0117-titles-language-per-source.md`. Title `# 0117: Titles language per source`. Status: `Status: accepted, 2026-11-29. Amends [0041](<0041 file>). Issue #400.` Decision:
   - the global default plus a per-source override (`content.source.<extensionId>.titlesLanguage`, synced; empty = default);
   - the runtime gets the resolved value as `contentLanguage`;
   - romanized tags (`ja-ro`) are a choice;
   - choosing alternative titles is the extension's job (ADR 0003), so the host only passes the tag.

   Alternatives: a per-source reading-languages override (dropped: the per-work pick covers it). In 0041's Status line append ` Amended by [0117](0117-titles-language-per-source.md): a per-source override.` 0041's "Alternatives" lists "A per-extension setting"; do not edit it, since the new ADR records the change. Do not regenerate `docs/adr/README.md`.
10. Run `tyba-gradle spotlessApply`. Commit per step: `feat(extensions): titles language per source`, `feat(extensions): titles language row on the extension page`, `docs(adr): 0117 titles language per source`. The final commit message ends with `Closes #400`. In the PR body, note the tyba-extensions follow-up (MangaDex: use English or romaji alternative titles when `contentLanguage` asks for them).

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*ContentLanguageTest' --tests '*SourceTitlesLanguageTest' --tests '*PrefTest' --tests '*PrefRoutingTest'
tyba-gradle :sharedUI:jvmTest --tests '*ExtensionTitlesLanguageTest' --tests '*ExtensionPageScrollTest' --tests '*ExtensionOriginBadgeTest' --tests '*ExtensionSettingsTest' --tests '*StringResourcesTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
test -f docs/adr/0117-titles-language-per-source.md
grep -q '0117' docs/adr/0041-*.md
grep -q 'sourceTitlesLanguagePref' sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt
grep -q 'ext_titles_language' sharedUI/src/commonMain/composeResources/values-pt/strings_titles_language.xml
```
Before running, find the test that consumes `PrefRegistry` (`grep -rln 'AllPrefs' sharedLogic/src/*Test`) and replace the `'*PrefRegistry*' '*Prefs*Test'` filters with its exact class name.

## Risks
- The pref-registry check (`checkModulePrefs`) fails if the new family is missing from `CoreFamilies`.
- A runtime is opened per call (ADR 0041), so the override applies from the next call. Cached text lags until a refresh, as with the global setting.
- `ExtensionPage.kt` is not a "Settings" file for the Konsist row rule, but keep rows built from strings passed in, as the neighbouring rows do.
- Do not touch `Language.kt`, which plan 001.1 edits in the same wave. Keep the language-list copy here.
