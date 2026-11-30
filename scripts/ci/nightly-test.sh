#!/bin/sh
# why: nightly.sh decides which nightly jobs run, so a wrong answer silently drops fuzzing, PIT or the release builds; CI runs this (#459)
# Usage: sh scripts/ci/nightly-test.sh
set -eu
cd "$(dirname "$0")/../.."
failed=0
NIGHTLY_STATE=$(mktemp -d)
export NIGHTLY_STATE
trap 'rm -rf "$NIGHTLY_STATE"' EXIT

# expect <commit last passed, or "" for none> <commit now> <expected run= value> <module>...
expect() {
    rm -f "$NIGHTLY_STATE/job.sha"
    [ -z "$1" ] || echo "$1" > "$NIGHTLY_STATE/job.sha"
    head=$2 want=$3
    shift 3
    got=$(NIGHTLY_HEAD=$head sh scripts/ci/nightly.sh changed job "$@")
    if [ "$got" != "run=$want" ]; then
        printf 'FAIL last %s, now %s, modules %s\n  want: run=%s\n  got:  %s\n' "${1:-none}" "$head" "$*" "$want" "$got"
        failed=1
    fi
}

# 629680ae changes only sharedLogic's tests; fea53d28 changes only docs/build-performance.md
expect "" 629680ae true sharedLogic
expect 629680ae 629680ae false sharedLogic
expect 629680ae^ 629680ae true sharedLogic
expect fea53d28^ fea53d28 false sharedLogic
expect fea53d28^ fea53d28 false androidApp desktopApp
# why: androidApp depends on sharedLogic, so a sharedLogic change runs the release builds too
expect 629680ae^ 629680ae true androidApp desktopApp
expect 0000000000000000000000000000000000000000 629680ae true sharedLogic
NIGHTLY_FORCE=1 expect 629680ae 629680ae true sharedLogic

[ $failed = 0 ] && echo "nightly.sh: all cases pass"
exit $failed
