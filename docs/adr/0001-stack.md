# 0001: Kotlin + Compose Multiplatform, Android and Linux

Status: accepted, 2026-11-17. Desktop player confirmed by the step 1 spike (below). The Koin bullet is superseded by [0078](0078-no-di-framework-the-library-is-passed-down.md).

## Context
The app has to run on Android and Linux, and must not be Electron/web. One consistent UI is preferred over platform looks. Material 3 and the KDE look are liked, but not required.

## Decision
- One Compose Multiplatform UI (Android + JVM desktop), Material 3, adaptive layout.
- Modules:
  - `:core`: models, database, extension host, feed, RSS
  - `:ui`: shared Compose screens
  - `:android`
  - `:desktop`
  - `:extension-api`: the typed contract, Apache-2.0
- Libraries:
  - Room, Coil 3, JetBrains navigation, DataStore
  - WorkManager (Android downloads)
  - Ktor (HTTP, also the allowlist enforcement point)
  - quickjs-kt (JS engine)
  - Media3 on Android
- Desktop player: libmpv via mpv_kmp, render API into a Compose Canvas.
- Desktop packaging: the jpackage app image wrapped in a Flatpak with tight permissions:
  - network on
  - downloads only through the file portal
  - no `--filesystem=home`
  - X11, which the JDK needs to draw (`--socket=x11 --share=ipc`); the app runs on XWayland
  - screenshots go to `~/Pictures/tyba` (`--filesystem=xdg-pictures/tyba:create`)

## Spike result, 2026-11-17 ([spikes/desktop-player-mpv/RESULT.md](../../spikes/desktop-player-mpv/RESULT.md))
**libmpv passes** inside `flatpak run`, embedded in the Compose window. It played separate A/V, DASH `.mpd`, live HLS and a podcast MP3 with A/V offset ≤ 0.05 s, and seek worked. That settles:
- **Binding:** mpv_kmp, with its locale bug worked around in `Main.kt`. A JNA fallback is modest work if the single-maintainer library stalls.
- **Embedding:** the render API in software mode, drawing into a Compose Canvas.
- **Bundle:**
  - mpv 0.42, libplacebo and libass are built as Flatpak modules.
  - FFmpeg comes from the runtime with codecs-extra.
  - Size: 56 MB bundle, 142 MB installed.
- **Separate streams from extensions are played as one `edl://` URL.** `audio-files` starts about 7 s out of sync.

The vlcj spike was stopped once libmpv passed. Its partial work is on `spike/player-vlc`: a libVLC 3.0.24 module, with live HLS failing.

Still open, to test on real hardware:
- hardware decoding and an OpenGL render path (the spike ran in software on a VM)
- 1080p CPU cost (4K in software took 1.1–1.3 cores and dropped frames)
- HiDPI and fractional scaling

## Alternatives
- **Flutter.** Its video story is good (media_kit), but Dart can't load code at runtime, and it's further from the extension model.
- **Qt/Kirigami.** It has the KDE look, but means C++/QML and rough edges on Android.
- **Two native UIs (Compose + GTK).** Rejected: consistency was preferred.

## Consequences
- The desktop app bundles a JVM: a larger install and about 200 MB of RAM.
- Desktop video in Compose has no official component. The spike proved the desktop player in software (DASH with separate A/V, HLS, MP3 inside a Flatpak); hardware decoding is still to test.

## Addendum 2026-11-17: player step
The player keeps the spike's software render path (libmpv render API into a Compose canvas) and joins separate A/V as an `edl://` URL. The one new permission is `--filesystem=xdg-pictures/tyba:create`, for screenshots.

## Addendum 2026-11-17: downloads step
- Downloads can move to `~/Videos/tyba` through a static `--filesystem=xdg-videos/tyba:create`, not the FileChooser portal: a fixed folder is simpler and keeps the sandbox as tight as the screenshot folder.
- The ffmpeg CLI from the runtime remuxes downloads with stream copy (separate A/V into Matroska, HLS/DASH manifests).
- yt-dlp stays out: it needs `--talk-name=org.freedesktop.Flatpak`, which escapes the sandbox. A later ADR can revisit it.

## Addendum 2026-11-18: theme
- materialkolor (MIT) generates a Material 3 scheme from a seed colour, for the Linux accent.
- The desktop reads `org.freedesktop.appearance` (`accent-color`, `color-scheme`) from the xdg-desktop-portal Settings interface by running `gdbus` from the runtime: no DBus library and no new Flatpak permission (the portal is reachable from every sandbox).
