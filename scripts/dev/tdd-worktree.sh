#!/bin/sh
# Makes a worktree for one step of TDD in which the other side does not exist on disk, whichever tool the agent is:
#   test-writer  has no implementation (src/*Main, src/main): it writes the failing tests from the behaviour and interface it was given
#   implementer  has no tests (src/*Test, src/test, *Test.kt, *_test.go, testing/): it writes the code from the behaviour and the CI output
# CI is the only gate, so neither needs the other side to run anything locally.
# Usage: sh scripts/dev/tdd-worktree.sh test-writer|implementer <branch> [<path>]
#   An existing branch is checked out; a new one starts at origin/dev. The path defaults to ../tyba.worktrees/tdd-<role>-<branch>.
#   Remove it with: git worktree remove <path>
set -eu
cd "$(git rev-parse --show-toplevel)"
role=${1:?usage: tdd-worktree.sh test-writer|implementer <branch> [<path>]}
branch=${2:?usage: tdd-worktree.sh test-writer|implementer <branch> [<path>]}
path=${3:-../tyba.worktrees/tdd-$role-$(printf '%s' "$branch" | tr / -)}

# why: last match wins in a sparse-checkout file, so the hidden patterns come after /* and the module that both sides share comes back last
case $role in
  test-writer) hide='!**/src/*Main/ !**/src/main/'; show='/testing/**' ;;
  implementer) hide='!**/src/*Test/ !**/src/test/ !*Test.kt !*_test.go !/testing/'; show='' ;;
  *) echo "role must be test-writer or implementer, not $role" >&2; exit 1 ;;
esac

if git show-ref --verify --quiet "refs/heads/$branch"; then
  git worktree add "$path" "$branch"
else
  git fetch -q origin dev
  git worktree add -b "$branch" "$path" origin/dev
fi
[ ! -f local.properties ] || cp local.properties "$path/"
# shellcheck disable=SC2086
git -C "$path" sparse-checkout set --no-cone '/*' $hide $show
echo "$path: $role worktree on $branch"
