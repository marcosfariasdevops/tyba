---
id: 001.2
title: Theme settings, light Tyba scheme, yellow high contrast
wave: 001
depends_on: []
---

## Goal
Grill decisions 2 and 3, the platform-free half: the stored theme choice (palette Dynamic/Tyba, mode Follow system/Light/Dark, per device), a light Tyba colour scheme, a seed-to-scheme function for desktop accents, one pure function that picks the scheme, and a high-contrast scheme that turns yellow on black and still overrides everything.

## Scope
In: `core/.../library/Appearance.kt` (settings), `Theme.kt` (`TybaLight`, yellow `TybaHighContrast`, `SystemTheme`, `themeColors`, `seedScheme`, `TybaTheme(accessibility, colors)`), the materialkolor dependency and its ADR note, the high-contrast hint text in three locales, tests.
Not in: reading the OS (Android dynamic colours, the Linux portal: 001.3 and 002.1), wiring `App.kt` (002.1), the Settings UI (002.2), `SettingsScreen.kt`, `Media.kt`.

## Files
- `core/src/commonMain/kotlin/library/Appearance.kt` (new)
- `core/src/commonTest/kotlin/library/AppearanceTest.kt` (new)
- `ui/src/commonMain/kotlin/Theme.kt`
- `ui/src/jvmTest/kotlin/HighContrastTest.kt`
- `ui/src/jvmTest/kotlin/ThemeColorsTest.kt` (new)
- `gradle/libs.versions.toml`
- `ui/build.gradle.kts`
- `ui/src/commonMain/composeResources/values/strings_accessibility.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_accessibility.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_accessibility.xml`
- `docs/adr/0001-stack.md`

## Steps
Context: read `AGENTS.md` (libraries on their own merits; an ADR change needs a note), `docs/features/appearance/grill.md`, `docs/adr/0001-stack.md`, `core/src/commonMain/kotlin/library/Accessibility.kt` (the pattern for settings flows: `SYSTEM` deletes the key), `core/src/commonTest/kotlin/library/AccessibilityTest.kt`, `ui/src/commonMain/kotlin/Theme.kt`, `ui/src/jvmTest/kotlin/HighContrastTest.kt`, `TestHost.kt`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Git: `mst start feat/appearance-001.2 --wt`, commit per step.

1. `core/.../library/Appearance.kt`:
   ```kotlin
   // why: the system accent and light/dark belong to the device, and backups skip device.* keys
   public const val THEME_PALETTE_SETTING: String = "device.theme.palette"
   public const val THEME_MODE_SETTING: String = "device.theme.mode"
   /** DYNAMIC uses the system's colours where it has them (Android 12+, a Linux accent); TYBA is the app's purple. */
   public enum class ThemePalette { DYNAMIC, TYBA }
   /** SYSTEM follows the OS light/dark preference. */
   public enum class ThemeMode { SYSTEM, LIGHT, DARK }
   ```
   `Library.themePalette(): Flow<ThemePalette>` (unset/unknown = DYNAMIC), `setThemePalette(p)` (DYNAMIC deletes the key, else stores the name); `Library.themeMode(): Flow<ThemeMode>` (unset/unknown = SYSTEM), `setThemeMode(m)` (SYSTEM deletes). `AppearanceTest.kt` mirrors `AccessibilityTest`: defaults, round trip, the default value removes the key (`db.settings().observe(KEY).first() == null`), and both keys start with `device.` (`BackupTest` already proves backups skip that prefix).
2. Dependency: `gradle/libs.versions.toml` `materialkolor = "5.0.1"`, library `materialkolor = { module = "com.materialkolor:material-kolor", version.ref = "materialkolor" }`; `ui/build.gradle.kts` commonMain `implementation(libs.materialkolor)`. Version 5.0.1 is MIT and is built against `org.jetbrains.compose.material3:material3:1.12.0-alpha03`, the version this repo pins; confirm with `./gradlew :ui:dependencies --configuration jvmRuntimeClasspath | grep -E 'material3|materialkolor'` that material3 stays `1.12.0-alpha03`. AboutLibraries picks the new library up by itself.
3. `docs/adr/0001-stack.md`: append `## Addendum 2026-11-18: theme` with two bullets: materialkolor (MIT) generates a Material 3 scheme from a seed colour, for the Linux accent; the desktop reads `org.freedesktop.appearance` (`accent-color`, `color-scheme`) from the xdg-desktop-portal Settings interface by running `gdbus` from the runtime, no DBus library and no new Flatpak permission (the portal is reachable from every sandbox).
4. `Theme.kt`, light scheme: `internal val TybaLight = lightColorScheme(...)` setting every role (`// why:` same layering as `TybaDark`: content on `surface`, chrome on `surfaceContainer`, `background` the darker well):
   primary `#5847C2`, onPrimary `#FFFFFF`, primaryContainer `#E5DFFF`, onPrimaryContainer `#1A0B66`; secondary `#5E5A71`, onSecondary `#FFFFFF`, secondaryContainer `#E4DFF9`, onSecondaryContainer `#1B1A2C`; tertiary `#8E3A5C`, onTertiary `#FFFFFF`, tertiaryContainer `#FFD9E3`, onTertiaryContainer `#3A0720`; error `#B3261E`, onError `#FFFFFF`, errorContainer `#F9DEDC`, onErrorContainer `#410E0B`; background `#ECE9F1`, onBackground `#1C1B22`, surface `#FDF9FF`, onSurface `#1C1B22`, surfaceVariant `#E6E1EF`, onSurfaceVariant `#48454F`, surfaceTint `#5847C2`; surfaceContainerLowest `#FFFFFF`, surfaceContainerLow `#F8F4FC`, surfaceContainer `#F2EEF7`, surfaceContainerHigh `#ECE8F1`, surfaceContainerHighest `#E6E2EB`, surfaceBright `#FDF9FF`, surfaceDim `#DDD9E2`; outline `#79757F`, outlineVariant `#CAC4D0`; inverseSurface `#313036`, inverseOnSurface `#F4EFF7`, inversePrimary `#B9ADFF`; scrim `#000000`. Make `TybaDark` `internal` (tests read it).
5. `Theme.kt`, high contrast yellow (grill 3, replaces lilac): in `TybaHighContrast` set primary, primaryContainer, secondaryContainer, tertiary, tertiaryContainer and surfaceTint to `Yellow = Color(0xFFFFE500)` (a private val), their `on*` roles stay `Color.Black`; inversePrimary `#5C5300`. Secondary stays white, error stays `#FFB4AB`, surfaces, outlines and text unchanged. Update the `// why:` comment: yellow on black, a common low-vision preference (grill 3); light containers with black text so buttons stand out without borders. High contrast is always this dark scheme, also when mode is Light.
6. `Theme.kt`, choosing the scheme:
   ```kotlin
   /** What the OS offers: [dark] is its light/dark preference (null = none, which means dark), [dynamic] builds its colours for a given darkness (null = none). */
   internal class SystemTheme(val dark: Boolean? = null, val dynamic: ((dark: Boolean) -> ColorScheme)? = null) { companion object { val NONE = SystemTheme() } }

   internal fun themeColors(palette: ThemePalette, mode: ThemeMode, system: SystemTheme): ColorScheme
   ```
   dark = LIGHT→false, DARK→true, SYSTEM→`system.dark ?: true`; DYNAMIC with `system.dynamic != null` → `system.dynamic(dark)`; otherwise `if (dark) TybaDark else TybaLight`.
   `internal fun seedScheme(seed: Color, dark: Boolean): ColorScheme` wraps materialkolor's `dynamicColorScheme(seedColor = seed, isDark = dark, isAmoled = false, style = PaletteStyle.TonalSpot)` (check the exact 5.0.1 signature in the jar: `unzip -l` the `material-kolor-jvm` jar from `~/.gradle/caches`, or the sources jar; use named arguments). `// why:` TonalSpot is what Android 12+ uses for wallpaper colours, so the two platforms look alike.
   `TybaTheme(accessibility: Accessibility = Accessibility(), colors: ColorScheme = TybaDark, content)` passes `if (accessibility.highContrast) TybaHighContrast else colors` (existing callers keep compiling; `TestHost` keeps TybaDark).
7. Strings, `a11y_high_contrast_hint` in `strings_accessibility.xml`: values "Yellow on black, with visible outlines; overrides the theme", values-pt "Amarelo sobre preto, com contornos visíveis; substitui o tema", values-zh "黑底黄字，轮廓清晰；优先于主题".
8. Tests.
   - `HighContrastTest.kt`: keep every existing pair (they must still be ≥ 7.0), add `secondaryContainer/background ≥ 3.0` stays, add `assertEquals(Color(0xFFFFE500), c.primary)` and `onPrimaryContainer/primaryContainer ≥ 7.0`, `tertiary/background ≥ 7.0`. New compose test `highContrastOverridesLight`: `setContent { TybaTheme(Accessibility(highContrast = true), TybaLight) { bg = MaterialTheme.colorScheme.background } }` gives `Color.Black`; `TybaTheme(Accessibility(), TybaLight)` gives `TybaLight.background`.
   - `ThemeColorsTest.kt` (plain tests):
     - `TybaLight` text pairs ≥ 4.5 (WCAG AA): onSurface over surface, background, and every surfaceContainer*; onSurfaceVariant over surface, surfaceVariant, surfaceContainerHigh, surfaceContainerHighest; primary over surface and surfaceContainer; onPrimary/primary, onPrimaryContainer/primaryContainer, onSecondaryContainer/secondaryContainer, onTertiary/tertiary, onError/error, error/surface; outline/surface ≥ 3.0.
     - `themeColors`: (TYBA, DARK, any) → `TybaDark`; (TYBA, LIGHT) → `TybaLight`; (TYBA, SYSTEM, `SystemTheme(dark = false)`) → `TybaLight`; (TYBA, SYSTEM, `SystemTheme.NONE`) → `TybaDark`; (DYNAMIC, SYSTEM, NONE) → `TybaDark`; (DYNAMIC, LIGHT, `SystemTheme(dynamic = { d -> if (d) TybaHighContrast else TybaLight })`) → `TybaLight` and (DYNAMIC, DARK, same) → `TybaHighContrast` (stand-in schemes prove the darkness is passed through); (TYBA, DARK, a system with dynamic) → `TybaDark` (Tyba ignores the system colours).
     - `seedScheme(Color(0xFF3584E4), dark = true)`: `primary != TybaDark.primary`, `background.luminance() < 0.1`; `dark = false`: `background.luminance() > 0.8`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*AppearanceTest*' --tests '*AccessibilityTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*HighContrastTest*' --tests '*ThemeColorsTest*' --tests '*AccessibilityThemeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :android:compileDebugKotlin
grep -q 'TybaLight' ui/src/commonMain/kotlin/Theme.kt
grep -q 'fun themeColors' ui/src/commonMain/kotlin/Theme.kt
grep -q 'materialkolor' gradle/libs.versions.toml
grep -q 'device.theme.palette' core/src/commonMain/kotlin/library/Appearance.kt
grep -q 'Addendum 2026-11-18: theme' docs/adr/0001-stack.md
! grep -n 'D4CCFF' ui/src/commonMain/kotlin/Theme.kt
```

## Risks
- `lightColorScheme`/`darkColorScheme` fill roles you leave out from the baseline; set every listed role and let the contrast tests catch misses.
- If Gradle resolves a newer material3 through materialkolor, the build silently changes the Expressive API line; the `dependencies` check in step 2 guards it. If 5.0.1 does not match, pick the materialkolor release whose POM lists `material3:1.12.0-alpha03` (`curl -s https://repo1.maven.org/maven2/com/materialkolor/material-kolor/<v>/material-kolor-<v>.pom`).
- Hard-coded dark colours elsewhere (player overlays, `TypeArt`) sit on artwork or video and stay as they are; only `Theme.kt` changes here.
- Do not edit `SettingsScreen.kt`, `Media.kt`, `App.kt`, any `strings_appearance.xml` or anything under `ui/src/jvmMain` (001.1 and 001.3 own them in this wave).
