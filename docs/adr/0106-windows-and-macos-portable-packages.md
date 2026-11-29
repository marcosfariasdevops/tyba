# 0106: Windows and macOS ship as portable packages built on Linux

Status: accepted, 2026-11-27. Issue #305. Records what has shipped since 2026-11-18 (`scripts/package/portable.sh`); amends the PRD's "Out of v1: Windows, macOS".

## Context
The PRD named Android and the Linux Flatpak as the release targets and left Windows and macOS out of v1. The desktop app is plain Compose for Desktop on the JVM, so it runs on both with little platform code, and portable packages for both have been built since 2026-11-18. Every release is built on one Linux runner (Forgejo Actions), and `jpackage`, which makes MSI and DMG installers, runs only on its own OS.

## Decision
- Windows (x64) and macOS (Apple silicon and Intel, 11 or later) are release targets beside Android and Linux. The `v*` tag pipeline builds their packages with `scripts/package/portable.sh` and attaches them to the release.
- The packages are built on Linux, without `jpackage`: the app's release jars with the target's Skia, a runtime jlinked from the target's Temurin jmods and a launcher.
  - Windows gets a portable `.zip` and an `.msi` made from the same files with `wixl` (`scripts/package/msi.sh`), with libmpv and the WireGuard helper bundled, pinned by hash.
  - macOS gets a `.tar.gz` with `Tyba.app`. There is no portable libmpv build for macOS to bundle, so the player loads Homebrew's (`brew install mpv`).
- The packages are not signed or notarized, and there is no store and no in-app update on either.

## Consequences
- The system warns the first time either package opens; the README says so.
- macOS playback needs Homebrew's mpv, which the user installs.
- Platform code that only Windows or macOS runs (color correction's system settings, tray, notifications) is not checked on real systems for each release; STATE.md lists what is unverified.
