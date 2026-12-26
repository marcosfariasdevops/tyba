# 0013: Color correction is an accessibility setting that corrects the app's colors and media

Status: accepted

## Context
People with a color-vision deficiency could not tell some colors apart, mainly the SponsorBlock segment colors. Some platforms ship screen-wide color correction and others do not; correcting twice distorts colors. The desktop player draws mpv into a Compose canvas, where mpv shaders do not run; the iOS player draws it with the GPU into a native view, which Compose filters do not reach.

## Decision
- Correction is a setting on top of any theme, not a theme; high contrast overrides it.
- Two scopes: the app's own colors everywhere, and optionally the images and video too.
- Correcting media is offered only where the OS has no correction of its own or its state cannot be read; where it can be read, the app shows it and links to the system setting.
- Media is corrected by one color filter on each image and video surface. On iOS the video gets the same math as an mpv shader, except in the picture-in-picture window, which is drawn without shaders.
- Non-color cues stay on for everyone.
- Types, scopes and platform detection: [docs/ui.md](../ui.md).

## Alternatives
- A whole-window filter: popups and dialogs escape it.
- An mpv GLSL shader everywhere: does not run on the desktop's software render path.
- Always correcting in the app: double correction where the OS already corrects.

## Consequences
- A new image call site must apply the media filter, or it stays uncorrected; each platform's video surface applies it itself.
- The filter and the shader share one text for the sRGB conversion, so they cannot drift apart.
- Reading the KDE effect needs one read-only Flatpak permission on one file.
