#!/bin/sh
# Runs one journey file against the real App (offscreen, seeded library) and leaves the evidence in build/verify/<run>/.
# Usage: [JOURNEY_JFR=1] journey.sh <file.journey> [run-name]     exit 0 = every step passed; transcript.txt says which line failed otherwise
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
# why: CI shares the machine; tyba-gradle waits for a running CI job and queues behind other agents' builds on the lock
# why: JOURNEY_JFR=1 records the run with JFR into $out/journey.jfr (jfr view hot-methods, allocation-by-class)
jfr=false
[ -z "${JOURNEY_JFR:-}" ] || jfr=true
# why: the run's values go in a request file, not -P properties, which key the configuration cache and made every journey reconfigure
# (#1243). The request is one file per worktree, so a lock holds it from the write until the journey has read it and ended: journeys in
# one worktree run one after another (tyba-gradle already queues them), never on each other's request
mkdir -p build/verify
exec 8>build/verify/journey.lock
flock 8
printf 'file=%s\nout=%s\njfr=%s\n' "$journey" "$out" "$jfr" > build/verify/journey-request.properties
sh scripts/dev/tyba-gradle :app:desktopApp:journey --console=plain > "$out/gradle.log" 2>&1 || rc=$?
flock -u 8
cat "$out/transcript.txt" 2>/dev/null || { echo "no transcript: the journey never started, see $out/gradle.log"; tail -30 "$out/gradle.log"; rc=1; }
echo "evidence: $out"
exit $rc
