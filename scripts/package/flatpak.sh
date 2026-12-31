#!/bin/sh
# Builds the desktop app image, wraps it in the Flatpak (building libmpv), installs it user-level and runs it.
# Usage: sh scripts/package/flatpak.sh [--fast] [--no-run | --bundle]   (--bundle also writes build/tyba.flatpak)
# --fast skips ProGuard (about 2 minutes) for a local test; the app is the same code, its jars unshrunk.
set -eu
cd "$(dirname "$0")/../.."
APP=io.gitlab.marcosfariasdev.tyba
export PATH="$HOME/.local/bin:$PATH"
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$HOME/.local/bin/java")")")}"
# why: one flatpak-builder cache for every worktree, so libass, libplacebo and mpv build once and not again in each new worktree
STATE=${TYBA_FLATPAK_STATE:-${XDG_CACHE_HOME:-$HOME/.cache}/tyba/flatpak-builder}

# why: only packaging builds carry the release version; every other build is 0.0.0-dev
VERSION=$(sh scripts/release/version.sh)

FAST=
[ "${1:-}" = --fast ] && { FAST=1; shift; }
if [ -n "$FAST" ] && [ "${1:-}" = --bundle ]; then echo "--bundle is what ships, so it keeps ProGuard: drop --fast" >&2; exit 2; fi
if [ -n "$FAST" ]; then
  ./gradlew -PappVersion="$VERSION" :app:desktopApp:createDistributable
  DIST=app/desktopApp/build/compose/binaries/main/app/tyba
else
  ./gradlew -PappVersion="$VERSION" :app:desktopApp:createReleaseDistributable
  DIST=app/desktopApp/build/compose/binaries/main-release/app/tyba
fi
# why: the manifest reads the app from one place; hard links make the copy instant
rm -rf build/flatpak-input && mkdir -p build/flatpak-input && cp -al "$DIST" build/flatpak-input/tyba
mkdir -p build/release "$STATE" && sh scripts/package/metainfo.sh > build/release/$APP.metainfo.xml
# why: two worktrees building at once would share the cache's build directories
# why: CI sets FLATPAK_BUILDER=flatpak-builder, since the Flathub builder app reaches flatpak through a portal its container lacks
flock "$STATE.lock" ${FLATPAK_BUILDER:-flatpak run --user org.flatpak.Builder} --user --install-deps-from=flathub --force-clean --install --repo=build/repo \
  --state-dir="$STATE" build/flatpak-app "packaging/flatpak/$APP.yml"
case "${1:-}" in
  --bundle) flatpak build-bundle --runtime-repo=https://dl.flathub.org/repo/flathub.flatpakrepo build/repo build/tyba.flatpak "$APP" ;;
  --no-run) ;;
  *) flatpak run --user "$APP" ;;
esac
