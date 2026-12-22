#!/bin/sh
# why: scripts/dev/preview.sh pushes a branch and closes a pull request by itself, so it must touch only previews (#1550, AG-04)
# Usage: sh scripts/dev/tests/preview-test.sh
. "$(dirname "$0")/lib.sh"
preview=$scripts/dev/preview.sh
printf 'Why.\n\nGenerated with a tool\n' > "$tmp/body.md"
base=milestone/3-speed

# work <branch> <file> <text>: a branch from the milestone's with one commit, on origin only
work() {
    git switch -q -c "$1" "origin/$base"
    echo "$3" > "$2"
    git add "$2"
    git commit -q -m "feat: $1"
    git push -q origin "$1"
    git switch -q dev
    git branch -q -D "$1"
}

# pr_rule <pr> <branch> [<state> [<base> [<from a fork>]]]
pr_rule() {
    gh_rule 0 "pr view $1 *" "echo '{\"state\":\"${3:-OPEN}\",\"baseRefName\":\"${4:-$base}\",\"headRefName\":\"$2\",\"isCrossRepository\":${5:-false}}'"
}

# save_body: gh answers for the preview, #60, with the description the last create or edit gave it
save_body="cat \"\$(printf '%s' \"\$*\" | sed 's/.*--body-file //')\" > $FAKE_GH/body"
preview_rules() {
    gh_rule 0 'pr create *' "$save_body; echo https://github.com/o/r/pull/60"
    gh_rule 0 'pr edit 60 *' "$save_body"
    gh_rule 0 'pr view 60 *' "jq -n --rawfile b $FAKE_GH/body '{state:\"OPEN\",headRefName:\"chore/11-gate-preview\",body:\$b}'"
}

setup() {
    new_repo
    git push -q origin "dev:$base"
    git fetch -q origin
    work feat/11-a a.txt a
    work feat/12-b b.txt b
    work feat/13-c a.txt c
    work feat/14-d d.txt d
    pr_rule 51 feat/11-a
    pr_rule 52 feat/12-b
    pr_rule 53 feat/13-c
    pr_rule 54 feat/14-d
}

run() { out=$(sh "$preview" "$@" 2> "$tmp/err") && code=0 || code=$?; err=$(cat "$tmp/err"); }
on_origin() { git ls-remote --exit-code --heads origin "refs/heads/$1" > /dev/null; }
head_of() { git ls-remote --heads origin "refs/heads/$1" | cut -f1; }
holds() { git fetch -q origin && git cat-file -e "origin/chore/11-gate-preview:$1" 2> /dev/null; }

# make: both branches on the milestone's, as a draft into dev that CI's policy check accepts
setup
gh_rule 0 'pr list *' "echo '[]'"
preview_rules
run make 51 52 --body-file "$tmp/body.md"
expect "make exits 0" [ "$code" = 0 ]
expect "make prints the url" [ "$out" = https://github.com/o/r/pull/60 ]
expect "make opens a draft into dev" gh_called 'pr create --base dev --head chore/11-gate-preview --draft *'
expect "make merges the first" holds a.txt
expect "make merges the second" holds b.txt
expect "make names the pull requests" grep -qx "Preview of $base: #51 #52" "$FAKE_GH/body"
expect "make keeps the given text" grep -q "Generated with a tool" "$FAKE_GH/body"
expect "the policy check accepts it" python3 "$scripts/check/pr-policy.py" --head chore/11-gate-preview --base dev --body-file "$FAKE_GH/body" > /dev/null
expect "make leaves no local branch" [ "$(git branch --format='%(refname:short)')" = dev ]
expect "make leaves the checkout alone" [ -z "$(git status --porcelain)" ]

# refresh: only what is new, and nothing is pushed without it
first=$(head_of chore/11-gate-preview)
run refresh 60
expect "refresh with nothing new exits 0" [ "$code" = 0 ]
expect "refresh with nothing new pushes nothing" [ "$(head_of chore/11-gate-preview)" = "$first" ]
git switch -q -c fix origin/feat/12-b && echo more > more.txt && git add more.txt && git commit -q -m "fix: more" && git push -q origin fix:feat/12-b && git switch -q dev
run refresh 60 54
expect "refresh exits 0" [ "$code" = 0 ]
expect "refresh brings in a new commit" holds more.txt
expect "refresh adds a pull request" holds d.txt
expect "refresh keeps the old head as an ancestor" git merge-base --is-ancestor "$first" origin/chore/11-gate-preview
expect "refresh lists the added pull request" grep -qx "Preview of $base: #51 #52 #54" "$FAKE_GH/body"
second=$(head_of chore/11-gate-preview)
run refresh 60 53
expect "a conflict on refresh exits 1" [ "$code" = 1 ]
expect "a conflict on refresh pushes nothing" [ "$(head_of chore/11-gate-preview)" = "$second" ]

# close: its unfinished runs, the pull request and the branch
gh_rule 0 'run list --branch chore/11-gate-preview *' "echo '[{\"databaseId\":7,\"status\":\"in_progress\"},{\"databaseId\":8,\"status\":\"completed\"},{\"databaseId\":9,\"status\":\"queued\"}]'"
gh_rule 0 'run cancel *' ":"
gh_rule 0 'pr close 60' ":"
run close 60
expect "close exits 0" [ "$code" = 0 ]
expect "close cancels a running run" gh_called 'run cancel 7'
expect "close cancels a queued run" gh_called 'run cancel 9'
expect "close leaves a finished run" ! gh_called 'run cancel 8'
expect "close closes the pull request" gh_called 'pr close 60'
expect "close deletes the branch" ! on_origin chore/11-gate-preview
expect "close leaves the work branches" on_origin feat/11-a
run close 51
expect "close refuses a pull request that is no preview" [ "$code" = 1 ]
expect "close leaves that pull request open" ! gh_called 'pr close 51'

# What make refuses, with nothing on origin
setup
gh_rule 0 'pr list *' "echo '[{\"url\":\"https://github.com/o/r/pull/59\",\"headRefName\":\"chore/9-gate-preview\",\"body\":\"Preview of $base: #40 #41\"}]'"
pr_rule 55 feat/15-e OPEN "$base" true
pr_rule 56 feat/14-d OPEN dev
pr_rule 57 feat/14-d MERGED
pr_rule 58 feat/14-d CLOSED
run make 51 52 --body-file "$tmp/body.md"
expect "a second preview of one base exits 1" [ "$code" = 1 ]
expect "a second preview names the open one" has "$err" https://github.com/o/r/pull/59
run make 51 53 --body-file "$tmp/body.md"
expect "a conflict exits 1" [ "$code" = 1 ]
expect "a conflict names the pull request" has "$err" "#53 conflicts"
expect "a conflict names the file" has "$err" a.txt
for other in 55 56 57 58; do
    run make 51 "$other" --body-file "$tmp/body.md"
    expect "make refuses a fork, another base, a merged and a closed one (#$other)" [ "$code" = 1 ]
done
run make 51 --body-file "$tmp/body.md"
expect "one pull request is no preview" [ "$code" = 2 ]
run make 51 52
expect "make needs a body" [ "$code" = 1 ]
expect "a refused make pushes nothing" ! git ls-remote --exit-code --heads origin 'refs/heads/chore/*'
expect "a refused make opens nothing" ! gh_called 'pr create*'

# A pull request that GitHub refuses leaves no branch behind
setup
gh_rule 0 'pr list *' "echo '[]'"
gh_rule 1 'pr create *' ":"
run make 51 52 --body-file "$tmp/body.md"
expect "a refused pull request exits 1" [ "$code" = 1 ]
expect "a refused pull request leaves no branch" ! on_origin chore/11-gate-preview

finish_tests
