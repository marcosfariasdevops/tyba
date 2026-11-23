# tyba

English · [Português (Brasil)](README.pt-BR.md) · [简体中文](README.zh-CN.md)

A content aggregator for video, live and podcasts. Sources come from external, signed extensions. Android and Linux (Flatpak), Kotlin with Compose Multiplatform.

The interface is in English, Brazilian Portuguese and Simplified Chinese: it follows the system language, or pick one in Settings › Language.

Extensions come from a repo you add in Settings › Extensions, or by hand under Install manually: a `.zip`, `.jar`, `.tar` or `.tar.gz` with `manifest.json` and the bundle `.js`, or both pasted. Manual installs are not signed and do not update ([ADR 0009](docs/adr/0009-manual-install.md)).

Design: [docs/PRD.md](docs/PRD.md), decisions in [docs/adr/](docs/adr/). License: GPL-3.0 (the extension API is Apache-2.0).

## Build

Prereqs: JDK 25, the Android SDK (`local.properties` with `sdk.dir`, platform 37 and build-tools 36), and for the Flatpak `org.flatpak.Builder` plus the `org.freedesktop.Platform//26.08` and `Sdk//26.08` runtimes. The Windows MSI needs `msitools` (`wixl`) and ImageMagick.

```sh
./gradlew :androidApp:assembleDebug   # APK in androidApp/build/outputs/apk/debug
./gradlew :desktopApp:run             # desktop app
sh scripts/flatpak.sh              # build, install and run the Flatpak (--bundle writes build/tyba.flatpak)
sh scripts/portable.sh windows-x64 # Windows zip and MSI in build/portable
```

`sh scripts/check.sh` runs the unit tests and lint.

`./gradlew :harness:installDist` builds `harness/build/install/tyba-harness/bin/tyba-harness`, which records and replays extension HTTP traffic and signs a repo `index.json` (`tyba-harness` with no arguments prints usage).
