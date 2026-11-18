---
id: 001.1
title: Settings > Appearance with every screen's layout
wave: 001
depends_on: []
---

## Goal
Grill decision 1: a new Settings category, Appearance, whose Layout section lists every `LayoutScreen` with its grid/list choice and its column count (Auto or a fixed number). It edits the same stored setting as the bar's layout button, which stays.

## Scope
In: `SettingsCategory.APPEARANCE`, `SettingsSection.LAYOUT`, a new `AppearanceSettings.kt` with one row per `LayoutScreen`, new strings in the three locales, a ui test.
Not in: theme controls (002.2 adds a Theme section to this category), any change to `LayoutAction`/`LayoutPanel` behaviour or to `core/.../FeedDensity.kt`, the theme itself (`Theme.kt`, owned by 001.2 in this wave), `App.kt`.

## Files
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/kotlin/AppearanceSettings.kt` (new)
- `ui/src/commonMain/kotlin/Media.kt` (only `columnCount` becomes `internal`)
- `ui/src/commonMain/composeResources/values/strings_appearance.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_appearance.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_appearance.xml` (new)
- `ui/src/jvmTest/kotlin/AppearanceSettingsTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/appearance/grill.md`, `core/src/commonMain/kotlin/library/FeedDensity.kt` (`FeedDensity`, `LayoutScreen`, `FEED_MAX_GRID` = 8, `FEED_MAX_LIST` = 4, `Library.density(screen)` which already resolves CHANNEL/REMOTE_PLAYLIST's fallback to BROWSE, `Library.setDensity`), `ui/src/commonMain/kotlin/Media.kt` (`LayoutAction`, `LayoutPanel`, `columnCount`), `SettingsScreen.kt` (`SettingsCategory`, `SettingsSection`, `Section`, `CategoryContent`, `SettingRow`, `ChoiceRow`), `Language.kt` and `AccessibilityDialog.kt` (`AccessibilitySettings`) as examples of a category's settings composable, `ui/src/jvmTest/kotlin/TestHost.kt`. UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Git: `mst start feat/appearance-001.1 --wt`, commit per step.

1. Strings, `strings_appearance.xml` in each locale (same keys, `<resources>` root like `strings_language.xml`):
   | key | values | values-pt | values-zh |
   |---|---|---|---|
   | `appearance_title` | Appearance | Aparência | 外观 |
   | `settings_appearance_hint` | Layout of each screen | Layout de cada tela | 各页面的布局 |
   | `appearance_layout` | Layout | Layout | 布局 |
   | `appearance_layout_hint` | The layout button on each screen changes the same setting | O botão de layout de cada tela altera esta mesma configuração | 各页面上的布局按钮修改的是同一设置 |
   | `appearance_screen_feed` | Feed | Feed | 动态 |
   | `appearance_screen_history` | History | Histórico | 历史记录 |
   | `appearance_screen_downloads` | Downloads | Downloads | 下载 |
   | `appearance_screen_browse` | Browse | Explorar | 浏览 |
   | `appearance_screen_channel` | Channel pages | Páginas de canal | 频道页面 |
   | `appearance_screen_remote_playlist` | Online playlists | Playlists online | 在线播放列表 |
   | `appearance_screen_playlists` | Your playlists | Suas playlists | 你的播放列表 |
   | `appearance_screen_playlist` | Playlist contents | Conteúdo da playlist | 播放列表内容 |
   | `appearance_screen_subscriptions` | Subscriptions | Inscrições | 订阅 |
   | `appearance_screen_groups` | Groups | Grupos | 分组 |
   Before writing pt/zh, check the existing words for these screens in `values-pt/strings.xml`, `values-zh/strings.xml` and `strings_*` (e.g. `nav_feed`, `nav_browse`, `history_title`, `groups_title`) and reuse them when they differ from the table. Reuse existing `layout_grid`, `layout_list`, `layout_auto`, `layout_one`, `layout_columns` for the choices; add no duplicates of them.
2. `SettingsScreen.kt`: `SettingsCategory.APPEARANCE(Icons.Default.Palette, Res.string.appearance_title, Res.string.settings_appearance_hint)` placed right after `PLAYBACK`. `SettingsSection.LAYOUT(SettingsCategory.APPEARANCE, Res.string.appearance_layout)` placed right after `HISTORY` (keep `QUALITY` first: the wide layout opens `SettingsSection.entries.first()`). `CategoryContent`: `SettingsCategory.APPEARANCE -> AppearanceSettings(library, shown)`. Import `androidx.compose.material.icons.filled.Palette`.
3. `Media.kt`: change `private fun columnCount` to `internal fun columnCount`. Nothing else in this file.
4. `AppearanceSettings.kt`:
   - `internal val LayoutScreen.label: StringResource get() = when (this) { ... }` mapping every entry to its `appearance_screen_*` string (an exhaustive `when`, no `else`, so a new screen fails to compile until it has a label).
   - `@Composable internal fun AppearanceSettings(library: Library, shown: SettingsSection?)` = `Section(SettingsSection.LAYOUT, shown) { SettingNote(stringResource(Res.string.appearance_layout_hint)); LayoutScreen.entries.forEach { LayoutRow(library, it) } }`.
   - `private fun LayoutRow(library, screen)`: `val d by remember(screen) { library.density(screen) }.collectAsState(screen.default)`; `SettingRow(stringResource(screen.label), modifier = Modifier.testTag("layout-row-${screen.name}"))` with `trailing` = two inline pickers side by side (`Row`, `Arrangement.spacedBy(Spacing.sm)`):
     - mode picker, tag `layout-mode-${screen.name}`: options Grid (`false`) / List (`true`), shows `layout_grid`/`layout_list`; picking a different mode stores `FeedDensity(list = picked, columns = null)` (same rule as the bar: a count means something else in the other mode, so switching starts from Auto); picking the current mode does nothing.
     - columns picker, tag `layout-columns-${screen.name}`: options `null` (`layout_auto`) then `1..(if (d.list) FEED_MAX_LIST else FEED_MAX_GRID)` (`columnCount(n)`); stores `d.copy(columns = picked)`.
     - Writes go through `rememberCoroutineScope().launch { library.setDensity(screen, ...) }`.
     - `// why:` comment on the range: no window-width cap here (grill assumption); `columnsFor` already clamps a stored count that does not fit.
   - The inline picker is a private composable `InlinePicker<T>(tag, options: List<Pair<T, String>>, selected: T, onPick)`: a clickable `Row` (`clip(MaterialTheme.shapes.small)`, `clickable(role = Role.DropdownList)`, `testTag(tag)`) showing the selected label (`labelLarge`, `primary`) and `Icons.Default.ArrowDropDown` (`onSurfaceVariant`), anchoring a `DropdownMenu` whose items mirror `ChoiceRow`'s (check icon on the selected one, `semantics { selected = ... }`) and carry `Modifier.testTag("$tag-$value")` (value `null` → `auto`, numbers as digits, booleans `grid`/`list`: pass a `key: (T) -> String` parameter).
5. `AppearanceSettingsTest.kt` (`runComposeUiTest`, `TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, SettingsSection.LAYOUT, {}, null) }`):
   - `SettingsCategory.APPEARANCE.sections == listOf(SettingsSection.LAYOUT)`.
   - every `LayoutScreen` has its `layout-row-<NAME>` node (`assertExists`).
   - click `layout-mode-PLAYLISTS` (call `performScrollTo()` before each click; the page scrolls), then `layout-mode-PLAYLISTS-list`; `waitUntil { runBlocking { library.density(LayoutScreen.PLAYLISTS).first() } == FeedDensity.LIST }`.
   - click `layout-columns-FEED`, then `layout-columns-FEED-3`; the stored density becomes `FeedDensity(list = false, columns = 3)`; then `-auto` gives `FeedDensity.AUTO`.
   - with `library.setDensity(LayoutScreen.BROWSE, FeedDensity.LIST)` seeded before `setContent`, `layout-mode-CHANNEL` shows the List label (`onNode(hasTestTag("layout-mode-CHANNEL") and hasText(<layout_list>, substring = false), useUnmergedTree = true)` or check its text child), proving the fallback shows.
   - Get string values with `runBlocking { getString(Res.string.layout_list) }`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*AppearanceSettingsTest*' --tests '*ScreensSemanticsTest*' --tests '*AccessibilityDialogTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'APPEARANCE' ui/src/commonMain/kotlin/SettingsScreen.kt
grep -q 'LayoutScreen.entries' ui/src/commonMain/kotlin/AppearanceSettings.kt
for l in values values-pt values-zh; do grep -q 'appearance_screen_remote_playlist' ui/src/commonMain/composeResources/$l/strings_appearance.xml || exit 1; done
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/AppearanceSettings.kt
```

## Risks
- On a 360dp phone the title plus two pickers is tight: let the title wrap (no `maxLines`), keep the pickers' labels short (they are one word or "N columns").
- The bar dialog and this page edit one key; both read it through `library.density`, so a change in one shows in the other without extra wiring.
- Do not edit `Theme.kt`, `App.kt`, `HighContrastTest.kt`, `strings_accessibility.xml`, `gradle/libs.versions.toml`, `ui/build.gradle.kts` or anything under `ui/src/jvmMain` (001.2 and 001.3 own them in this wave).
