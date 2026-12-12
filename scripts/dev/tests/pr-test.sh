#!/bin/sh
# why: scripts/dev/pr.sh opens every pull request, so it must target dev as a draft and close the branch's issue (#695)
# Usage: sh scripts/dev/tests/pr-test.sh
. "$(dirname "$0")/lib.sh"
pr=$scripts/dev/pr.sh

# A branch with no pull request: pushed, and a draft into dev titled like its issue, closing it
new_repo
git switch -q -c feat/21-thing
git commit -q --allow-empty -m "feat: thing"
printf 'What changed.\n\nGenerated with a tool\n' > "$tmp/body.md"
gh_rule 0 'pr list *' "echo '[]'"
gh_rule 0 'issue view 21 *' "echo '{\"title\":\"feat(ui): a thing\"}'"
gh_rule 0 'pr create *' "cat \"\$(printf '%s' \"\$*\" | sed 's/.*--body-file //')\" > $FAKE_GH/body; echo https://github.com/o/r/pull/50" 
out=$(sh "$pr" --body-file "$tmp/body.md" 2> /dev/null) && code=0 || code=$?
expect "a new pull request exits 0" [ "$code" = 0 ]
expect "the branch is pushed" [ "$(git rev-parse origin/feat/21-thing 2> /dev/null)" = "$(git rev-parse HEAD)" ]
expect "the branch tracks its remote" [ "$(git rev-parse --abbrev-ref '@{upstream}')" = origin/feat/21-thing ]
expect "it opens a draft into dev with the issue's title" gh_called 'pr create --base dev --draft --title feat(ui): a thing --body-file *'
expect "the body closes the issue" [ "$(sed -n 1p "$FAKE_GH/body" 2> /dev/null)" = "Closes #21" ]
expect "the body keeps the text" has "$(cat "$FAKE_GH/body" 2> /dev/null)" "Generated with a tool"
expect "it prints the url" [ "$out" = https://github.com/o/r/pull/50 ]

# A body that already names the issue, and a given title
new_repo
git switch -q -c fix/22-x
git commit -q --allow-empty -m "fix: x"
printf 'Fixes #22\n\nGenerated with a tool\n' > "$tmp/body.md"
gh_rule 0 'pr list *' "echo '[]'"
gh_rule 0 'pr create *' "cat \"\$(printf '%s' \"\$*\" | sed 's/.*--body-file //')\" > $FAKE_GH/body; echo https://github.com/o/r/pull/51"
sh "$pr" --title "fix(x): given" --body-file "$tmp/body.md" > /dev/null 2>&1 && code=0 || code=$?
expect "a given title exits 0" [ "$code" = 0 ]
expect "a given title is used" gh_called 'pr create --base dev --draft --title fix(x): given *'
expect "no issue title is read" ! gh_called 'issue view*'
expect "a body that names the issue is kept" [ "$(sed -n 1p "$FAKE_GH/body" 2> /dev/null)" = "Fixes #22" ]

# A branch that has a pull request: only pushed
new_repo
git switch -q -c feat/23-y
git commit -q --allow-empty -m "feat: y"
gh_rule 0 'pr list *' "echo '[{\"number\":52,\"url\":\"https://github.com/o/r/pull/52\"}]'"
out=$(sh "$pr" 2> /dev/null) && code=0 || code=$?
expect "an existing pull request exits 0" [ "$code" = 0 ]
expect "an existing pull request is pushed to" [ "$(git rev-parse origin/feat/23-y 2> /dev/null)" = "$(git rev-parse HEAD)" ]
expect "no second pull request" ! gh_called 'pr create*'
expect "it prints the existing url" [ "$out" = https://github.com/o/r/pull/52 ]

# No body for a new pull request, or a branch with no issue number: nothing is pushed
new_repo
git switch -q -c feat/24-z
gh_rule 0 'pr list *' "echo '[]'"
sh "$pr" > /dev/null 2>&1 && code=0 || code=$?
expect "a new pull request needs a body" [ "$code" = 1 ]
expect "nothing pushed without a body" ! git rev-parse -q --verify origin/feat/24-z
git switch -q dev
sh "$pr" --body-file "$tmp/body.md" > /dev/null 2>&1 && code=0 || code=$?
expect "dev is refused" [ "$code" = 1 ]

finish_tests
