---
id: 001.2
title: Bundled language flags, LanguageFlag, chapter badge and Settings flags
wave: 001
depends_on: []
---

## Goal
Part of #194. End the commit message with `Refs #194`.

- Bundle vector flags from flag-icons (MIT), only for the countries the language map uses.
- Add a reusable `LanguageFlag` composable and a `languageName` helper.
- Show a flag on each chapter row of a comic: flag, then language name, then the group.
- Show a flag on each row of Settings › Language › Reading languages.

The series-page picker (002.1) will reuse `LanguageFlag`.

## Scope
In scope: drawables, the license notice, `LanguageFlag.kt`, the chapter row, the Settings rows and tests.

Not in scope: core changes, the picker, `SeriesScreen.kt` (002.1 owns it), and `strings_series.xml`.

## Files
- `ui/src/commonMain/composeResources/drawable/flag_<cc>.xml` (new, 24 files)
- `ui/src/commonMain/composeResources/files/licenses/flag-icons.txt` (new)
- `ui/src/commonMain/kotlin/LanguageFlag.kt` (new)
- `ui/src/commonMain/kotlin/ComicVolumes.kt`
- `ui/src/commonMain/kotlin/Media.kt` (only a `metaLeading` slot on `MediaRow`)
- `ui/src/commonMain/kotlin/SettingsScreen.kt` (only a `leading` parameter on the title-based `SwitchRow`)
- `ui/src/commonMain/kotlin/Language.kt` (the READING section)
- `ui/src/commonMain/kotlin/AboutSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_about.xml`, `values-pt/strings_about.xml`, `values-zh/strings_about.xml`
- `ui/src/jvmTest/kotlin/LanguageFlagTest.kt` (new)

## Steps
1. **Get the flags.**
   - Download flag-icons v7.2.3 into a new empty directory outside the repo, using `curl -L https://github.com/lipis/flag-icons/archive/refs/tags/v7.2.3.tar.gz`.
   - Take `flags/4x3/<cc>.svg` for: `us br pt es mx cn hk tw jp kr fr de it ru sa in id nl pl se th tr ua vn`. That is 24 countries, the ones in the grill's Q5 map.
   - Convert each to an Android vector drawable: run `npx --yes svgo --multipass <cc>.svg -o <tmp>.svg`, then `npx --yes svg2vectordrawable -i <tmp>.svg -o ui/src/commonMain/composeResources/drawable/flag_<cc>.xml`.
   - Use vector XML, not SVG, because Compose Multiplatform reads SVG resources everywhere except Android.
   - Copy the package's `LICENSE` (MIT, with its copyright line) to `ui/src/commonMain/composeResources/files/licenses/flag-icons.txt`. Note: `files/about` is gitignored and rebuilt, so the notice must not go there.
2. **`LanguageFlag.kt`**:
   ```kotlin
   /** The country whose flag stands for [tag] (ADR 0089): a table for tags whose region is not a country, then the tag's own 2-letter region, then the language's usual country; null when unknown. */
   internal fun flagCountry(tag: String): String?
   /** [tag]'s name in the app's language, with its region or script ("Portuguese (Brazil)"); the tag itself when Java does not know it. */
   internal fun languageName(tag: String): String
   /** [tag]'s flag, 4:3 with rounded corners, [height] tall; a generic language icon for an unknown tag. Decorative: the name is shown beside it. */
   @Composable internal fun LanguageFlag(tag: String?, modifier: Modifier = Modifier, height: Dp = 12.dp)
   ```
   - Normalize first: replace `_` with `-` and lowercase.
   - Full-tag table, checked first: `pt-pt→PT, es-419→MX, es-la→MX, zh-hans→CN, zh-cn→CN, zh-hant→TW, zh-tw→TW, zh-hk→HK`.
   - Then a 2-letter alphabetic region (`Locale.forLanguageTag(t).country`). Use it only if it is bundled; otherwise fall back to the language's country.
   - Language table: `en→US, pt→BR, es→ES, zh→CN, ja→JP, ko→KR, fr→FR, de→DE, it→IT, ru→RU, ar→SA, hi→IN, id→ID, nl→NL, pl→PL, sv→SE, th→TH, tr→TR, uk→UA, vi→VN`.
   - `languageName`: map `es-la` to `es-419` before calling `Locale.forLanguageTag(..).getDisplayName(Locale.getDefault())`, so it doesn't read as Laos. Capitalize the first letter, as `displayLanguage` in `player/Pickers.kt` does.
   - Map each country to its `Res.drawable.flag_xx` (package `io.gitlab.marcosfariasdev.tyba.ui.resources`).
   - Draw the flag with `Image(painterResource(..), null, Modifier.height(height).aspectRatio(4f / 3f).clip(RoundedCornerShape(2.dp)))`.
   - Unknown tag: `Icon(Icons.Default.Translate, null, Modifier.size(height))`.
   - Test tags: `language-flag-<CC>` on a flag, `language-flag-none` on the icon.
3. **`Media.kt` `MediaRow`**: add a parameter `metaLeading: (@Composable () -> Unit)? = null` just after `meta`. Where the meta `Text` is drawn (both branches, around lines 808 and 826), when `metaLeading != null`, wrap it in `Row(verticalAlignment = CenterVertically, horizontalArrangement = spacedBy(Spacing.xs))` with `metaLeading()` before the text. Nothing else changes.
4. **`ComicVolumes.kt`**:
   - `volumeChapters` already has `listed[play.itemId]`. Pass its `language` to `ChapterRow` as a new parameter `language: String?`.
   - In `ChapterRow`, build meta as `listOfNotNull(language?.let(::languageName), group, pageProgress(seen), publishedAtMillis?.let { relativeTime(it) })`. The flag then sits right before the language name and group, and screen readers get the name through the meta text.
   - Pass `metaLeading = language?.let { { LanguageFlag(it) } }`.
5. **`SettingsScreen.kt`**: give `SwitchRow(title: String, hint, checked, enabled, onChange)` a `leading: (@Composable () -> Unit)? = null` parameter after `enabled`, passed to `RowTile` in place of the `null` leading. Existing callers are unchanged.
6. **`Language.kt` READING section**: `SwitchRow(languageName(code), checked = on, enabled = ..., leading = { LanguageFlag(code, height = 16.dp) }) { ... }`. Use `languageName` instead of `displayLanguage` so the name and flag agree. The codes are primary tags, so the names stay the same.
7. **`AboutSettings.kt`**:
   - after the native projects, add `SectionHeader(stringResource(Res.string.about_assets))`, then one `SettingRow("flag-icons", "MIT", onClick = { uri.openUri("https://github.com/lipis/flag-icons") })`;
   - add `about_assets` to `strings_about.xml`: en "Bundled artwork", pt "Arte incluída", zh "内置图像".
8. **Tests: `LanguageFlagTest.kt`**:
   - `flagCountry` cases:
     - `en→US, pt→BR, pt-PT→PT, pt-br→BR, es-419→MX, es-LA→MX, zh-Hant→TW, zh-HK→HK, zh→CN, ja→JP`;
     - `en-GB→US` (region not bundled);
     - `xx→null`.
   - A `runDesktopComposeUiTest` that draws `LanguageFlag` for one tag of each of the 24 countries and asserts each `language-flag-<CC>`. This fails if a drawable doesn't parse.
   - A chapter row: copy `ComicVolumesTest`'s setup, add `language: "pt-BR", group: "Scans BR"` to one chapter, and assert `language-flag-BR` and `hasText("Scans BR", substring = true)`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*LanguageFlagTest*' --tests '*ComicVolumesTest*' --tests '*SettingsSearch*'
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test "$(ls ui/src/commonMain/composeResources/drawable/flag_*.xml | wc -l)" -eq 24
test -f ui/src/commonMain/composeResources/files/licenses/flag-icons.txt
grep -q 'fun LanguageFlag' ui/src/commonMain/kotlin/LanguageFlag.kt
grep -q 'about_assets' ui/src/commonMain/composeResources/values-pt/strings_about.xml
grep -q 'about_assets' ui/src/commonMain/composeResources/values-zh/strings_about.xml
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- Flags with emblems (BR, MX, PT, ES, SA, IN) may convert badly, because `<use>`, patterns and some gradients get dropped. Run svgo first. If a flag still breaks, simplify its SVG by hand, keeping colours and layout. Look at them with the verify-tyba skill or a compose screenshot.
- `Locale` display names depend on the JVM locale. Tests should match the group text or test tags, never a language name.
- Android vector XML size: keep the converter's `viewportWidth`/`Height` (640×480) and set `android:width`/`height` to 16dp×12dp.
