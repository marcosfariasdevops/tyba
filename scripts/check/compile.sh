#!/bin/sh
# Compiles the modules a branch touches and the modules that depend on them, with the light gate's compile tasks (the compile= line of
# scripts/ci/affected.sh), through tyba-gradle, so a push does not spend a CI run on a compile error (#1022: 14 of the last 20 failed
# runs were one). The pre-push hook runs it after fast.sh; TYBA_PUSH_COMPILE=0 skips it there. CI compiles everything again.
# Usage: sh scripts/check/compile.sh [<base ref>]   (default base: origin/dev)
set -eu
cd "$(git rev-parse --show-toplevel)"
ref=${1:-origin/dev}
base=$(git merge-base "$ref" HEAD) || { echo "$(basename "$0"): no merge base with $ref; run git fetch origin, or pass a base ref" >&2; exit 1; }
command -v tyba-gradle >/dev/null || { echo "$(basename "$0"): tyba-gradle is not on PATH; run sh scripts/dev/setup.sh (CI still runs it)" >&2; exit 1; }
# why: the working tree against the merge base, so what a push carries is compiled, plus any edit not committed yet
tasks=$(sh scripts/ci/affected.sh "$base" | sed -n 's/^compile=//p')
[ -n "$tasks" ] || { echo "compile.sh: nothing Gradle reads changed"; exit 0; }
echo "compile.sh: $tasks"
log=$(mktemp --suffix=.log)
# shellcheck disable=SC2086 # one argument per task; task paths hold no spaces
if tyba-gradle --console=plain $tasks >"$log" 2>&1; then
    rm -f "$log"
    echo "compile.sh: passed"
    exit 0
fi
grep -E '^(e|w): |FAILED|What went wrong|^/.*\.kt:[0-9]+' "$log" | head -40 >&2 || true
echo "compile.sh failed; the whole log is $log" >&2
exit 1
