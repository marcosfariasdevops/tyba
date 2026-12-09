# tyba

English · [Português (Brasil)](README.pt-BR.md) · [简体中文](README.zh-CN.md)

One app for video, live, podcasts, comics and books. It has no sources of its own: they come from signed extensions: the official repo (your own servers and public-domain media) is pre-added, and you can add others. For Android, Linux, Windows and macOS, in Kotlin with Compose Multiplatform.

- One chronological feed of your subscriptions, with groups and filters, and no recommendation algorithm.
- A player with chapters, skip segments, a queue, background audio and picture-in-picture, and a comic and book reader.
- Downloads, and an optional archive of what you watch.
- Your devices sync with each other directly, with no server. No account and no telemetry.
- The interface is in English, Brazilian Portuguese and Simplified Chinese: it follows the system language, or pick one in Settings › Appearance & accessibility › App language.

## Install

Each release has a package for every platform:

| Platform | Package |
|---|---|
| Android 10+ | `tyba-<version>-android.apk`, or the APK for your device's ABI |
| Linux | `tyba-<version>-linux-x64.flatpak` (`flatpak install --user tyba-*.flatpak`) |
| Windows 10+ (x64) | an `.msi` installer, or a portable `.zip` |
| macOS 11+ | a `.tar.gz` with `Tyba.app`, for Apple silicon or Intel. Playback needs Homebrew's mpv: `brew install mpv` |

The Windows and macOS packages are not signed, so the system warns the first time you open them.

## Extensions

The official repo is already in Settings › Sources › Repositories; add others there. Or install one by hand under Install manually: a `.zip`, `.jar`, `.tar` or `.tar.gz` with `manifest.json` and the bundle `.js`, or both pasted. Manual installs are not signed and do not update ([ADR 0009](docs/adr/0009-manual-install.md)).

## Build

Needs JDK 25 and the Android SDK (`local.properties` with `sdk.dir`).

```sh
./gradlew :desktopApp:run             # desktop app
./gradlew :androidApp:assembleDebug   # APK in androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh                 # build, install and run the Flatpak (--bundle writes build/tyba.flatpak)
sh scripts/package/portable.sh                # Windows and macOS packages in build/portable
```

The Flatpak needs `org.flatpak.Builder` and the `org.freedesktop.Platform//26.08` and `Sdk//26.08` runtimes. The Windows MSI needs `msitools` (`wixl`) and ImageMagick.

`./gradlew :harness:installDist` builds `tyba-harness`, which records and replays an extension's HTTP traffic and signs a repo's `index.json`.

## Documentation

The docs are in English.

- [PRD](docs/PRD.md): what the app does and what it leaves out.
- [ADRs](docs/adr/README.md): each decision and why it was made.
- [Architecture](ARCHITECTURE.md): the modules and how data moves between them.
- [State](STATE.md): what is missing and the known limits.
- [Glossary](GLOSSARY.md): the words the code and the docs use.
- [AGENTS.md](AGENTS.md): how to work on the repo (branches, checks, releases).
- [Contributing](CONTRIBUTING.md), the [Code of Conduct](CODE_OF_CONDUCT.md) and the [security policy](SECURITY.md): report a vulnerability privately, never in a public issue.

License: GPL-3.0. The extension API is Apache-2.0.
