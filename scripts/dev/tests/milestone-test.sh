#!/bin/sh
# why: scripts/dev/milestone.sh makes the integration branches and opens the pull requests between them and dev (#964, ADR 0024)
# Usage: sh scripts/dev/tests/milestone-test.sh
. "$(dirname "$0")/lib.sh"
milestone=$scripts/dev/milestone.sh
printf 'Why.\n\nGenerated with a tool\n' > "$tmp/body.md"

# start: milestone/<m>-<slug> on origin from origin/dev, the slug from the title
new_repo
gh_rule 0 'api repos/{owner}/{repo}/milestones/10' "echo '{\"title\":\"KMP conventions\",\"state\":\"open\"}'"
out=$(sh "$milestone" start 10 --dry-run 2> /dev/null) && code=0 || code=$?
expect "start --dry-run exits 0" [ "$code" = 0 ]
expect "start --dry-run names the branch" [ "$out" = milestone/10-kmp-conventions ]
expect "start --dry-run pushes nothing" ! git ls-remote --exit-code --heads origin 'refs/heads/milestone/*'
out=$(sh "$milestone" start 10 2> /dev/null) && code=0 || code=$?
expect "start exits 0" [ "$code" = 0 ]
expect "start makes the branch at origin/dev" [ "$(git ls-remote --heads origin refs/heads/milestone/10-kmp-conventions | cut -f1)" = "$(git rev-parse origin/dev)" ]
: > "$FAKE_GH/calls"
out=$(sh "$milestone" start 10 2> /dev/null) && code=0 || code=$?
expect "start again exits 0" [ "$code" = 0 ]
expect "start again names the existing branch" [ "$out" = milestone/10-kmp-conventions ]
expect "start again asks GitHub nothing" [ ! -s "$FAKE_GH/calls" ]
gh_rule 0 'api repos/{owner}/{repo}/milestones/1' "echo '{\"title\":\"Done\",\"state\":\"closed\"}'"
sh "$milestone" start 1 > /dev/null 2>&1 && code=0 || code=$?
expect "milestone 1 is not taken for milestone/10, and a closed one starts nothing" [ "$code" = 1 ]

# sync and finish: pull requests between dev and the branch, never a second one
new_repo
git push -q origin dev:milestone/10-kmp-conventions
gh_rule 0 'pr list --head dev *' "echo '[]'"
gh_rule 0 'pr list --head milestone/10-kmp-conventions *' "echo '[{\"url\":\"https://github.com/o/r/pull/61\"}]'"
gh_rule 0 'pr create *' "echo https://github.com/o/r/pull/60"
sh "$milestone" sync 10 > /dev/null 2>&1 && code=0 || code=$?
expect "sync needs a body" [ "$code" = 1 ]
sh "$milestone" sync 10 --body-file "$tmp/body.md" --dry-run > /dev/null 2>&1 && code=0 || code=$?
expect "sync --dry-run exits 0" [ "$code" = 0 ]
expect "sync --dry-run opens nothing" ! gh_called 'pr create*'
out=$(sh "$milestone" sync 10 --body-file "$tmp/body.md" 2> /dev/null) && code=0 || code=$?
expect "sync exits 0" [ "$code" = 0 ]
expect "sync opens dev into the branch" gh_called 'pr create --base milestone/10-kmp-conventions --head dev --title chore(milestone): sync dev into milestone/10-kmp-conventions *'
expect "sync prints the url" [ "$out" = https://github.com/o/r/pull/60 ]
out=$(sh "$milestone" finish 10 2> /dev/null) && code=0 || code=$?
expect "finish with an open pull request exits 0" [ "$code" = 0 ]
expect "finish prints the open pull request" [ "$out" = https://github.com/o/r/pull/61 ]
expect "finish opens no second pull request" ! gh_called 'pr create --base dev *'
: > "$FAKE_GH/rules"
gh_rule 0 'pr list *' "echo '[]'"
gh_rule 0 'pr create *' "echo https://github.com/o/r/pull/62"
sh "$milestone" finish 10 --body-file "$tmp/body.md" > /dev/null 2>&1 && code=0 || code=$?
expect "finish exits 0" [ "$code" = 0 ]
expect "finish opens a draft from the branch into dev" gh_called 'pr create --base dev --head milestone/10-kmp-conventions --draft *'
sh "$milestone" sync 11 --body-file "$tmp/body.md" > /dev/null 2>&1 && code=0 || code=$?
expect "a milestone without a branch exits 1" [ "$code" = 1 ]
sh "$milestone" merge 10 > /dev/null 2>&1 && code=0 || code=$?
expect "an unknown command exits 2" [ "$code" = 2 ]

finish_tests
