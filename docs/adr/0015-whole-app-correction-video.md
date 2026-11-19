# 0015: Whole-app color correction reaches desktop video through the window filter

Status: accepted, 2026-11-19. Amends [ADR 0014](0014-color-correction.md). Refs [#5](https://gitlab.com/marcosFariasDev/tyba/-/work_items/5).

## Context
ADR 0014 planned an mpv GLSL shader to correct video when the correction scope is Whole app. The desktop player renders through mpv's software render context into a Compose canvas (`desktop/src/jvmMain/kotlin/player/MpvVideo.kt`), and mpv user shaders only run on its GPU video outputs. Whole app is never offered on Android, where the OS corrects the screen.

## Decision
- Whole app applies one color filter over the window's root: sRGB to linear, the correction matrix, linear to sRGB. Video frames are drawn inside that window, so they are corrected with everything else.
- No mpv shader generator is shipped.

## Consequences
- One code path for UI, images and video; the colors match exactly between them.
- If the desktop player moves to a GPU render context drawn outside Compose, video loses correction and this decision must be revisited.
