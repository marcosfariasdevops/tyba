---
id: 002.1
title: System colours on Android and Linux, wired into the app theme
wave: 002
depends_on: [001.2, 001.3]
---

## Goal
Grill decision 2, platform side: the app's colours follow the stored palette and mode. Android 12+ (API 31) uses `dynamic{Light,Dark}ColorScheme` and the system dark setting; Linux uses the portal's accent (as a seed) and `color-scheme`; anything missing falls back to Tyba. High contrast still overrides all of it.

## Scope
In: an `expect` `systemTheme()` with Android and JVM `actual`s, `App.kt` passing `themeColors(...)` to `TybaTheme`, Android status/navigation bar icon colours following the scheme's darkness, deterministic screenshots, a test of the JVM mapping.
Not in: the Settings controls (002.2), the schemes and settings (001.2, merged), the portal reader (001.3, merged), `SettingsScreen.kt`, `AppearanceSettings.kt`, the Android window's pre-Compose launch background (stays the dark platform theme).

## Files
- `ui/src/commonMain/kotlin/SystemTheme.kt` (new)
- `ui/src/androidMain/kotlin/SystemTheme.android.kt` (new)
- `ui/src/jvmMain/kotlin/SystemTheme.jvm.kt` (new)
- `ui/src/commonMain/kotlin/App.kt`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`
- `ui/src/jvmTest/kotlin/SystemThemeTest.kt` (new)

## Steps
Context (merged before this wave): 001.2 added `core/.../library/Appearance.kt` (`ThemePalette` DYNAMIC/TYBA, `ThemeMode` SYSTEM/LIGHT/DARK, `Library.themePalette()`, `Library.themeMode()`, setters, keys `device.theme.palette` / `device.theme.mode`) and, in `ui/.../Theme.kt`, `TybaDark`, `TybaLight`, `SystemTheme(dark: Boolean?, dynamic: ((Boolean) -> ColorScheme)?)` with `SystemTheme.NONE`, `themeColors(palette, mode, system)`, `seedScheme(seed, dark)` and `TybaTheme(accessibility, colors)`. 001.3 added `ui/src/jvmMain/kotlin/Portal.kt` (`PortalAppearance(accent: Color?, colorScheme: Int)`, `portalAppearance(): Flow<PortalAppearance>`). Read `AGENTS.md`, `docs/features/appearance/grill.md`, those files, `ui/src/commonMain/kotlin/Accessibility.kt` and `SystemMotion.android.kt` / `SystemMotion.jvm.kt` (the expect/actual pattern), `App.kt` lines ~90-100. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Git: `mst start feat/appearance-002.1 --wt`, commit per step.

1. `SystemTheme.kt` (commonMain):
   ```kotlin
   /** What this OS offers for the theme right now; recomposes when the OS setting changes. */
   @Composable internal expect fun systemTheme(): SystemTheme
   /** Makes the OS bars' icons readable on the app's colours (Android); nothing on desktop. */
   @Composable internal expect fun SystemBars(dark: Boolean)
   ```
2. `SystemTheme.android.kt`: `systemTheme()`: `val ctx = LocalContext.current; val dark = isSystemInDarkTheme()`; `remember(ctx, dark) { SystemTheme(dark, if (Build.VERSION.SDK_INT >= 31) { d -> if (d) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx) } else null) }`. `// why:` below API 31 there are no system colours, so Dynamic falls back to Tyba (grill 2). Note `isSystemInDarkTheme()` follows configuration changes, and wallpaper colour changes recreate the activity, so no observer is needed. `SystemBars(dark)`: find the `Activity` by unwrapping `LocalView.current.context` (`ContextWrapper.baseContext` loop); `SideEffect { WindowCompat.getInsetsController(activity.window, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }`. `androidx.core` comes in through Compose UI on Android; if `WindowCompat` does not resolve, add nothing to the build: use `view.windowInsetsController?.setSystemBarsAppearance(...)` on API 30+ and `View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR` (API 26-29) instead.
3. `SystemTheme.jvm.kt`:
   ```kotlin
   /** Portal values to a SystemTheme: color-scheme 1 dark, 2 light, 0 none; an accent seeds the dynamic scheme. */
   internal fun portalTheme(p: PortalAppearance): SystemTheme =
       SystemTheme(dark = when (p.colorScheme) { 1 -> true; 2 -> false; else -> null }, dynamic = p.accent?.let { a -> { d -> seedScheme(a, d) } })
   ```
   `systemTheme()`: `val p by remember { portalAppearance() }.collectAsState(PortalAppearance())`, return `remember(p) { portalTheme(p) }`. `// why:` the flow is remembered once so only one `gdbus monitor` runs. `SystemBars` is empty. `dynamic` may be called on every recomposition, so `portalTheme` computes `seedScheme(a, true)` and `seedScheme(a, false)` once (local vals) and the lambda only picks one.
4. `App.kt`: next to `highContrast`/`animations`, collect `library.themePalette()` (initial `ThemePalette.DYNAMIC`) and `library.themeMode()` (initial `ThemeMode.SYSTEM`); `val system = systemTheme()`; `val colors = themeColors(palette, mode, system)`; `TybaTheme(Accessibility(...), colors) { ... }`. Inside the theme call `SystemBars(MaterialTheme.colorScheme.background.luminance() < 0.5f)` once at the top (this covers high contrast, which is always dark). Keep the existing `Accessibility(...)` argument as it is.
5. `UiShots.kt` (`desktop/src/jvmTest/kotlin/shots/`): in `seed(...)` store `Setting(THEME_PALETTE_SETTING, "TYBA")` and `Setting(THEME_MODE_SETTING, "DARK")`, with a `// why:` comment: shots must not change with the host's accent or light/dark setting. Do not run the shots in acceptance (slow, needs a display-less render); `:desktop:compileTestKotlinJvm` proves it builds.
6. `SystemThemeTest.kt` (plain tests on `portalTheme`): colorScheme 1 → `dark == true`, 2 → `false`, 0 → `null`; no accent → `dynamic == null`; accent `Color(0xFF3584E4)` → `dynamic != null`, `dynamic(true).primary != TybaDark.primary`, `dynamic(false).background.luminance() > 0.8`; and end to end with `themeColors`: `themeColors(ThemePalette.DYNAMIC, ThemeMode.SYSTEM, portalTheme(PortalAppearance()))` is `TybaDark`; with `colorScheme = 2` and no accent it is `TybaLight`; `themeColors(ThemePalette.TYBA, ThemeMode.SYSTEM, portalTheme(PortalAppearance(Color(0xFF3584E4), 2)))` is `TybaLight`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*SystemThemeTest*' --tests '*HighContrastTest*' --tests '*ThemeColorsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:compileTestKotlinJvm :android:compileDebugKotlin
grep -q 'dynamicDarkColorScheme' ui/src/androidMain/kotlin/SystemTheme.android.kt
grep -q 'portalAppearance()' ui/src/jvmMain/kotlin/SystemTheme.jvm.kt
grep -q 'themeColors(' ui/src/commonMain/kotlin/App.kt
grep -q 'THEME_PALETTE_SETTING' desktop/src/jvmTest/kotlin/shots/UiShots.kt
```

## Risks
- `targetSdk` 36 makes Android 15+ draw edge to edge: in Light mode the bars' icons would be white on a light page without step 2's `SystemBars`.
- A dynamic scheme can have weaker contrast than Tyba; that is the user's system choice. High contrast still overrides it in `TybaTheme`.
- Light mode shows dark-only assumptions elsewhere (a colour hard-coded for a dark page). Scan `grep -rn 'Color(0x\|Color.White\|Color.Black' ui/src/commonMain/kotlin` and fix only ones drawn on a theme surface (not on video, artwork or `Scrim`), in files this plan lists; report any others instead of editing them.
- Do not edit `AppearanceSettings.kt`, `SettingsScreen.kt` or `strings_appearance.xml` (002.2 owns them in this wave).
