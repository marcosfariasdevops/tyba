---
id: 002.3
title: Accessibility button, quick dialog and Settings section
wave: 002
depends_on: [001.1]
---

## Goal
Grill decision 5: a universal-accessibility icon in the desktop header (next to Settings) and in the top bar of Android/top-level screens opens a centred dialog, styled like the layout dialog, with the high-contrast switch and the animations choice (System / On / Off). The same options live in a new Settings category "Accessibility". Storage is 001.1's synced settings (grill 6).

## Scope
In: `AccessibilityDialog.kt` (button, dialog, shared controls, Settings content), `Shell.accessibilityOpen`, the button in `AppBar` and the desktop `HeaderRow`, the dialog host in `App.kt`, the Settings category/section, `strings_accessibility.xml` in all three locales, a ui test.
Not in: the high-contrast scheme (002.2), per-component motion (003.1), a text-size option (grill 5: not now).

## Files
- `ui/src/commonMain/kotlin/AccessibilityDialog.kt` (new)
- `ui/src/commonMain/kotlin/Components.kt`
- `ui/src/commonMain/kotlin/DesktopShell.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_accessibility.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_accessibility.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_accessibility.xml` (new)
- `ui/src/jvmTest/kotlin/AccessibilityDialogTest.kt` (new)

## Steps
Context (merged before this wave): 001.1 added core `Library.highContrast()`, `setHighContrast(on)`, `Library.animations()`, `setAnimations(a)`, `enum class Animations { SYSTEM, ON, OFF }` (`core/.../library/Accessibility.kt`) and `ui/src/jvmTest/kotlin/TestHost.kt` (`testLibrary()`, `TestHost`, `testShell`). Read `AGENTS.md`, `docs/features/accessibility/grill.md`, `ui/src/commonMain/kotlin/Media.kt` (`LayoutAction`, `LayoutPanel`, `ModeToggle`: the dialog style to copy; read only), `Components.kt` (`Shell`, `AppBar`, `IconAction`), `DesktopShell.kt` (`HeaderRow`), `App.kt` (where `Shell` is built and `CompositionLocalProvider` sits), `SettingsScreen.kt` (`SettingsCategory`, `SettingsSection`, `Section`, `CategoryContent`, `SwitchRow`, `ChoiceRow`), `PlaybackSettings.kt` (a section's shape), `ui/src/commonMain/composeResources/values/strings_playback_settings.xml` (string file format). UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. Strings, `strings_accessibility.xml` (en / pt / zh):
   - `a11y_title`: Accessibility / Acessibilidade / 无障碍
   - `a11y_open`: Accessibility options / Opções de acessibilidade / 无障碍选项
   - `a11y_settings_hint`: High contrast and animations / Alto contraste e animações / 高对比度和动画
   - `a11y_high_contrast`: High contrast / Alto contraste / 高对比度
   - `a11y_high_contrast_hint`: Black background, white text and visible outlines / Fundo preto, texto branco e contornos visíveis / 黑色背景、白色文字和清晰的轮廓
   - `a11y_animations`: Animations / Animações / 动画
   - `a11y_animations_hint`: Follow system turns them off when your system's animations are off / “Seguir o sistema” desliga as animações quando o sistema as desliga / 选择“跟随系统”时，系统关闭动画后应用也会关闭
   - `a11y_animations_system`: Follow system / Seguir o sistema / 跟随系统
   - `a11y_animations_on`: On / Ativadas / 开启
   - `a11y_animations_off`: Off / Desativadas / 关闭
2. `Components.kt`: `Shell` gets `var accessibilityOpen by mutableStateOf(false)` (beside `pendingSearch`). `AppBar`: on a top-level screen (`onBack == null`) outside the desktop header branch, put `AccessibilityAction()` after `actions()` and before the Settings icon; the Settings icon rule is unchanged. So: phone and Android tablet top-level bars, and the desktop rail layout's bars, show it; sub-screens do not.
3. `AccessibilityDialog.kt`:
   - `@Composable internal fun AccessibilityAction() = IconAction(Icons.Default.AccessibilityNew, stringResource(Res.string.a11y_open), { LocalShell.current.accessibilityOpen = true })` (read the shell outside the lambda).
   - `@Composable internal fun AccessibilityDialog(library: Library, onDismiss: () -> Unit)`: `BasicAlertDialog(onDismiss)` → `Surface(shape = extraLarge, color = surfaceContainerHigh, tonalElevation = 6.dp)` → `Column(Modifier.width(Sizes.layoutDialog).padding(Spacing.xl))`: title `a11y_title` (`headlineSmall`, `Modifier.semantics { heading() }`), `AccessibilityControls(library)`, then a right-aligned `TextButton` `common_done`. Same structure as `LayoutAction`'s dialog.
   - `@Composable private fun AccessibilityControls(library: Library)`: a high-contrast row like `LayoutPanel`'s Auto row (`toggleable(role = Role.Switch)`, title + hint, `Switch(checked, null)`); then the `a11y_animations` label (`titleSmall`, `padding(top = Spacing.xl)`) and a connected row of three `ToggleButton`s (System / On / Off) using `ButtonGroupDefaults.connectedLeadingButtonShapes` / `connectedMiddleButtonShapes` / `connectedTrailingButtonShapes`, each `semantics { role = Role.RadioButton }`, text only; below, the hint (`bodySmall`, `onSurfaceVariant`). Values from `library.highContrast()` / `library.animations()` via `collectAsState`; writes via `rememberCoroutineScope().launch`.
   - `@Composable internal fun AccessibilitySettings(library: Library, shown: SettingsSection?) = Section(SettingsSection.ACCESSIBILITY, shown) { SwitchRow(a11y_high_contrast, a11y_high_contrast_hint, ...); ChoiceRow(a11y_animations, a11y_animations_hint, listOf(SYSTEM to ..., ON to ..., OFF to ...), current) { ... } }`.
4. `SettingsScreen.kt`: `SettingsCategory.ACCESSIBILITY(Icons.Default.AccessibilityNew, Res.string.a11y_title, Res.string.a11y_settings_hint)` between `LANGUAGE` and `ABOUT`; `SettingsSection.ACCESSIBILITY(SettingsCategory.ACCESSIBILITY, Res.string.a11y_title)` between `LANGUAGE` and `ABOUT`; `CategoryContent` routes it to `AccessibilitySettings(library, shown)`.
5. `DesktopShell.kt` `HeaderRow`: `AccessibilityAction()` just before the Settings `IconAction` (same `tint = c.onSurfaceVariant`; give `AccessibilityAction` an optional `tint` parameter defaulting to `LocalContentColor.current`).
6. `App.kt`: inside the `CompositionLocalProvider(... LocalShell provides shell ...)` block, after the nav layouts, `if (shell.accessibilityOpen) AccessibilityDialog(library) { shell.accessibilityOpen = false }`.
7. `AccessibilityDialogTest.kt` (`runComposeUiTest`, `TestHost`; strings via `runBlocking { getString(Res.string.x) }`):
   - Dialog: clicking the high-contrast row sets `library.highContrast().first()` to true (poll with `waitUntil { runBlocking { ... } }`); clicking "Off" sets `animations()` to `OFF`, "Follow system" back to `SYSTEM`; the "Off" node has `Role.RadioButton` and is selected after the click; the title has the heading property (`SemanticsProperties.Heading`).
   - `AppBar("x")` inside `TestHost(shell = testShell(rail = false))` shows a node with content description `a11y_open`; `AppBar("x", onBack = {})` does not; clicking it sets `shell.accessibilityOpen`.
   - `AccessibilitySettings(library, null)` shows the switch and the choice row.
   - `SettingsCategory.ACCESSIBILITY.sections == listOf(SettingsSection.ACCESSIBILITY)`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*AccessibilityDialogTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
for d in values values-pt values-zh; do grep -q 'name="a11y_animations_system"' ui/src/commonMain/composeResources/$d/strings_accessibility.xml || exit 1; done
grep -q 'AccessibilityAction()' ui/src/commonMain/kotlin/DesktopShell.kt
grep -q 'AccessibilityAction()' ui/src/commonMain/kotlin/Components.kt
grep -q 'ACCESSIBILITY' ui/src/commonMain/kotlin/SettingsScreen.kt
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/AccessibilityDialog.kt
```

## Risks
- `Icons.Default.AccessibilityNew` comes from `material-icons-extended` (already a dependency); if the name is missing in 1.7.3, use `Icons.Default.Accessibility`.
- High contrast switches the whole scheme live; the dialog itself re-themes while open, which is expected.
- The test changes settings through the UI; the flows come from Room's in-memory DB, so wait with `waitUntil`, not `waitForIdle` alone.
- Do not edit `Media.kt`, `Theme.kt`, `PlaylistsSection.kt`, `SubscriptionsScreen.kt` or `GroupsScreen.kt` (002.1 and 002.2 own them in this wave).
