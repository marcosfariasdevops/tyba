---
id: 002.2
title: High-contrast theme
wave: 002
depends_on: [001.1]
---

## Goal
Grill decision 2: one on/off high-contrast mode, a dark variant with a pure black background, white text, visible outlines on cards and buttons, and accent pairs meeting WCAG AAA (7:1).

## Scope
In: a `TybaHighContrast` colour scheme picked by `TybaTheme` when `Accessibility.highContrast`, a WCAG contrast helper and its test, outlines on media cards and card-like rows, a high-contrast live badge.
Not in: the switch itself (002.3 adds the dialog and Settings rows; 001.1 already reads the setting), text size, a theme picker, outlines on cards in `PlaylistsSection`/`GroupsScreen` (002.1 adds them), `Components.kt` (002.3 owns it in this wave: buttons get their contrast from the scheme, see step 1).

## Files
- `ui/src/commonMain/kotlin/Theme.kt`
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/jvmTest/kotlin/HighContrastTest.kt` (new)

## Steps
Context (merged before this wave): 001.1 added `Accessibility`, `LocalAccessibility`, `Modifier.contrastOutline(shape)` (`ui/.../Accessibility.kt`), `TybaTheme(accessibility)` in `Theme.kt`, and `ui/src/jvmTest/kotlin/TestHost.kt`. Read `AGENTS.md`, `docs/features/accessibility/grill.md`, `ui/src/commonMain/kotlin/Theme.kt` (`TybaDark`: which roles the app uses for content, chrome and wells), `Accessibility.kt`, `Media.kt` (`Thumbnail`, `MediaCard`, `MediaRow`, `hoverTone`). Material 3 facts to rely on: `OutlinedButton`, chips and dividers draw with `outlineVariant`/`outline`; `FilledTonalButton` fills `secondaryContainer`; `Button` fills `primary`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Theme.kt`: `internal val TybaHighContrast = darkColorScheme(...)` setting every role `TybaDark` sets:
   - background, surface, surfaceDim, surfaceContainerLowest `#000000`; surfaceContainerLow `#0A0A0A`, surfaceContainer `#121212`, surfaceContainerHigh `#1A1A1A`, surfaceContainerHighest `#242424`, surfaceBright `#2E2E2E`, surfaceVariant `#1F1F1F`.
   - onBackground, onSurface `#FFFFFF`; onSurfaceVariant `#E6E6E6`.
   - primary and primaryContainer `#D4CCFF`, onPrimary and onPrimaryContainer `#000000`, surfaceTint `#D4CCFF`; secondary `#FFFFFF`, secondaryContainer `#E6E6E6`, onSecondary and onSecondaryContainer `#000000`; tertiary and tertiaryContainer `#FFC2D4`, onTertiary and onTertiaryContainer `#000000`; error and errorContainer `#FFB4AB`, onError and onErrorContainer `#000000`.
   - outline `#FFFFFF`, outlineVariant `#E0E0E0`; inverseSurface `#FFFFFF`, inverseOnSurface `#000000`, inversePrimary `#3E2FA0`; scrim `#000000`.
   `// why:` comment: light containers with black text so tonal and filled buttons stand out from the black page without needing a border (grill 2).
   `TybaTheme` passes `if (accessibility.highContrast) TybaHighContrast else TybaDark`.
2. `Theme.kt`: `internal fun contrastRatio(a: Color, b: Color): Double` (WCAG 2: `(L1 + 0.05) / (L2 + 0.05)` with `Color.luminance()`, lighter over darker). Add `internal val LiveBadge: Color @Composable get() = if (LocalAccessibility.current.highContrast) Color.Black else LiveRed` (white on `LiveRed` is under 7:1).
3. `Media.kt`: `MediaCard`'s root `Box` gets `.contrastOutline(MaterialTheme.shapes.largeIncreased)` after its `clip`; `MediaRow` gets `.contrastOutline(MaterialTheme.shapes.largeIncreased)` only when `large` (card-like rows; edge-to-edge phone rows stay unframed); `Thumbnail`'s live badge uses `LiveBadge` instead of `LiveRed`. In high contrast `hoverTone` keeps working (it uses `surfaceContainerHigh`).
4. `HighContrastTest.kt`: plain tests: `contrastRatio(Color.White, Color.Black)` ≈ 21; every text/background pair of `TybaHighContrast` is ≥ 7.0: onBackground/background, onSurface over surface and each surfaceContainer*, onSurfaceVariant over surface, surfaceVariant and surfaceContainerHigh, primary over background and surfaceContainer, onPrimary/primary, onPrimaryContainer/primaryContainer, onSecondaryContainer/secondaryContainer, onTertiary/tertiary, onError/error, error/background; non-text: outline/background ≥ 3.0, secondaryContainer/background ≥ 3.0 (button boundary). Compose test (`runComposeUiTest`, `TestHost(lib, Accessibility(highContrast = true))`): `MaterialTheme.colorScheme.background == Color.Black` and `onSurface == Color.White`; with the default `Accessibility()` the background is `TybaDark`'s.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*HighContrastTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'TybaHighContrast' ui/src/commonMain/kotlin/Theme.kt
grep -q 'contrastOutline' ui/src/commonMain/kotlin/Media.kt
```

## Risks
- `darkColorScheme` fills roles you leave out from the baseline palette, which can fail 7:1; set every role listed, and let the test catch anything missed.
- Images (thumbnails, avatars) are not recoloured; badges over them already use `Scrim`/`OnScrim` (white on ~78% black).
- Do not edit `Components.kt`, `App.kt`, `PlaylistsSection.kt`, `SubscriptionsScreen.kt`, `GroupsScreen.kt`, `SettingsScreen.kt` or `DesktopShell.kt` (002.1 and 002.3 own them in this wave).
