# 0001: One Kotlin and Compose Multiplatform app for Android, Linux, Windows and macOS

Status: accepted

## Context
The app has to run on Android and Linux, and must not be Electron or a web app. One consistent UI is preferred over per-platform looks. Windows and macOS are reachable at little cost because the desktop app is plain Compose for Desktop on the JVM, whose documented packaging is `jpackage` through `nativeDistributions`, run on each target OS.

## Decision
- One Compose Multiplatform UI in Material 3 for Android and the JVM desktop; no per-platform look.
- Desktop and the iOS prototype play through libmpv, Android through Media3.
- Linux ships as a sandboxed Flatpak for x64 and arm64, with the narrowest permissions; tools that would escape the sandbox stay out. An unsandboxed AppImage with its own libmpv serves systems without Flatpak.
- Windows and macOS ship as Compose Multiplatform `nativeDistributions` packages (`jpackage`): an MSI, and a DMG each for Apple silicon and Intel, each built on a runner of its own OS. They are unsigned until signing certificates exist, and the release notes say so.
- Android 10 is the minimum, for TLS 1.3 in device sync.
- One JDK line, 25, everywhere: a pinned Temurin build for Gradle in CI and for the Windows and macOS runtimes.

Libraries, flags, permissions and package formats are in [docs/platforms.md](../platforms.md).

## Alternatives
- **Flutter:** good video (media_kit), but Dart cannot load code at runtime, which the extension model needs.
- **Qt/Kirigami:** the KDE look, but C++/QML and rough edges on Android.
- **Two native UIs (Compose and GTK):** rejected for consistency.
- **JetBrains Runtime with WLToolkit (native Wayland):** needs a patched Skiko and an EGL libmpv path. Revisit when Skiko supports it on the JVM.
- **libVLC on desktop:** fails live HLS.
- **Portable Windows and macOS packages built on Linux without `jpackage`:** one runner for every package, but hand-written launchers and MSI outside Compose's documented path; replaced by `nativeDistributions`.
- **BouncyCastle TLS 1.3 on Android 8 and 9:** a second TLS stack for old devices only.

## Consequences
- The desktop app bundles a JVM: a bigger install and more RAM.
- Building needs the pinned JDK. Under XWayland fractional scaling can blur.
- A release needs Windows and macOS runners beside the Linux ones.
- The AppImage's libmpv and FFmpeg builds need updating by hand.
- Unsigned Windows and macOS packages make the system warn on first open; macOS playback needs the user's Homebrew mpv.
- Android 8 and 9 get no updates. Windows- and macOS-only code is not checked on real systems for each release.
- Hardware decoding, CPU cost and HiDPI with libmpv are verified only on real hardware.
