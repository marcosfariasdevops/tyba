# 0001: Kotlin + Compose Multiplatform, Android and Linux

Status: accepted, 2026-11-17. The desktop player is pending the build-order step 1 spike.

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
  - Koin, Room, Coil 3, JetBrains navigation, DataStore
  - WorkManager (Android downloads)
  - Ktor (HTTP, also the allowlist enforcement point)
  - quickjs-kt (JS engine)
  - Media3 on Android
- Desktop player: libmpv (mpv_kmp, or JNA directly). vlcj/libVLC is the fallback.
- Desktop packaging: the jpackage app image wrapped in a Flatpak with tight permissions:
  - network on
  - downloads only through the file portal
  - no `--filesystem=home`

## Alternatives
- **Flutter.** Its video story is good (media_kit), but Dart can't load code at runtime, and it's further from the extension model. It stays the fallback if the desktop player spike fails.
- **Qt/Kirigami.** It has the KDE look, but means C++/QML and rough edges on Android.
- **Two native UIs (Compose + GTK).** Rejected: consistency was preferred.

## Consequences
- The desktop app bundles a JVM: a larger install and about 200 MB of RAM.
- Desktop video in Compose has no official component, so the spike must prove DASH with separate A/V, plus HLS, inside a Flatpak before any UI work.
