# 0001: One Kotlin and Compose Multiplatform app for Android, Linux, Windows and macOS

Status: accepted

## Context
The app has to run on Android and Linux, and must not be Electron or a web app. One consistent UI is preferred over per-platform looks. Windows and macOS are reachable at little cost because the desktop app is plain Compose for Desktop on the JVM. Every release is built on one Linux runner, and `jpackage` only builds installers for its own OS.

## Decision
- **UI:** one Compose Multiplatform UI (Android and JVM desktop) in Material 3, adaptive. Libraries are chosen in `gradle/libs.versions.toml`: Room, Coil, JetBrains navigation, DataStore, WorkManager (Android downloads), Ktor (HTTP and the extension allowlist enforcement point), quickjs-kt (extensions), Media3 on Android.
- **Desktop player:** libmpv through mpv_kmp, using the render API in software mode into a Compose canvas. Separate audio and video streams from an extension are joined as one `edl://` URL, because `audio-files` starts about 7 s out of sync.
- **JDK:** Temurin 25 everywhere (toolchains, CI images, Flatpak job, portable runtimes). Every launcher passes `-XX:+UseCompactObjectHeaders`. The Flatpak launcher (`packaging/flatpak/tyba.sh`) trains an AOT cache in the first session of at least 20 s and uses it afterwards; it cannot use the one-step `-XX:AOTCacheOutput` because `jpackage` strips `bin/java`.
- **Linux:** a Flatpak on `org.gnome.Platform` with tight permissions: network, PulseAudio, DRI, X11 with shared IPC (AWT draws only through X11, so the app runs on XWayland), `xdg-pictures/tyba` for screenshots and `xdg-videos/tyba` for downloads, read-only `xdg-config/kwinrc` (ADR 0013), and notification and tray bus names. No `--filesystem=home`. FFmpeg and its CLI come from the runtime and remux downloads with stream copy. yt-dlp stays out, because it needs `--talk-name=org.freedesktop.Flatpak`, which escapes the sandbox. mpv, libplacebo and libass are built as Flatpak modules.
- **Android:** minimum API 29 (Android 10), so every device-sync socket can enforce TLS 1.3 (`TLSv1.3` only, see `sharedLogic/src/commonMain/kotlin/sync/Identity.kt`).
- **Windows and macOS:** portable packages built on Linux by `scripts/package/portable.sh` without `jpackage`: the release jars with the target's Skia, a runtime jlinked from the target's Temurin jmods, and a launcher. Windows gets a `.zip` and an `.msi` (`scripts/package/msi.sh`) with libmpv and the WireGuard helper bundled and pinned by hash. macOS gets a `.tar.gz` with `Tyba.app` that loads Homebrew's mpv. The packages are not signed or notarized, and have no store and no in-app update.
- **Theme:** materialkolor builds a Material 3 scheme from the Linux accent, read from the portal's `org.freedesktop.appearance` through `gdbus`, so no new permission is needed.

## Alternatives
- **Flutter:** good video (media_kit), but Dart cannot load code at runtime, which the extension model needs.
- **Qt/Kirigami:** the KDE look, but C++/QML and rough edges on Android.
- **Two native UIs (Compose and GTK):** rejected for consistency.
- **JetBrains Runtime with WLToolkit (native Wayland):** needs a patched Skiko and an EGL libmpv path. Revisit when Skiko supports WLToolkit on the JVM.
- **libVLC on desktop:** fails live HLS.
- **BouncyCastle TLS 1.3 on Android 8 and 9:** a second TLS stack of about 1.5 MB for old devices only.

## Consequences
- The desktop app bundles a JVM: a bigger install and about 200 MB of RAM.
- Building needs JDK 25. Under XWayland fractional scaling can blur.
- The system warns the first time an unsigned Windows or macOS package opens. macOS playback needs the user's Homebrew mpv.
- Android 8 and 9 get no updates. Platform code that only Windows or macOS runs is not checked on real systems for each release.
- Hardware decoding, 1080p CPU cost and HiDPI on the libmpv path are verified only on real hardware.
