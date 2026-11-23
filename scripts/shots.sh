#!/bin/sh
# Renders every screen (or those matching $1, a glob like feed-*) at phone/tablet/desktop sizes to build/shots/<size>/<screen>.png (headless, seeded data).
set -eu
cd "$(dirname "$0")/.."
# why: worktrees have no local.properties (gitignored), so Gradle needs the SDK path from the env.
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"
rc=0
./gradlew :desktopApp:shots ${1:+-Pshots="$1"} || rc=$?
pkill -f '[K]otlinCompileDaemon' || true
echo "shots: $(pwd)/build/shots"
exit $rc
