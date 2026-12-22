# desktopApp

Rules for work in the desktop shell; the root `AGENTS.md` still applies.

- Only what is desktop-specific lives here: the window frame, the libmpv player engine, the tray, notifications, picture-in-picture and packaging (with `packaging/` and `scripts/package/`). A plain `kotlin("jvm")` module with `src/main` and `src/test`, package `io.gitlab.marcosfariasdev.tyba.desktop`.
- What differs from Android in the shared graph comes from `desktopModule` (`DesktopModule.kt`), which `Main.kt` loads with `sharedLogicModules` and `uiModule`.
- Run: `./gradlew :desktopApp:run` needs `libmpv`, so playback is tested in the Flatpak of a GitHub release (`sh scripts/package/flatpak.sh` builds it in the release workflow; agents do not run it to hand work over), and offscreen UI checks go through `.agents/skills/verify-tyba`.
- UI iteration with Compose Hot Reload (UI edits apply to the running window, no libmpv needed to see them): `sh scripts/dev/hot.sh start <name>` opens the app on a throwaway data dir with the journey's fixture library, `tyba-gradle :desktopApp:reload` applies an edit, `sh scripts/dev/hot.sh stop <name>` closes it and deletes the data. Never run `:desktopApp:hotRun` bare: it opens the user's own library. Linux only. Development only: packaging and the Flatpak do not use it.
- Windows MSI or macOS DMG: `./gradlew :desktopApp:packageReleaseDistributionForCurrentOS` on that OS (Compose `nativeDistributions`, to `desktopApp/build/compose/binaries/main-release`). A change here also builds them in CI (`.github/workflows/desktop.yml`).
- How it behaves: [player pipeline](../docs/player.md#pipeline) and [docs/platforms.md](../docs/platforms.md#build-details); Flatpak manifest rules in `.agents/skills/flatpak-compliance`.
