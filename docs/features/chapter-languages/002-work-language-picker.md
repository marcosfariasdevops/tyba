---
id: 002.1
title: Language picker on the series page
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Last part of #194. End the commit message with `Closes #194`.

When a work lists 2 or more languages (`Series.languages`), the series page's top bar shows a language button. It opens a menu with:
- one checkbox per language, each with its flag (`LanguageFlag`) and name (`languageName`);
- then "Use default".

A tick or untick saves the work's pick through `library.pickWorkLanguages` (from 001.1) and reloads the page, so the chapters come back in the picked languages. The boxes start at `effectiveWorkLanguages(pick, global, series.languages)`.

## Scope
In scope: the bar action composable, its place in `SeriesScreen.kt`, strings in three locales, and a compose test.

Not in scope: core changes (001.1 made them) and flags (001.2).

## Files
- `ui/src/commonMain/kotlin/WorkLanguagesAction.kt` (new)
- `ui/src/commonMain/kotlin/SeriesScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_series.xml`, `values-pt/strings_series.xml`, `values-zh/strings_series.xml`
- `ui/src/jvmTest/kotlin/SeriesLanguagesTest.kt` (new)

## Steps
1. **`WorkLanguagesAction.kt`**:
   ```kotlin
   /** The series page's language button (ADR 0089): a checkbox per language the work lists, saved for this work only; "Use default" clears the pick. [onChanged] reloads the entries. */
   @Composable internal fun WorkLanguagesAction(library: Library, source: String, series: Series, onChanged: () -> Unit)
   ```
   - Pick state: `val pick = rememberPref(library, workLanguagesPref(source, series.id))`.
   - Global list: `readingLanguagesFor(rememberPref(library, ReadingLanguagesPref).value, java.util.Locale.getDefault().toLanguageTag())`.
   - Checked tags: `effectiveWorkLanguages(pick.value, global, series.languages)`.
   - Use `Box { BarAction(Icons.Default.Translate, stringResource(Res.string.series_languages), { open = true }); DropdownMenu(open, { open = false }) { ... } }`, the same pattern as `OverflowAction` in `Components.kt`.
   - One `DropdownMenuItem` per tag in `series.languages` order:
     - `leadingIcon = { Checkbox(checked, null) }`;
     - text is a `Row` with `LanguageFlag(tag, height = 16.dp)` and `Text(languageName(tag))`;
     - test tag `work-language-<tag lowercase>`.
   - Tapping an item toggles it and keeps the menu open. The last ticked box can't be unticked; disable it, as Settings does.
   - The new list keeps `series.languages` order. Launch `library.pickWorkLanguages(source, series.id, next)` in `rememberCoroutineScope()`, then call `onChanged()`.
   - After a `HorizontalDivider`, add `DropdownMenuItem(Text(stringResource(Res.string.series_languages_default)))`:
     - enabled only while `pick.value` is not blank;
     - test tag `work-language-default`;
     - calls `pickWorkLanguages(source, series.id, emptyList())`, then `onChanged()`, then closes the menu.
2. **`SeriesScreen.kt`**: in the `AppBar` actions block, first line, add `series?.takeIf { it.languages.size >= 2 }?.let { s -> WorkLanguagesAction(library, route.source, s) { refreshing = true; reload++ } }`. Pulling to refresh does the same `refreshing = true; reload++`.
3. **Strings** in `strings_series.xml`:

   | key | en | pt | zh |
   |---|---|---|---|
   | `series_languages` | Languages | Idiomas | 语言 |
   | `series_languages_default` | Use default | Usar padrão | 使用默认设置 |
4. **`SeriesLanguagesTest.kt`**:
   - Setup: copy `ComicVolumesTest`'s setup (`testLibrary`, `installUnsigned` with an inline bundle). The series returns `languages: ["ja", "en", "pt-br"]`, and `section` returns one chapter per language, each with a distinct title.
   - Before rendering, set `ReadingLanguagesPref` to `"en"` (`runBlocking { lib.set(ReadingLanguagesPref, "en") }`).
   - Render the page as `ComicVolumesTest` does.
   - Checks:
     - only the en chapter is listed;
     - click the button found by `hasContentDescription("Languages")`;
     - `work-language-en` is checked;
     - click `work-language-pt-br`;
     - `prefValue(workLanguagesPref(src, "m"))` is `"en,pt-br"`, and the pt-br chapter appears;
     - click `work-language-default`: the pref is `""`.
   - Second test: a series with `languages: ["ja"]` has no button.
5. **Manual check (optional)**: with the verify-tyba skill, capture the series page with the menu open as evidence for the PR.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*SeriesLanguagesTest*' --tests '*ComicVolumesTest*' --tests '*LanguageFlagTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
grep -q 'WorkLanguagesAction' ui/src/commonMain/kotlin/SeriesScreen.kt
grep -q 'series_languages_default' ui/src/commonMain/composeResources/values-pt/strings_series.xml
grep -q 'series_languages_default' ui/src/commonMain/composeResources/values-zh/strings_series.xml
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- Each toggle reloads, so quick toggles queue several fetches. `rememberSeriesBody` already fetches once per section and reload, so the last reload wins.
- The cached first page shows briefly before the fetch replaces it. `pickWorkLanguages` drops the cached sections, so after a pick the page goes to the loading skeleton instead of showing the old language.
- The comic volume panes and the media-link series tab use the same `SeriesBody`. Only the series page gets the button (grill Q3).
