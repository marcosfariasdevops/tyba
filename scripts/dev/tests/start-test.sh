#!/bin/sh
# why: scripts/dev/start.sh decides where work happens, so it must continue existing work rather than start a second copy (#695)
# Usage: sh scripts/dev/tests/start-test.sh
. "$(dirname "$0")/lib.sh"
start=$scripts/dev/start.sh

# A new issue: a worktree next to the checkout, on <type>/<n>-<slug> from origin/dev, with local.properties copied
new_repo
echo "sdk.dir=/x" > local.properties
git commit -q --allow-empty -m "chore: local only"
gh_rule 0 'issue view 12 *' "echo '{\"title\":\"feat(player): Seek by the chapter list!\",\"state\":\"OPEN\"}'"
gh_rule 0 'pr list *' "echo '[]'"
out=$(sh "$start" 12 2> /dev/null) && code=0 || code=$?
wt=$tmp/repo.worktrees/feat-12-seek-chapter-list
expect "a new issue exits 0" [ "$code" = 0 ]
expect "a new issue prints the worktree path" [ "$out" = "$wt" ]
expect "a new issue gets a worktree on its branch" [ "$(git -C "$wt" symbolic-ref --short HEAD 2> /dev/null)" = feat/12-seek-chapter-list ]
expect "a new branch starts at origin/dev" [ "$(git -C "$wt" rev-parse HEAD 2> /dev/null)" = "$(git rev-parse origin/dev)" ]
expect "a new branch tracks nothing" ! git -C "$wt" rev-parse --abbrev-ref '@{upstream}' 2> /dev/null
expect "local.properties is copied" [ -f "$wt/local.properties" ]

# Run again: the same worktree, nothing new
out=$(sh "$start" 12 2> /dev/null) && code=0 || code=$?
expect "a second run exits 0" [ "$code" = 0 ]
expect "a second run prints the same worktree" [ "$out" = "$wt" ]
expect "a second run adds no worktree" [ "$(git worktree list | wc -l)" = 2 ]
rm "$wt/local.properties"
sh "$start" 12 > /dev/null 2>&1 || true
expect "an existing worktree without local.properties gets it" [ -f "$wt/local.properties" ]
echo "sdk.dir=/own" > "$wt/local.properties"
sh "$start" 12 > /dev/null 2>&1 || true
expect "a worktree's own local.properties is kept" [ "$(cat "$wt/local.properties")" = "sdk.dir=/own" ]

# A local branch with no worktree: a worktree on it
new_repo
git branch fix/13-old-work
gh_rule 0 'pr list *' "echo '[]'"
out=$(sh "$start" 13 2> /dev/null) && code=0 || code=$?
expect "a local branch exits 0" [ "$code" = 0 ]
expect "a local branch gets a worktree" [ "$(git -C "$out" symbolic-ref --short HEAD 2> /dev/null)" = fix/13-old-work ]
expect "a local branch needs no issue title" ! gh_called 'issue view*'

# A branch only on origin: a worktree on a local branch that tracks it
new_repo
git branch docs/14-remote && git push -q origin docs/14-remote && git branch -D -q docs/14-remote
git commit -q --allow-empty -m "chore: on dev only"
gh_rule 0 'pr list *' "echo '[]'"
out=$(sh "$start" 14 2> /dev/null) && code=0 || code=$?
expect "a remote branch exits 0" [ "$code" = 0 ]
expect "a remote branch is checked out" [ "$(git -C "$out" symbolic-ref --short HEAD 2> /dev/null)" = docs/14-remote ]
expect "a remote branch is tracked" [ "$(git -C "$out" rev-parse --abbrev-ref '@{upstream}' 2> /dev/null)" = origin/docs/14-remote ]

# A preview (scripts/dev/preview.sh) carries the issue's number but is not its work
new_repo
git branch docs/17-work && git push -q origin docs/17-work dev:chore/17-gate-preview && git branch -D -q docs/17-work
gh_rule 0 'pr list *' "echo '[{\"number\":41,\"headRefName\":\"chore/17-gate-preview\",\"url\":\"https://github.com/o/r/pull/41\"}]'"
out=$(sh "$start" 17 2> "$tmp/err") || true
expect "a preview is not continued" [ "$(git -C "$out" symbolic-ref --short HEAD 2> /dev/null)" = docs/17-work ]
expect "a preview is not reported as the issue's pull request" ! has "$(cat "$tmp/err")" pull/41

# A stash and an open pull request are reported
new_repo
git branch feat/15-x
gh_rule 0 'pr list *' "echo '[{\"number\":40,\"headRefName\":\"feat/15-x\",\"url\":\"https://github.com/o/r/pull/40\"}]'"
git switch -q feat/15-x && echo a > a.txt && git add a.txt && git stash -q && git switch -q dev
err=$(sh "$start" 15 2>&1 > /dev/null) || true
expect "an open pull request is reported" has "$err" "https://github.com/o/r/pull/40"
expect "a stash is reported" has "$err" "stash@{0}"

# --new files the issue first
new_repo
echo "why" > "$tmp/body.md"
gh_rule 0 'issue create *' "echo https://github.com/o/r/issues/16"
gh_rule 0 'issue view 16 *' "echo '{\"title\":\"chore(dev): a new script\",\"state\":\"OPEN\"}'"
gh_rule 0 'pr list *' "echo '[]'"
out=$(sh "$start" --new "chore(dev): a new script" --body-file "$tmp/body.md" 2> /dev/null) && code=0 || code=$?
expect "--new exits 0" [ "$code" = 0 ]
expect "--new files the issue" gh_called "issue create --title chore(dev): a new script --body-file $tmp/body.md"
expect "--new works on the new issue" [ "$out" = "$tmp/repo.worktrees/chore-16-new-script" ]

# An issue whose milestone has an integration branch starts from it (ADR 0024); milestone 1 does not take milestone/10's
new_repo
git push -q origin dev:milestone/10-kmp-conventions
git commit -q --allow-empty -m "chore: on dev only" && git push -q origin dev
gh_rule 0 'issue view 21 *' "echo '{\"title\":\"feat: in the milestone\",\"state\":\"OPEN\",\"milestone\":{\"number\":10}}'"
gh_rule 0 'issue view 22 *' "echo '{\"title\":\"feat: in milestone one\",\"state\":\"OPEN\",\"milestone\":{\"number\":1}}'"
gh_rule 0 'pr list *' "echo '[]'"
out=$(sh "$start" 21 2> /dev/null) && code=0 || code=$?
expect "a milestone's issue exits 0" [ "$code" = 0 ]
expect "a milestone's issue starts at its integration branch" [ "$(git -C "$out" rev-parse HEAD 2> /dev/null)" = "$(git rev-parse origin/milestone/10-kmp-conventions)" ]
# Every milestone has an integration branch (#1199): the first issue of one without it makes the branch, then starts from it
gh_rule 0 'api repos/{owner}/{repo}/milestones/1' "echo '{\"title\":\"Feed polish\",\"state\":\"open\"}'"
out=$(sh "$start" 22 2> "$tmp/err") && code=0 || code=$?
expect "a milestone with no branch of its own exits 0" [ "$code" = 0 ]
expect "its issue is said to start from the new integration branch" has "$(cat "$tmp/err")" "from origin/milestone/1-feed-polish"
expect "a milestone with no branch of its own gets one from origin/dev" [ "$(git ls-remote --heads origin refs/heads/milestone/1-feed-polish | cut -f1)" = "$(git rev-parse origin/dev)" ]
expect "its issue starts at the new integration branch" [ "$(git -C "$out" rev-parse HEAD 2> /dev/null)" = "$(git rev-parse origin/dev)" ]
expect "the new integration branch is fetched" git rev-parse -q --verify refs/remotes/origin/milestone/1-feed-polish
# A milestone whose branch cannot be made (a closed one) starts nothing
gh_rule 0 'issue view 23 *' "echo '{\"title\":\"feat: in a closed milestone\",\"state\":\"OPEN\",\"milestone\":{\"number\":2}}'"
gh_rule 0 'api repos/{owner}/{repo}/milestones/2' "echo '{\"title\":\"Done\",\"state\":\"closed\"}'"
sh "$start" 23 > /dev/null 2>&1 && code=0 || code=$?
expect "a milestone whose branch cannot be made exits 1" [ "$code" = 1 ]
expect "a milestone whose branch cannot be made gets no work branch" ! git show-ref --verify --quiet refs/heads/feat/23-closed-milestone
expect "a milestone whose branch cannot be made gets no worktree" [ ! -d "$tmp/repo.worktrees/feat-23-closed-milestone" ]

# A closed issue, or a title that is not Conventional Commits, starts nothing
new_repo
gh_rule 0 'issue view 17 *' "echo '{\"title\":\"fix: done\",\"state\":\"CLOSED\"}'"
gh_rule 0 'issue view 18 *' "echo '{\"title\":\"Make it faster\",\"state\":\"OPEN\"}'"
gh_rule 0 'pr list *' "echo '[]'"
sh "$start" 17 > /dev/null 2>&1 && code=0 || code=$?
expect "a closed issue exits 1" [ "$code" = 1 ]
sh "$start" 18 > /dev/null 2>&1 && code=0 || code=$?
expect "a title without a type exits 1" [ "$code" = 1 ]
out=$(sh "$start" 18 --type perf 2> /dev/null) && code=0 || code=$?
expect "--type names the type" [ "$out" = "$tmp/repo.worktrees/perf-18-make-faster" ]
gh_rule 0 'issue view 19 *' "echo '{\"title\":\"Make it: faster\",\"state\":\"OPEN\"}'"
out=$(sh "$start" 19 --type perf 2> /dev/null) && code=0 || code=$?
expect "--type keeps a title's own colon" [ "$out" = "$tmp/repo.worktrees/perf-19-make-faster" ]
gh_rule 0 'issue view 20 *' "echo '{\"title\":\"fix: the and of it\",\"state\":\"OPEN\"}'"
sh "$start" 20 > /dev/null 2>&1 && code=0 || code=$?
expect "a title with no word left for the slug exits 1" [ "$code" = 1 ]
expect "nothing else was made" [ "$(git worktree list | wc -l)" = 3 ]

finish_tests
