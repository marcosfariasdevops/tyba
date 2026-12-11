# 0013: Color correction is an accessibility setting that corrects the app's colors and media

Status: accepted

## Context
People with a color-vision deficiency could not tell some colors apart, mainly the SponsorBlock segment colors. Some platforms ship screen-wide color correction and others do not; correcting twice distorts colors. The desktop player draws mpv into a Compose canvas, where mpv shaders do not run.

## Decision
- Correction is a setting on top of any theme, not a theme; high contrast overrides it.
- Two scopes: the app's own colors everywhere, and optionally the images and video too.
- Correcting media is offered only where the OS has no correction of its own or its state cannot be read; where it can be read, the app shows it and links to the system setting.
- Media is corrected by one color filter on each image and video surface, with no mpv shader.
- Non-color cues stay on for everyone.
- Types, scopes and platform detection: [docs/ui.md](../ui.md).

## Alternatives
- A whole-window filter: popups and dialogs escape it.
- An mpv GLSL shader: does not run on the software render path.
- Always correcting in the app: double correction where the OS already corrects.

## Consequences
- A new image or video call site must apply the media filter, or it stays uncorrected.
- A GPU render context drawn outside Compose would leave video uncorrected and reopen this decision.
- Reading the KDE effect needs one read-only Flatpak permission on one file.
