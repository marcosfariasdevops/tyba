# [Accessibility] Color-blind themes

Issue: #5 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/5)
Branch: `feat/5-accessibility-color-blind-themes`

## Goal

Ship **Color correction** as decided in [ADR 0014](../../docs/adr/0014-color-correction.md): an accessibility setting over any theme (Off, Protanopia, Deuteranopia, Tritanopia; light, medium, strong), picked with a **Color plate** per type, with a **Correction scope** of App colors (everywhere) or Whole app (only where the OS correction is absent or unreadable). High contrast overrides it; non-color cues stay on for everyone.

## Approach

- One 3x3 matrix per (type, intensity), `I + E·(I − S)`: `S` is the Machado 2009 simulation at severity 0.4 / 0.7 / 1.0, `E` the error shift (protan/deutan `[[0,0,0],[0.7,1,0],[0.7,0,1]]`, tritan `[[1,0,0.7],[0,1,0.7],[0,0,0]]`). Applied in linear RGB in every path so App colors and Whole app agree.
- App colors: `TybaTheme` corrects the `ColorScheme`; default segment colors and `LiveRed` are corrected, user-picked segment colors are not.
- Whole app (desktop only): roles stay corrected as in App colors; an SkSL filter (sRGB→linear, matrix, linear→sRGB) is applied to each image and video surface (`Modifier.mediaCorrection()`). A window-root filter missed popups and dialogs (ADR 0015).
- Deviation from ADR 0014: desktop video is drawn by mpv's software render context into a Compose canvas (`desktop/.../player/MpvVideo.kt`), so mpv `glsl-shaders` cannot run; the media filter covers video. Recorded in ADR 0015.
- OS state behind `expect fun systemColorCorrection(): OsCorrection` (`None`, `Unknown`, `Known(on, type)`) and `openSystemColorCorrection()`, following the `SystemMotion.*.kt` pattern. Android `Settings.Secure` `accessibility_display_daltonizer_enabled`/`accessibility_display_daltonizer` (11 protan, 12 deutan, 13 tritan); Windows `HKCU\Software\Microsoft\ColorFiltering` `Active`/`FilterType` (4 deutan, 5 protan, 6 tritan), failure → `Unknown`; KDE `kwinrc` `[Plugins] colorblindnesscorrectionEnabled`, `[ColorBlindnessCorrection] Mode` (0 protan, 1 deutan, 2 tritan); macOS → `Unknown` with a Color Filters note; GNOME/other Linux → `None`. Whole app offered for `None`, `Unknown`, and KDE with the effect off.
- Color plate: seeded dots in a circle, digit from a small bitmap font, figure and ground colors on the type's confusion line, each dot drawn through the option's matrix; the accessible name gives the type, never the digit.

## Steps

- [x] core: `CorrectionType`, `CorrectionIntensity`, `CorrectionScope` and their prefs (`accessibility.colorCorrection*`, no `device.` prefix); `PrefTest` round-trips.
- [x] ui `ColorCorrection.kt`: matrices, `Color.corrected`, `ColorScheme.corrected`; `Accessibility.correction`; `TybaTheme` and `App.kt` wiring; segment defaults and `LiveRed`. `ColorCorrectionTest`: Off is identity, white/black kept, confused segment pair further apart after correction, high contrast wins.
- [x] OS state: common `SystemColorCorrection.kt`, Android and jvm actuals, pure parsers for `kwinrc` and `reg query` output with tests, `wholeAppOffered()` table test.
- [x] Flatpak: `--filesystem=xdg-config/kwinrc:ro` with a `WHY:` comment.
- [x] `ColorPlate.kt` and the Accessibility settings rows (type with plates, intensity, scope when offered, OS state note and button, high-contrast note, double-correction note) plus the quick dialog; strings in every shipped locale; tests for determinism, visibility by OS state, and pref writes.
- [x] Whole app: `Modifier.mediaCorrection()` (jvm SkSL filter, android no-op) on every image and video surface; offscreen pixel tests.
- [x] ADR 0015: Whole app filters images and video, not the window; no mpv shader.
- [ ] `mstack check`, `mstack docs sync`, update `STATE.md`; manual check with `mst desktop` on GNOME (Deuteranopia strong, Whole app: video and thumbnails shift).
