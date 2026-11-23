#!/bin/sh
# Runs one journey file against the real App (offscreen, seeded library) and leaves the evidence in build/verify/<run>/.
# Usage: journey.sh <file.journey> [run-name]     exit 0 = every step passed; transcript.txt says which line failed otherwise
set -eu
[ $# -ge 1 ] || { echo "usage: journey.sh <file.journey> [run-name]" >&2; exit 2; }
root="$(cd "$(dirname "$0")/../../../.." && pwd)"
journey="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
[ -f "$journey" ] || { echo "no journey file: $1" >&2; exit 2; }
run="${2:-$(basename "$journey" .journey)-$(date +%Y%m%d-%H%M%S)}"
out="$root/build/verify/$run"
mkdir -p "$out"
cp "$journey" "$out/journey.txt"
cd "$root"
# why: worktrees have no local.properties (gitignored), so Gradle needs the SDK path from the env
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"
rc=0
# why: the machine holds about two Gradle builds at once; the lock queues this one behind other agents' builds
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:journey -Pjourney="$journey" -PjourneyOut="$out" --console=plain > "$out/gradle.log" 2>&1 || rc=$?
cat "$out/transcript.txt" 2>/dev/null || { echo "no transcript: the journey never started, see $out/gradle.log"; tail -30 "$out/gradle.log"; }
echo "evidence: $out"
exit $rc
