# desktopApp

Rules for work in the desktop shell; the root `AGENTS.md` still applies.

- Only what is desktop-specific lives here: the window frame, the libmpv player engine, the tray, notifications, picture-in-picture and packaging (with `packaging/` and `scripts/package/`). A plain `kotlin("jvm")` module with `src/main` and `src/test`, package `io.gitlab.marcosfariasdev.tyba.desktop`.
- What differs from Android in the shared graph comes from `desktopModule` (`DesktopModule.kt`), which `Main.kt` loads with `sharedLogicModules` and `uiModule`.
- Run: `./gradlew :desktopApp:run` needs `libmpv`, so playback is tested in the Flatpak of a GitHub release (`sh scripts/package/flatpak.sh` builds it in the release workflow; agents do not run it to hand work over), and offscreen UI checks go through `.agents/skills/verify-tyba`.
- UI iteration with Compose Hot Reload (UI edits apply to the running window, no libmpv needed to see them): `./gradlew :desktopApp:hotRun --mainClass io.gitlab.marcosfariasdev.tyba.desktop.MainKt`, then `./gradlew :desktopApp:reload` or auto-reload from the IDE. Development only: packaging and the Flatpak do not use it.
- Windows MSI or macOS DMG: `./gradlew :desktopApp:packageReleaseDistributionForCurrentOS` on that OS (Compose `nativeDistributions`, to `desktopApp/build/compose/binaries/main-release`). CI builds them (`.github/workflows/desktop.yml`) when the packaging changes and every night from `dev`, not for a Kotlin change alone; for one that could break a package (a new JDK module, reflection, a native library) run `gh workflow run desktop.yml --ref <branch>` and read [what no job catches](../docs/testing.md#desktop-packages).
- How it behaves: [player pipeline](../docs/player.md#pipeline) and [docs/platforms.md](../docs/platforms.md#build-details); Flatpak manifest rules in `.agents/skills/flatpak-compliance`.
