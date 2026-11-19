# 0014: Color correction for color-blind users

Status: accepted, 2026-11-19. Decided in [[Accessibility] Color-blind themes](https://gitlab.com/marcosFariasDev/tyba/-/work_items/5).

## Context
People with a color-vision deficiency could not tell some of the app's colors apart, mainly the SponsorBlock segment colors on the seek bar. Android, Windows, macOS and KDE Plasma 6 ship their own screen-wide color correction; GNOME and most other Linux desktops ship none. Correcting twice (app and OS) distorts colors.

## Decision
- Color correction is an accessibility setting applied on top of whatever theme is chosen (Dynamic or Tyba, light or dark), not a theme of its own. High contrast overrides it; the choice is kept while high contrast is on.
- Types: Off, Protanopia, Deuteranopia, Tritanopia, each with its own daltonization matrix, and an intensity of light, medium (default) or strong. Achromatopsia is not offered: there is nothing to correct, and high contrast serves it.
- The picker shows a generated dot plate per type: a number drawn in the colors that type confuses, rendered through that option's correction, plus the type's name. The plate where the user reads the number is theirs.
- Scope has two values. **App colors** (default, every platform) corrects the theme's color roles, segment and live colors; user-picked segment colors are kept. **Whole app** also corrects images and video (a color filter over the window, an mpv GLSL shader for video).
- Whole app is offered only where the OS has no correction of its own or its state cannot be read: GNOME and other Linux desktops, KDE without the effect, and macOS (with a note that its Color Filters exist). Where the OS state can be read (Android via `Settings.Secure`, Windows via the `ColorFiltering` registry key, KDE via `kwinrc`), the app shows it and opens the system setting instead.
- The Flatpak gets read-only access to `xdg-config/kwinrc`, the only way to read the KDE effect from the sandbox.
- Non-color cues stay on for everyone regardless of this setting (WCAG 1.4.1).

## Consequences
- The app keeps a small set of correction matrices and a shader generator for mpv.
- The Windows registry values are undocumented; if they prove unreliable, Windows falls back to the macOS treatment.
- A new Flatpak permission, read-only and limited to one file.
