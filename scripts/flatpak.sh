#!/bin/sh
# Builds the desktop app image, wraps it in the Flatpak (building libmpv), installs it user-level and runs it.
# Usage: sh scripts/flatpak.sh [--no-run | --bundle]   (--bundle also writes build/tyba.flatpak)
set -eu
cd "$(dirname "$0")/.."
APP=io.gitlab.marcosfariasdev.tyba
export PATH="$HOME/.local/bin:$PATH"
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$HOME/.local/bin/java")")")}"

./gradlew :desktopApp:createReleaseDistributable
mkdir -p build/release && sh scripts/metainfo.sh > build/release/$APP.metainfo.xml
# why: CI sets FLATPAK_BUILDER=flatpak-builder, since the Flathub builder app reaches flatpak through a portal its container lacks
${FLATPAK_BUILDER:-flatpak run --user org.flatpak.Builder} --user --install-deps-from=flathub --force-clean --install --repo=build/repo \
  --state-dir=build/.flatpak-builder build/flatpak-app "packaging/flatpak/$APP.yml"
case "${1:-}" in
  --bundle) flatpak build-bundle --runtime-repo=https://dl.flathub.org/repo/flathub.flatpakrepo build/repo build/tyba.flatpak "$APP" ;;
  --no-run) ;;
  *) flatpak run --user "$APP" ;;
esac
