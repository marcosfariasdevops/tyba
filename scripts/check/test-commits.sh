#!/bin/sh
# Fails when a commit with the type `test` changes anything but tests. A test commit is the red step of TDD: it holds tests and what
# only they need (fakes in :testing, goldens, coverage floors, benchmarks, verify journeys). The code that makes them pass goes in a
# later commit of another type (feat, fix, refactor, perf), so a reader can see the tests were written first and never bent to the code.
# Usage: sh scripts/check/test-commits.sh origin/dev..HEAD
set -eu
cd "$(dirname "$0")/../.."

# why: one pattern list, shared with scripts/dev/tdd-worktree.sh by hand: keep them equal
allowed='(^|/)src/[A-Za-z]*[Tt]est/|(^|/)src/test/|Test\.kt$|_test\.go$|(^|/)testing/|(^|/)tests?/|(^|/)test_[^/]*\.py$|^config/coverage/|^baselineprofile/|^\.agents/skills/verify-tyba/'

bad=0
for sha in $(git rev-list --no-merges "$1"); do
  printf '%s\n' "$(git log -1 --format=%s "$sha")" | grep -Eq '^test(\([^()]+\))?!?: ' || continue
  stray=$(git show --name-only --format= "$sha" | grep -Ev "$allowed" || true)
  [ -z "$stray" ] && continue
  echo "$(git log -1 --format='%h %s' "$sha") changes files that are not tests:"
  printf '%s\n' "$stray" | sed 's/^/    /'
  bad=1
done
[ "$bad" = 0 ] || {
  echo "A test(...) commit may hold only tests. Split it: keep the test files in the test commit and put the rest in a feat, fix, refactor or perf commit (git reset --soft, then commit the two groups apart). If the commit is not a test, change its type." >&2
  exit 1
}
