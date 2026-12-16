#!/bin/sh
# why: the SessionStart hook tells each new session what merged work is left on disk, and must never list work that is not merged (#696)
# Usage: sh scripts/dev/tests/session-start-test.sh
. "$(dirname "$0")/lib.sh"
hook=$(cd "$scripts/.." && pwd)/.claude/hooks/session-start.sh

# Nothing left: no output at all
new_repo
git branch feat/1-never-pushed
out=$(sh "$hook" 2>&1) && code=0 || code=$?
expect "nothing left exits 0" [ "$code" = 0 ]
expect "nothing left prints nothing" [ -z "$out" ]

# A merged branch whose remote branch is gone, in a worktree, and one without: both listed, with the command that removes them
merged_branch feat/2-done "$tmp/wt"
git push -q origin --delete feat/2-done
merged_branch feat/3-done
git push -q origin --delete feat/3-done
git branch feat/4-unmerged dev && git push -q -u origin feat/4-unmerged
git commit -q --allow-empty -m "chore: unmerged" && git branch -f feat/4-unmerged HEAD && git reset -q --hard HEAD~1
git push -q -f origin feat/4-unmerged && git push -q origin --delete feat/4-unmerged
git fetch -q --prune
out=$(cd "$tmp/wt" && sh "$hook" 2>&1) && code=0 || code=$?
expect "leftovers exit 0" [ "$code" = 0 ]
expect "a merged branch in a worktree is listed with it" has "$out" "feat/2-done (worktree $tmp/wt)"
expect "a merged branch is listed" has "$out" "feat/3-done"
expect "an unmerged branch is not listed" ! has "$out" "feat/4-unmerged"
expect "a branch never pushed is not listed" ! has "$out" "feat/1-never-pushed"
expect "it names the clean-up command" has "$out" "sh scripts/dev/finish.sh --sweep"
expect "it changes nothing" git show-ref --verify --quiet refs/heads/feat/2-done
expect "it asks no forge" [ ! -s "$FAKE_GH/calls" ]

# Outside a repository: silent
out=$(cd / && sh "$hook" 2>&1) && code=0 || code=$?
expect "outside a repository exits 0" [ "$code" = 0 ]
expect "outside a repository prints nothing" [ -z "$out" ]

finish_tests
