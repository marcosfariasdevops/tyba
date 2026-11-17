# tyba

A content aggregator for video, live and podcasts. Sources come from external, signed extensions. Android and Linux (Flatpak), Kotlin with Compose Multiplatform.

Design: [docs/PRD.md](docs/PRD.md), decisions in [docs/adr/](docs/adr/). License: GPL-3.0 (the extension API is Apache-2.0).

## Build

Prereqs: JDK 21, the Android SDK (`local.properties` with `sdk.dir`, platform 37 and build-tools 36), and for the Flatpak `org.flatpak.Builder` plus the `org.freedesktop.Platform//26.08` and `Sdk//26.08` runtimes.

```sh
./gradlew :android:assembleDebug   # APK in android/build/outputs/apk/debug
./gradlew :desktop:run             # desktop app
sh scripts/flatpak.sh              # build, install and run the Flatpak (--bundle writes build/tyba.flatpak)
```

`sh scripts/check.sh` runs the unit tests and lint.

`./gradlew :harness:installDist` builds `harness/build/install/tyba-harness/bin/tyba-harness`, which records and replays extension HTTP traffic and signs a repo `index.json` (`tyba-harness` with no arguments prints usage).
