---
id: 003.3
title: UI - quality, audio, subtitle and speed pickers, and Playback settings
wave: 003
depends_on: [002.1, 002.2, 002.4]
---

## Goal
The player's picker menus (grill §7, speed assumption) as stateless composables, and a "Playback" section in Settings: default quality ("best up to 1080p" by default), per-category segment action skip / ask / ignore (grill §5), and "Pause history" (grill §3).

## Scope
In: `Pickers.kt`, `PlaybackSettings.kt`, `SettingsScreen.kt` (add the section), their strings.
Not in: opening the menus from the player (004.1), the controller, the History tab's own pause switch (003.4).

## Files
- `ui/src/commonMain/kotlin/player/Pickers.kt`
- `ui/src/commonMain/kotlin/PlaybackSettings.kt`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_pickers.xml`
- `ui/src/commonMain/composeResources/values/strings_playback_settings.xml`

## Steps
Context: `:ui` (package `io.gitlab.marcosfariasdev.tyba.ui`; player files `io.gitlab.marcosfariasdev.tyba.ui.player`), Material 3, strings in the two files above with keys prefixed `pickers_` and `playback_`. Core (merged): 002.1 `Quality.Auto`, `Quality.Max(height)`, `DEFAULT_QUALITY`, `Library.defaultQuality(): Flow<Quality>`, `Library.setDefaultQuality(q)`; 002.2 `Library.historyPaused(): Flow<Boolean>`, `Library.setHistoryPaused(b)`; 002.4 `SegmentAction { SKIP, ASK, IGNORE }`, `Library.segmentActions(): Flow<Map<SegmentCategory, SegmentAction>>`, `Library.setSegmentAction(c, a)`; 001.1 `Track(id, label, language)`; `SegmentCategory` (extension API). Look at `ui/src/commonMain/kotlin/DataSettings.kt` for how a settings section is laid out and how it launches suspend calls. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `Pickers.kt` (all stateless; each is a `DropdownMenu(expanded, onDismissRequest)` with `DropdownMenuItem`s and a check icon (`Icons.Default.Check`) on the current entry):
   - `internal fun languageLabel(tag: String?): String`: `java.util.Locale.forLanguageTag(tag).getDisplayLanguage()` capitalised, or the `pickers_unknown_language` string when null/blank (make it `@Composable` or pass the fallback in).
   - `@Composable fun QualityMenu(expanded: Boolean, onDismiss: () -> Unit, heights: List<Int>, current: Quality, onPick: (Quality) -> Unit)`: "Auto" first, then `"${h}p"` per height (descending).
   - `data class AudioOption(val id: String, val label: String)` and `@Composable fun AudioMenu(expanded, onDismiss, options: List<AudioOption>, selected: String?, onPick: (AudioOption) -> Unit)`.
   - `@Composable fun SubtitleMenu(expanded, onDismiss, tracks: List<Track>, selected: String?, onPick: (String?) -> Unit)`: "Off" first, then each track (`label ?: languageLabel(language)`).
   - `@Composable fun SpeedMenu(expanded, onDismiss, speeds: List<Float>, current: Float, onPick: (Float) -> Unit)`: labels like `1×`, `1.25×`, "Normal" for 1.0 (take `speeds` as a parameter; the controller's `SPEEDS` is passed in by 004.1).
2. `PlaybackSettings.kt`: `@Composable fun PlaybackSettings(library: Library)`, same structure as `DataSettings` (section title "Playback", then rows):
   - Default quality: an `ExposedDropdownMenuBox` or a `TextButton` + `DropdownMenu` with Auto, 2160p, 1440p, 1080p, 720p, 480p, 360p, 240p, 144p; reads `defaultQuality()`, writes `setDefaultQuality`. Supporting text: "Best quality up to this height. Auto adapts to the connection where the stream allows it."
   - Skip segments: one row per `SegmentCategory` (label strings `playback_segment_<category>`, e.g. "Sponsor", "Intro", "Outro", "Self-promotion", "Interaction reminder", "Preview", "Filler") with a `SingleChoiceSegmentedButtonRow` of Skip / Ask / Ignore; writes `setSegmentAction`. Supporting text: "Needs an extension that provides segments."
   - Pause history: `Switch` row bound to `historyPaused()` / `setHistoryPaused`, supporting text "While paused, nothing is added to History and positions are not saved."
3. `SettingsScreen.kt`: add `PlaybackSettings(library)` as the first item of the column (before `DataSettings`). Nothing else changes.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/Pickers.kt ui/src/commonMain/kotlin/PlaybackSettings.kt
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest
```

## Risks
- `SingleChoiceSegmentedButtonRow` / `ExposedDropdownMenuBox` may need `@OptIn(ExperimentalMaterial3Api::class)`; add it if asked.
- Do not touch `App.kt`, the player files of other plans, or `LibraryScreen.kt`.
