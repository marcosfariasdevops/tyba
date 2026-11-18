---
id: 002.2
title: Theme controls in Settings > Appearance
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Grill decision 2, UI side: Settings > Appearance gets a Theme section, above Layout, with the palette (Dynamic, Tyba) and the mode (Follow system, Light, Dark), plus a note when high contrast is on that it overrides them.

## Scope
In: `SettingsSection.THEME`, the rows in `AppearanceSettings.kt`, new strings in the three locales, the Appearance hint update, tests.
Not in: applying the theme (002.1 wires `App.kt` and the OS sources), the schemes (001.2), the Accessibility switch itself (stays in Accessibility).

## Files
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/kotlin/AppearanceSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_appearance.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_appearance.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_appearance.xml`
- `ui/src/jvmTest/kotlin/AppearanceSettingsTest.kt`

## Steps
Context (merged before this wave): 001.1 added `SettingsCategory.APPEARANCE`, `SettingsSection.LAYOUT`, `AppearanceSettings(library, shown)` and `strings_appearance.xml`; 001.2 added `core/.../library/Appearance.kt` (`ThemePalette` DYNAMIC/TYBA, `ThemeMode` SYSTEM/LIGHT/DARK, `Library.themePalette()`, `setThemePalette`, `Library.themeMode()`, `setThemeMode`). Read `AGENTS.md`, `docs/features/appearance/grill.md`, those files, `SettingsScreen.kt` (`Section`, `ChoiceRow`, `SettingNote`), `AccessibilityDialog.kt` (`AccessibilitySettings`: how a row collects a flow and writes), `core/.../library/Accessibility.kt` (`highContrast()`), `ui/src/jvmTest/kotlin/AppearanceSettingsTest.kt`. UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Git: `mst start feat/appearance-002.2 --wt`, commit per step.

1. Strings, add to each `strings_appearance.xml` and change `settings_appearance_hint`:
   | key | values | values-pt | values-zh |
   |---|---|---|---|
   | `settings_appearance_hint` (changed) | Theme, layout of each screen | Tema, layout de cada tela | 主题、各页面的布局 |
   | `appearance_theme` | Theme | Tema | 主题 |
   | `appearance_palette` | Colours | Cores | 颜色 |
   | `appearance_palette_hint` | Dynamic uses the system's colours on Android 12+ and Linux, or Tyba's where there are none | Dinâmico usa as cores do sistema no Android 12+ e no Linux, ou as do Tyba onde não houver | 动态：在 Android 12+ 和 Linux 上使用系统颜色，没有时使用 Tyba 颜色 |
   | `appearance_palette_dynamic` | Dynamic | Dinâmico | 动态 |
   | `appearance_palette_tyba` | Tyba | Tyba | Tyba |
   | `appearance_mode` | Mode | Modo | 模式 |
   | `appearance_mode_system` | Follow system | Seguir o sistema | 跟随系统 |
   | `appearance_mode_light` | Light | Claro | 浅色 |
   | `appearance_mode_dark` | Dark | Escuro | 深色 |
   | `appearance_high_contrast_on` | High contrast is on in Accessibility; it replaces these colours | O alto contraste está ativado em Acessibilidade; ele substitui estas cores | 已在“无障碍”中开启高对比度，它会替代这些颜色 |
   Check the pt file's existing spelling of "Acessibilidade" and the zh word for accessibility (`a11y_title`) and match them.
2. `SettingsScreen.kt`: `SettingsSection.THEME(SettingsCategory.APPEARANCE, Res.string.appearance_theme)` placed directly before `LAYOUT` (the enum order is the display order; `QUALITY` stays first).
3. `AppearanceSettings.kt`: in `AppearanceSettings`, before the Layout section, `Section(SettingsSection.THEME, shown) { ... }`:
   - `val palette by remember { library.themePalette() }.collectAsState(ThemePalette.DYNAMIC)`, same for `themeMode()` (`ThemeMode.SYSTEM`) and `highContrast()` (`false`).
   - when high contrast is on, `SettingNote(stringResource(Res.string.appearance_high_contrast_on))` first; the two rows stay enabled (the choice applies again when high contrast goes off).
   - `ChoiceRow(appearance_palette, appearance_palette_hint, listOf(DYNAMIC to dynamic, TYBA to tyba), palette) { scope.launch { library.setThemePalette(it) } }` with `Modifier`-less call (ChoiceRow has none); wrap each row in `Box(Modifier.testTag("theme-palette"))` / `"theme-mode"` for the tests.
   - `ChoiceRow(appearance_mode, null, listOf(SYSTEM, LIGHT, DARK) labelled, mode) { scope.launch { library.setThemeMode(it) } }`.
4. `AppearanceSettingsTest.kt`: change the sections assertion to `listOf(SettingsSection.THEME, SettingsSection.LAYOUT)`. New tests rendering `SettingsScreen(library, SettingsSection.THEME, {}, null)` with `testShell(wide = true)`:
   - the palette row shows the Dynamic label and the mode row the Follow system label by default;
   - click the palette row (`onNodeWithTag("theme-palette")`, click its `SettingRow`, which opens the `DropdownMenu`), click the Tyba item (`onNodeWithText(<appearance_palette_tyba>)` in the popup; if the selected label also matches, use `onAllNodesWithText(...).onLast()`), then `waitUntil { runBlocking { library.themePalette().first() } == ThemePalette.TYBA }`;
   - same for mode → Light gives `ThemeMode.LIGHT`;
   - with `library.setHighContrast(true)` seeded before `setContent`, the `appearance_high_contrast_on` text exists; without it, it does not.
   Get strings with `runBlocking { getString(Res.string.x) }`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*AppearanceSettingsTest*' --tests '*ScreensSemanticsTest*' --tests '*AccessibilityDialogTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'THEME(SettingsCategory.APPEARANCE' ui/src/commonMain/kotlin/SettingsScreen.kt
grep -q 'setThemeMode' ui/src/commonMain/kotlin/AppearanceSettings.kt
for l in values values-pt values-zh; do grep -q 'appearance_mode_system' ui/src/commonMain/composeResources/$l/strings_appearance.xml || exit 1; done
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/AppearanceSettings.kt
```

## Risks
- In this wave the rows store values that only take effect once 002.1 is merged; the tests check storage, not colours.
- The wide Settings rail lists a category's sections only when it has more than one: Appearance now shows Theme and Layout under it, which is intended.
- Do not edit `App.kt`, `Theme.kt`, `UiShots.kt` or any `SystemTheme*.kt` (002.1 owns them in this wave).
