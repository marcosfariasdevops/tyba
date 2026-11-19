# 0015: Whole-app color correction filters images and video, not the window

Status: accepted, 2026-11-19. Amends [ADR 0014](0014-color-correction.md). Refs [#5](https://gitlab.com/marcosFariasDev/tyba/-/work_items/5).

## Context
ADR 0014 planned an mpv GLSL shader to correct video when the correction scope is Whole app. The desktop player renders through mpv's software render context into a Compose canvas (`desktop/src/jvmMain/kotlin/player/MpvVideo.kt`), and mpv user shaders only run on its GPU video outputs. A filter over the window root was tried next, but on Compose Desktop popups, menus and dialogs draw outside that layer, so they lost correction.

## Decision
- In both scopes the theme's color roles, segment and live colors are corrected once, in Kotlin.
- Whole app adds one color filter (sRGB to linear, the correction matrix, linear to sRGB, as an SkSL shader) on each image and each video surface (`Modifier.mediaCorrection()`).
- No mpv shader generator is shipped. Whole app is never offered on Android, where the OS corrects the screen.

## Consequences
- UI chrome, popups and dialogs are always corrected; media is corrected only in Whole app.
- A new image or video call site must add `Modifier.mediaCorrection()`; an image drawn inside a popup without it stays uncorrected.
- If the desktop player moves to a GPU render context drawn outside Compose, video loses correction and this decision must be revisited.
