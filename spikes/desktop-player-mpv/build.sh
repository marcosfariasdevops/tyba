#!/bin/sh
# Builds the Compose app image, wraps it in the Flatpak (building libmpv), runs all spike cases, collects evidence.
# Usage: ./build.sh [case-prefix ...]   e.g. ./build.sh 1a 2
set -eu
cd "$(dirname "$0")"
APP=io.gitlab.marcosfariasdev.tyba.spike.mpv
FEED=https://feeds.npr.org/510289/podcast.xml
export PATH="$HOME/.local/bin:$PATH"
export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$HOME/.local/bin/java")")")"

gradle --no-daemon -q createDistributable
flatpak run --user org.flatpak.Builder --user --force-clean --install --repo=build/repo \
  --state-dir=build/.flatpak-builder build/flatpak-app "flatpak/$APP.yml"
flatpak build-bundle --runtime-repo=https://dl.flathub.org/repo/flathub.flatpakrepo build/repo build/tyba-spike-mpv.flatpak "$APP"

PODCAST_URL=$(curl -sL "$FEED" | grep -o '<enclosure[^>]*url="[^"]*"' | head -1 | sed 's/.*url="//; s/"$//; s/&amp;/\&/g')
OUT="$HOME/.var/app/$APP/data/tyba-spike"
rm -rf "$OUT" evidence; mkdir -p evidence "$OUT"
# Host-side window capture: the app drops <case>.shot-request files; grab the app's X window by title.
( while :; do for r in "$OUT"/*.shot-request; do [ -e "$r" ] || continue; n=$(basename "$r" .shot-request)
    import -window "tyba spike: libmpv" "evidence/$n-window.png" 2>/dev/null; rm -f "$r"; done; sleep 0.3; done ) &
shooter=$!
status=0
timeout 400 flatpak run --user --env=PODCAST_URL="$PODCAST_URL" "$APP" "$@" > evidence/run.log 2>&1 || status=$?
kill $shooter
cp "$OUT"/*.png evidence/ 2>/dev/null || true
grep -E 'SPIKE (libmpv|VERDICT|RESULT)' evidence/run.log
echo "bundle: $(du -h build/tyba-spike-mpv.flatpak | cut -f1)  installed: $(du -sh "$(flatpak info --user --show-location "$APP")/files" | cut -f1)"
exit $status
