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
printf 'Why.\n\nPreview of nothing: text\n\nGenerated with a tool\n' > "$tmp/given.md"
run make 51 52 --body-file "$tmp/given.md"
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
expect "refresh keeps a line of the given text" grep -qx "Preview of nothing: text" "$FAKE_GH/body"
second=$(head_of chore/11-gate-preview)
run refresh 60 53
expect "a conflict on refresh exits 1" [ "$code" = 1 ]
expect "a conflict on refresh pushes nothing" [ "$(head_of chore/11-gate-preview)" = "$second" ]

# A pull request whose commits are in already is listed all the same
git push -q origin "$second:refs/heads/feat/18-in"
pr_rule 61 feat/18-in
run refresh 60 61
expect "refresh lists one that is in already" grep -qx "Preview of $base: #51 #52 #54 #61" "$FAKE_GH/body"
expect "and pushes nothing for it" [ "$(head_of chore/11-gate-preview)" = "$second" ]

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

# close leaves a branch that another preview uses, or that only looks like one
setup
git push -q origin dev:chore/11-gate-preview
gh_rule 0 'pr view 59 *' "echo '{\"state\":\"CLOSED\",\"headRefName\":\"chore/11-gate-preview\",\"body\":\"Preview of $base: #51\"}'"
gh_rule 0 'pr view 70 *' "echo '{\"state\":\"OPEN\",\"headRefName\":\"chore/16-fix-gate-preview\",\"body\":\"\"}'"
gh_rule 0 'pr list --head chore/11-gate-preview *' "echo '[{\"url\":\"https://github.com/o/r/pull/60\"}]'"
run close 59
expect "close of an old preview exits 1" [ "$code" = 1 ]
expect "close of an old preview names the new one" has "$err" https://github.com/o/r/pull/60
expect "close of an old preview keeps the branch" on_origin chore/11-gate-preview
run close 70
expect "close refuses a work branch with a similar name" has "$err" "#70 is not a preview"

# What make refuses, each for its own reason, with nothing on origin
setup
gh_rule 0 'pr list *' "echo '[]'"
pr_rule 55 feat/14-d OPEN "$base" true
pr_rule 56 feat/14-d OPEN dev
pr_rule 57 feat/14-d MERGED
pr_rule 58 feat/14-d CLOSED
refuses() {
    run make 51 "$1" --body-file "$tmp/body.md"
    expect "make 51 $1 exits 1" [ "$code" = 1 ]
    expect "make 51 $1 says: $2" has "$err" "$2"
}
refuses 53 "#53 conflicts"
expect "a conflict names the file" has "$err" a.txt
refuses 55 "#55 comes from a fork"
refuses 56 "#56 goes into dev, not into $base"
refuses 57 "needs two open pull requests"
refuses 58 "#58 is closed"
for one in 51 "51 51"; do
    # shellcheck disable=SC2086 # one word per pull request
    run make $one --body-file "$tmp/body.md"
    expect "make $one is one pull request" [ "$code" = 2 ]
done
run make 51 52
expect "make needs a body" has "$err" "needs --body-file"
echo dev > b.txt && git add b.txt && git commit -q -m "chore: on dev" && git push -q origin dev
refuses 52 "dev (sync it into $base first) conflicts"
expect "a refused make pushes nothing" ! git ls-remote --exit-code --heads origin 'refs/heads/chore/*'
expect "a refused make opens nothing" ! gh_called 'pr create*'

# A second preview of the same base, and a list that GitHub did not give
setup
gh_rule 0 'pr list *' "echo '[{\"url\":\"https://github.com/o/r/pull/59\",\"headRefName\":\"chore/9-gate-preview\",\"body\":\"Preview of $base: #40 #41\"}]'"
refuses 52 "has a preview already, https://github.com/o/r/pull/59"
setup
gh_rule 1 'pr list *' ":"
run make 51 52 --body-file "$tmp/body.md"
expect "a failed list exits 1" [ "$code" = 1 ]
expect "a failed list pushes nothing" ! on_origin chore/11-gate-preview

# A pull request that GitHub refuses leaves no branch behind
setup
gh_rule 0 'pr list *' "echo '[]'"
gh_rule 1 'pr create *' ":"
run make 51 52 --body-file "$tmp/body.md"
expect "a refused pull request exits 1" [ "$code" = 1 ]
expect "a refused pull request leaves no branch" ! on_origin chore/11-gate-preview

finish_tests
