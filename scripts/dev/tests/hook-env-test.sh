#!/bin/sh
# why: a git hook exports GIT_DIR, and fast.sh runs these tests from the pre-push hook; a test that inherited it ran git init --bare
# on the repository it names and set core.bare and core.hooksPath there (#1022)
# Usage: sh scripts/dev/tests/hook-env-test.sh
. "$(dirname "$0")/lib.sh"
victim="$tmp/victim"
git init -q "$victim"
GIT_DIR="$victim/.git" sh "$scripts/dev/tests/start-test.sh" >/dev/null 2>&1 || true
expect "a test run under a hook's GIT_DIR leaves that repository a work tree" [ "$(git --git-dir="$victim/.git" config --get core.bare)" = false ]
expect "a test run under a hook's GIT_DIR leaves its hooks alone" [ -z "$(git --git-dir="$victim/.git" config --get core.hooksPath)" ]
finish_tests
