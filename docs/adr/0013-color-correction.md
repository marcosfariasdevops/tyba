# 0013: Color correction is an accessibility setting that corrects the app's colors and media

Status: accepted

## Context
People with a color-vision deficiency could not tell some colors apart, mainly the SponsorBlock segment colors on the seek bar. Android, Windows, macOS and KDE Plasma 6 ship screen-wide color correction; GNOME and most other Linux desktops do not. Correcting twice (app and OS) distorts colors. The desktop player renders mpv through its software render context into a Compose canvas, where mpv user shaders do not run, and a filter over the window root misses popups, menus and dialogs, which draw outside that layer.

## Decision
- Correction applies on top of any theme (Dynamic or Tyba, light or dark); it is not a theme. High contrast overrides it and the choice is kept while high contrast is on.
- Types: Off, Protanopia, Deuteranopia, Tritanopia, each with its own daltonization matrix, and an intensity of light, medium (default) or strong. Achromatopsia is not offered: high contrast serves it. The picker shows a generated dot plate per type, rendered through that option's correction, plus the type's name.
- Scope: App colors (default, every platform) corrects the theme's color roles and the segment and live colors in Kotlin; user-picked segment colors are kept. Whole app adds one color filter (sRGB to linear, matrix, back to sRGB, as an SkSL shader) on each image and video surface through `Modifier.mediaCorrection()`. No mpv shader is shipped.
- Whole app is offered only where the OS has no correction of its own or its state cannot be read: GNOME and other Linux desktops, KDE without the effect, and macOS (with a note that its Color Filters exist). Where the OS state can be read (Android via `Settings.Secure`, Windows via the `ColorFiltering` registry key, KDE via `kwinrc`) the app shows it and opens the system setting. Whole app is never offered on Android.
- The Flatpak gets read-only access to `xdg-config/kwinrc`, the only way to read the KDE effect from the sandbox.
- Non-color cues stay on for everyone regardless of this setting.

## Alternatives
- A whole-window filter: popups and dialogs escape it.
- An mpv GLSL shader: does not run on the software render path.
- Always correcting in the app: double correction where the OS already corrects.

## Consequences
- UI chrome, popups and dialogs are always corrected; media only in Whole app. A new image or video call site must add `Modifier.mediaCorrection()`, or it stays uncorrected.
- If the desktop player moves to a GPU render context drawn outside Compose, video loses correction and this decision must be revisited.
- The Windows registry values are undocumented; if they prove unreliable, Windows falls back to the macOS treatment.
- One new Flatpak permission, read-only and limited to one file.
