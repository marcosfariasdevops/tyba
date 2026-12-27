#!/bin/sh
# why: the pre-push checks read the checked-out tree, so they run only when a pushed branch is at HEAD (#685)
# Usage: sh scripts/dev/tests/pre-push-test.sh
. "$(dirname "$0")/lib.sh"
hook=$scripts/hooks/pre-push
zero=0000000000000000000000000000000000000000

git init -q -b dev "$tmp/r"
cd "$tmp/r"
git config commit.gpgsign false
git config core.hooksPath /dev/null
mkdir -p scripts/check
printf 'echo ran-fast\n' > scripts/check/fast.sh
git add -A
git commit -q -m "chore: one"
other=$(git rev-parse HEAD)
git commit -q --allow-empty -m "chore: two"
head=$(git rev-parse HEAD)

# push <local ref> <local sha>: what the hook prints for that one ref
push() { echo "$1 $2 refs/heads/x $zero" | TYBA_PUSH_COMPILE=0 sh "$hook" 2>&1; }

expect "the checked-out branch is checked" has "$(push refs/heads/dev "$head")" ran-fast
expect "HEAD pushed by name is checked" has "$(push HEAD "$head")" ran-fast
expect "another branch is not checked against this tree" ! has "$(push refs/heads/other "$other")" ran-fast
expect "another branch says why" has "$(push refs/heads/other "$other")" skipped
expect "a branch delete runs nothing" [ -z "$(push '(delete)' "$zero")" ]
expect "a tag push runs nothing" [ -z "$(push refs/tags/v1 "$head")" ]

finish_tests
