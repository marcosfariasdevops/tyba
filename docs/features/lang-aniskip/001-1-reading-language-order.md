---
id: 001.1
title: Reading languages are an ordered list, reorderable globally and per work
wave: 001
depends_on: []
---

## Goal
Issue #389. The reading-language order becomes a real priority, both globally (Settings › Language › Reading languages) and per work (the series page's language picker). The first language is the default. The per-work picker becomes a scrollable dialog with a bounded height, in which the languages can be reordered.

## Scope
In scope:
- Global order: Settings › Language › Reading languages becomes reorderable (drag handle, up/down buttons and accessibility actions). The first entry is the default.
- Per-work order: reuse `workLanguagesPref(source, id)`. It already holds a comma-separated list of tags, and the list order is the priority. No new pref and no migration. "Use default" clears the pick, as today.
- Picker layout: checked languages on top, in their order, each with a drag grip and up/down buttons. Unchecked languages go below, sorted by name and outside the order. Checking one appends it to the end of the order. The last checked language cannot be unchecked. The list has a bounded height and scrolls (40+ languages).
- `effectiveWorkLanguages` returns the pick in the pick's order, not the work's listing order.
- Until #388 lands, translation rows of one chapter (same section and number, different `language`) follow the effective order, first language on top.
- ADR 0116, which amends 0089: the pick and the global list are ordered.

Out of scope: the "which language opens on click" rule (#388), per-source reading languages, and any change to `ContentFilter.keeps`. Do not edit `docs/adr/README.md` (plan 002.1 regenerates it). Do not edit `ContentLanguage.kt`, `Repos.kt`, `ExtensionPage.kt`, `PrefRegistry.kt`, `Setting.kt`, `SettingsScreen.kt`, `YouTubeExtrasSettings.kt` or any existing `strings_*.xml` (sibling plans own them).

## Files
- `sharedLogic/src/commonMain/kotlin/extension/ContentFilter.kt` (`effectiveWorkLanguages`)
- `sharedLogic/src/commonMain/kotlin/library/WorkLanguages.kt` (ordering helper)
- `sharedLogic/src/commonMain/kotlin/library/Series.kt` (`sectionEntries`, `cachedSectionEntries`)
- `sharedLogic/src/commonTest/kotlin/library/WorkLanguagesTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/TranslationOrderTest.kt` (new)
- `sharedUI/src/commonMain/kotlin/LanguageOrderList.kt` (new)
- `sharedUI/src/commonMain/kotlin/Language.kt` (READING section only)
- `sharedUI/src/commonMain/kotlin/WorkLanguagesAction.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_language_order.xml`, `values-pt/strings_language_order.xml`, `values-zh/strings_language_order.xml` (new)
- `sharedUI/src/jvmTest/kotlin/SeriesLanguagesTest.kt`
- `sharedUI/src/jvmTest/kotlin/ReadingLanguagesOrderTest.kt` (new)
- `docs/adr/0116-reading-languages-are-ordered.md` (new)
- `docs/adr/0089-per-work-reading-languages.md` (Status line only)

## Steps
1. **`ContentFilter.kt`, `effectiveWorkLanguages(pick, global, seriesLanguages)`.** When the pick names tags the work lists, return them in the pick's order, keeping the work's spelling: `picked.mapNotNull { p -> seriesLanguages.firstOrNull { it.equals(p, ignoreCase = true) } }.distinct()`. All other branches stay as they are. The covered branch already follows the global order. Update the KDoc ("in the pick's order"). Update `WorkLanguagesTest`: add a case where pick `"en,ja"` on a work listing `["ja","en"]` gives `["en","ja"]`. Keep the existing cases.
2. **`WorkLanguages.kt`.** Add two things:
   - `public fun List<Item>.inLanguageOrder(languages: List<String>): List<Item>`. It walks the list and, within each run of consecutive items with the same `entry?.sectionId` and `entry?.number` (non-null number), stable-sorts the run by the index of the first language in `languages` that covers the item's `language` (`languageCovers(lang, item.language)`). Items with no language, or a language not in the list, go last in their run. Everything else keeps its position. `Item` is the extension-api item; its `language` and `entry` fields exist.
   - `internal suspend fun Library.languageOrder(source: String, seriesId: String): List<String>` = `workLanguages(source, seriesId) ?: readingLanguagesFor(prefValue(ReadingLanguagesPref), java.util.Locale.getDefault().toLanguageTag())`.
3. **`Series.kt`.** `sectionEntries` returns `page.copy(items = page.items.inLanguageOrder(languageOrder(source, seriesId)))`, with the cache write and `applyPendingSafely` left as they are, so the cache keeps the source order. `cachedSectionEntries` applies the same reordering to the cached page it returns. Order within one page only; a run that spans two pages is left alone.
4. **`TranslationOrderTest` (`sharedLogic/src/commonTest/kotlin/library`).** Pure tests of `inLanguageOrder`: two chapters each with `ja`/`en`/`pt-br` rows and order `["pt","en"]` give `pt-br, en, ja` per chapter, with chapter order kept; items without an entry are untouched; an unknown language goes last.
5. **`strings_language_order.xml` (new, in values, values-pt, values-zh).** Keys:
   - `lang_order_up` = "Move %1$s up"
   - `lang_order_down` = "Move %1$s down"
   - `lang_order_hint` = "Drag or use the arrows to set the order. The first language is the default."
   - `lang_order_close` = "Close"

   Give real Portuguese and Chinese translations. Use no `\'` escapes (`StringResourcesTest`).
6. **`LanguageOrderList.kt` (new, `sharedUI/src/commonMain/kotlin`).** Add `@Composable internal fun LanguageOrderRows(all: List<String>, picked: List<String>, tagPrefix: String, onChange: (List<String>) -> Unit)`:
   - Checked rows (`picked`, in order) come from the existing `ReorderableItems(picked, onCommit = onChange)` in `Reorder.kt`. Each row is a `SettingRow(languageName(tag), leading = { LanguageFlag(tag, height = 16.dp) })` with:
     - a `Checkbox(true)` that removes the tag and is disabled when `picked.size == 1`;
     - `ReorderButtons(reorder.index > 0, reorder.index < reorder.last, { reorder.move(-1) }, { reorder.move(1) })` from `Components.kt`;
     - `DragGrip(reorder)`;
     - semantics `customActions` up/down using `lang_order_up`/`lang_order_down`, as in `LinkSuggestions.kt` around line 232;
     - `Modifier.testTag("$tagPrefix-${tag.lowercase()}")` with `role = Role.Checkbox` and `toggleableState = ToggleableState.On`.
   - Unchecked rows: `all` minus `picked` (case-insensitive), sorted by `languageName`. Each is a row with `Checkbox(false)`; clicking appends the tag (`onChange(picked + tag)`). Same test tag, with `ToggleableState.Off`.
   - Plain `Column` content; the caller provides the scroll.
7. **`Language.kt`, READING section only.** Keep `SettingRow(Setting.readingLanguages)`. Below it, add `SettingNote(stringResource(Res.string.lang_order_hint))`. Replace the `SwitchRow` loop with `LanguageOrderRows(all = (picked + CAPTION_LANGUAGES).distinct(), picked = picked, tagPrefix = "reading-language") { reading.set(it.joinToString(",")) }`. Do not touch the other sections or `CAPTION_LANGUAGES`' visibility (plan 002.1 does that). Rows must not be built from a resource title (`ArchitectureTest.noSettingsFileWritesARowFromAResourceTitle`); `languageName(...)` strings and `SettingNote` are fine.
8. **`WorkLanguagesAction.kt`.** Replace the `DropdownMenu` with a dialog that opens from the same `BarAction` (content description `series_languages`): a Material3 `AlertDialog` titled `series_languages`, with:
   - text: a `Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))` holding `LanguageOrderRows(series.languages, checked, "work-language") { save(it) }`;
   - dismiss button: `series_languages_default` ("Use default", `testTag("work-language-default")`, enabled when `pick.value.isNotBlank()`, calls `save(emptyList())` and closes);
   - confirm button: `lang_order_close`.

   Keep the `save` function (calls `library.pickWorkLanguages`, then `onChanged()`). Keep the KDoc and update it to mention the order.
9. **`SeriesLanguagesTest`.** Adapt it to the dialog. Existing tags still work: after the click on "Languages", `work-language-en` is on; clicking `work-language-pt-br` saves `"en,pt-br"`. Add a test: open the dialog, use the "Move Portuguese (Brazil) up" accessibility action (or the up button) on the `pt-br` row, and assert that `workLanguagesPref("c.ext","m")` is `"pt-br,en"`. Add a test that, with 45 fake languages, the dialog's root height is at most the window height (420 dp of list plus title and buttons) and the last language is reachable by `performScrollTo()`.
10. **`ReadingLanguagesOrderTest` (new, `sharedUI/src/jvmTest/kotlin`).** Render `LanguageSettings(lib, SettingsSection.READING)` in `TestHost` with `ReadingLanguagesPref = "en,pt"`. Move `pt` up and assert the pref is `"pt,en"`. Check `ja` and assert `"pt,en,ja"`. Unchecking the last one is disabled. Copy the setup from existing settings tests such as `AudioSettingTest.kt`.
11. **ADR 0116** `docs/adr/0116-reading-languages-are-ordered.md`. Title `# 0116: Reading languages are an ordered list`. Status line: `Status: accepted, 2026-11-29. Amends [0089](0089-per-work-reading-languages.md). Issue #389.` Sections Context / Decision / Alternatives / Consequences covering:
    - the global list and the per-work pick are ordered, and the first is the default;
    - the same prefs are used, with no migration;
    - the dialog layout (checked on top, unchecked below, bounded and scrolls);
    - `effectiveWorkLanguages` keeps the pick's order;
    - translation rows of a chapter follow the order until #388;
    - the order is sent as `readingLanguages`.

    In `0089`, append to the Status line: ` Amended by [0116](0116-reading-languages-are-ordered.md): the pick and the global list are ordered.` Merge it with the existing "Amended by [0115]" sentence in the same style. Do not regenerate `docs/adr/README.md`.
12. Run `tyba-gradle spotlessApply`. Commit per step with Conventional Commits headers: `feat(languages): ordered per-work pick`, `feat(series): translations follow the language order`, `feat(languages): reorderable reading languages and picker dialog`, `docs(adr): 0116 ordered reading languages`. The final commit message ends with `Closes #389`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*WorkLanguagesTest' --tests '*TranslationOrderTest' --tests '*ApiV28Test'
tyba-gradle :sharedUI:jvmTest --tests '*SeriesLanguagesTest' --tests '*ReadingLanguagesOrderTest' --tests '*LanguageFlagTest' --tests '*SettingsSearchTest' --tests '*StringResourcesTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
test -f docs/adr/0116-reading-languages-are-ordered.md
grep -q '0116' docs/adr/0089-per-work-reading-languages.md
grep -q 'lang_order_up' sharedUI/src/commonMain/composeResources/values-pt/strings_language_order.xml
grep -q 'lang_order_up' sharedUI/src/commonMain/composeResources/values-zh/strings_language_order.xml
! grep -q 'DropdownMenu' sharedUI/src/commonMain/kotlin/WorkLanguagesAction.kt
```

## Risks
- `ReorderableItems` is Column-based on purpose (it sits inside a parent scroll). In the dialog, put it in a `verticalScroll` Column, never a LazyColumn.
- Android Lint fails on unused resources. Every new key must be used, and the old `DropdownMenu` imports must be removed.
- `SeriesLanguagesTest` waits on network-like work started by the UI (`waitUntilAtLeastOneExists`); keep those waits and their `why:` comments.
- Reordering the per-work pick drops the work's cached sections (`pickWorkLanguages`). That is intended, since the order is sent to the source.
- Siblings own `Setting.kt`, `SettingsScreen.kt`, `PrefRegistry.kt`, `ExtensionPage.kt`, `ContentLanguage.kt` and `Repos.kt`. Do not touch them, and do not regenerate the ADR index.
