#!/bin/sh
# Renders every screen at phone/tablet/desktop sizes to build/shots/<size>/<screen>.png (headless, seeded data).
set -eu
cd "$(dirname "$0")/.."
# why: worktrees have no local.properties (gitignored), so Gradle needs the SDK path from the env.
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"
rc=0
./gradlew :desktop:shots || rc=$?
./gradlew --stop >/dev/null 2>&1 || true
pkill -f '[K]otlinCompileDaemon' || true
echo "shots: $(pwd)/build/shots"
exit $rc
