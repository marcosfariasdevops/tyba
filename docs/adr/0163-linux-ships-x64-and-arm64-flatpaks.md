# 0163: Linux ships x64 and arm64 Flatpaks

Status: accepted, 2026-12-11. Issue #624. Amends [0106](0106-windows-and-macos-portable-packages.md) (the Linux package is no longer x64 only) and [0146](0146-github-is-the-only-forge.md) (the release's Flatpak job is a matrix).

## Context
Linux shipped only `tyba-<version>-linux-x64.flatpak`, because the release once ran on one x64 runner on the developer's machine. On GitHub, `ubuntu-24.04-arm` runners (4 vCPU, 16 GB) are free for a public repository, and the Flatpak manifest already pins an aarch64 source for every binary it downloads (wireproxy); libass, libplacebo and libmpv build from source.

## Decision
- **The release's `flatpak` job is a matrix** of `ubuntu-24.04` (x64) and `ubuntu-24.04-arm` (arm64), with the same Fedora 45 container and the same steps, which live in the composite action `.github/actions/flatpak`. The container digest is a multi-arch index, so each runner pulls its own architecture and nothing is pinned twice. The assets are `tyba-<version>-linux-x64.flatpak` and `tyba-<version>-linux-arm64.flatpak`. `fail-fast` is off, so one architecture failing does not cancel the other and a rerun of the failed job uploads its file alone.
- **The two jobs and `packages` upload to one release without racing**: `scripts/release/github.sh` makes the release when there is none and views it when another job made it first, and each job uploads files of its own names.
- **The nightly builds the arm64 Flatpak** in `flatpak-arm64`, when `androidApp` or `desktopApp` changed since it last passed (always by hand), with its own state so the x64 `release-builds` job passing does not mark it. Run by hand, it also keeps the bundle for seven days, to install on a real aarch64 machine before a release.
- **Same reproducibility as x64**: actions by commit SHA, the image by digest, sources and binaries by sha256. The Android SDK of `scripts/ci/android-sdk.sh` is the same pinned download on both architectures.
- **No pull request job**: `ci.yml` builds no package for x64 either.

## Consequences
- About 12 more runner-minutes per release and nightly build, in parallel with the x64 job and `packages` (the critical path), so no more wall time.
- The arm64 bundle is built, not run, in CI: it needs a manual check on real aarch64 hardware (install, open, play a video) before it is called supported.
- A change to the manifest or the shared steps has to build on both architectures; the nightly catches an arm64-only break before a release does.

## Alternatives
- Cross-build arm64 on the x64 runner under QEMU: several times slower, and it needs a binfmt setup the free arm64 runner makes unnecessary.
- A pull request job for arm64: ADR 0123 keeps packages out of the pull request gate.
