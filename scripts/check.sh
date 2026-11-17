#!/bin/sh
# Repo gate: unit tests + lint.
set -eu
cd "$(dirname "$0")/.."
# why: worktrees have no local.properties (gitignored), so Gradle needs the SDK path from the env.
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"
./gradlew check
