# Platforms

What Tyba runs on, how each build is made, and how the interface differs between them. Scope and the reasons: [PRD](PRD.md), [ADR 0106](adr/0106-windows-and-macos-portable-packages.md), [ADR 0076](adr/0076-shared-modules-are-jvm-and-android.md).

## Builds

| Platform | Needs | Architectures | Package | Player | Signed |
|---|---|---|---|---|---|
| Android | Android 10 (API 29) or later | arm64-v8a, armeabi-v7a, x86_64, x86 | `.apk`, universal or one per architecture | Media3 | Yes, with the key in a CI secret |
| Linux | Flatpak, runtime `org.freedesktop.Platform//26.08` | x64, arm64 | `.flatpak` bundle | libmpv, bundled | Not applicable |
| Windows | Windows 10 or later | x64 | `.msi` installer and portable `.zip` | libmpv, bundled | No |
| macOS | macOS 11 or later | Apple silicon (arm64), Intel (x64) | `.tar.gz` with `Tyba.app` | libmpv from Homebrew (`brew install mpv`) | No |

- Every package comes from the `v*` tag pipeline (`.github/workflows/release.yml`) and is attached to the GitHub release; nothing is built by hand.
- The Android APK and the Flatpak are built by their own jobs, the Flatpak once per architecture on its own runner ([ADR 0163](adr/0163-linux-ships-x64-and-arm64-flatpaks.md)). Windows and macOS are built on Linux by `scripts/package/portable.sh` without `jpackage`: the app's release jars with the target's Skia, a runtime made with `jlink` from the target's Temurin jmods, and a launcher. The Windows packages also carry libmpv and the WireGuard helper, pinned by hash.
- The desktop app runs on JDK 25 (the Temurin build named by `jdkBuild` in `desktopApp/build.gradle.kts`); building from source needs JDK 25 and the Android SDK ([README](../README.md)).
- Updates: Android through Obtainium or the GitHub release; Linux, Windows and macOS by installing the new package. There is no in-app update, no Flathub or F-Droid listing yet, and the extensions index is checked daily ([PRD](PRD.md)).
- Not supported: iOS and Android TV.

## Interface

The interface is one adaptive Material 3 UI written in Compose Multiplatform, the same on every platform. It does not take the look of the system: "native" here means not Electron or web. The shared modules (`sharedLogic`, `sharedUI`) target the JVM and Android only ([ADR 0076](adr/0076-shared-modules-are-jvm-and-android.md)).

| | Android | Desktop (Linux, Windows, macOS) |
|---|---|---|
| Design | Material 3 Adaptive | Material 3 Adaptive |
| Navigation | Bottom bar on phones and portrait tablets, rail on landscape tablets; Settings can pin either | Rail with a side panel |
| Input | Touch, with player gestures (fullscreen, brightness, volume, seek, speed, zoom) each switchable in Settings | Keyboard shortcuts for the app and the player, listed with `?` ([navigation](navigation.md)) |
| Shell | Activity, foreground services for sync and downloads, notifications, picture-in-picture | Own window frame, tray where the system has one, notifications |

Every size has the same three destinations: Feed, Library and Browse ([navigation](navigation.md)).

## Known limits

- The Windows and macOS packages are not signed or notarized, so the system warns the first time one opens.
- Windows and macOS run the same desktop app and are tested less than Android and Linux; [State](../STATE.md) lists what is unverified there.
- The Windows 10 minimum is a promise, not a check: the `.msi` and the launcher do not test the Windows version, and nothing here has been run on an older one.
- macOS playback needs Homebrew's mpv, because there is no portable libmpv build for macOS to bundle.
- On GNOME without a tray extension there is no tray, so minimizing when the window closes only minimizes it.
