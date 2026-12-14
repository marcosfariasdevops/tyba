#!/bin/sh
# Runs the type-resolved detekt tasks of the modules a branch touches (the static= line of scripts/ci/affected.sh) through tyba-gradle,
# on request only: it compiles first and holds both daemons, so no hook runs it (#1022). CI runs detekt again.
# Usage: sh scripts/check/detekt.sh [<base ref>]   (default base: origin/dev)
set -eu
cd "$(git rev-parse --show-toplevel)"
ref=${1:-origin/dev}
base=$(git merge-base "$ref" HEAD) || { echo "$(basename "$0"): no merge base with $ref; run git fetch origin, or pass a base ref" >&2; exit 1; }
command -v tyba-gradle >/dev/null || { echo "$(basename "$0"): tyba-gradle is not on PATH; run sh scripts/dev/setup.sh (CI still runs it)" >&2; exit 1; }
# why: the working tree against the merge base, so what a push carries is compiled, plus any edit not committed yet
tasks=$(sh scripts/ci/affected.sh "$base" | sed -n 's/^static=//p')
[ -n "$tasks" ] || { echo "detekt.sh: nothing Gradle reads changed"; exit 0; }
echo "detekt.sh: $tasks"
log=$(mktemp --suffix=.log)
# shellcheck disable=SC2086 # one argument per task; task paths hold no spaces
if tyba-gradle --console=plain $tasks >"$log" 2>&1; then
    rm -f "$log"
    echo "detekt.sh: passed"
    exit 0
fi
grep -E '^(e|w): |FAILED|What went wrong|^/.*\.kt:[0-9]+' "$log" | head -40 >&2 || true
echo "detekt.sh failed; the whole log is $log" >&2
exit 1
