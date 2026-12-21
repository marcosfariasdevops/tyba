#!/bin/sh
# why: scripts/dev/finish.sh merges pull requests and deletes worktrees and branches, so it must merge only a head whose review tier
# needs no review or that its reviewer approved (#694, #998), and delete only what already is in origin/dev
# Usage: sh scripts/dev/tests/finish-test.sh
. "$(dirname "$0")/lib.sh"
finish=$scripts/dev/finish.sh
export FINISH_INTERVAL=0

# pr_json <state> <draft> <branch> <head> <first line of the latest review, empty for none> <review commit> [<review author>] [<check conclusion>]
#         [<merge state status>]
pr_json() {
    reviews='[]'
    [ -z "$5" ] || reviews="[{\"author\":{\"login\":\"${7:-me}\"},\"body\":\"$5\\\\nsummary\",\"commit\":{\"oid\":\"$6\"}}]"
    rollup='[]'
    [ -z "${8:-}" ] || rollup="[{\"name\":\"check\",\"status\":\"COMPLETED\",\"conclusion\":\"$8\"}]"
    printf '{"number":9,"state":"%s","isDraft":%s,"author":{"login":"me"},"baseRefName":"%s","headRefName":"%s","headRefOid":"%s","reviews":%s,"statusCheckRollup":%s,"mergeStateStatus":"%s","closingIssuesReferences":[{"number":9}]}' \
        "$1" "$2" "${BASE:-dev}" "$3" "$4" "$reviews" "$rollup" "${9:-CLEAN}"
}

# answer <text>: shell code that prints the text as it is (dash's echo would turn a \n in the JSON into a newline)
answer() {
    printf "printf '%%s\\\\n' '%s'" "$1"
}
approve='Verdict: approve, reviewed by M (V), round 1, risk low'

# diff_rule <path>: gh pr diff answers with a change to the path, which sets the review tier (scripts/dev/review-tier.sh)
diff_rule() {
    gh_rule 0 'pr diff 9*' "printf 'diff --git a/%s b/%s\\n' '$1' '$1'"
}

# base_has_tier: origin/dev holds review-tier.sh, since finish.sh classifies with the base's copy, not the pull request's
base_has_tier() {
    mkdir -p scripts/dev
    cp "$scripts/dev/review-tier.sh" scripts/dev/
    git add scripts && git commit -q -m "chore: review tier" && git push -q origin dev
}

# Merged: the clean worktree and the branch go, local dev catches up, the issue still open is closed
new_repo
merged_branch feat/9-x "$tmp/wt"
git push -q origin --delete feat/9-x
git reset -q --hard HEAD~1
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json MERGED false feat/9-x abc '' '')")"
gh_rule 0 'issue view 9 *' "echo '{\"state\":\"OPEN\"}'"
gh_rule 0 'issue close 9 *' "true"
out=$(cd "$tmp/wt" && sh "$finish" 9 2>&1) && code=0 || code=$?
expect "merged exits 0" [ "$code" = 0 ]
expect "run from the removed worktree, it names the checkout to cd to" has "$out" "cd $repo"
expect "merged removes the worktree" [ ! -d "$tmp/wt" ]
expect "merged deletes the branch" ! git show-ref --verify --quiet refs/heads/feat/9-x
expect "merged fast-forwards dev" [ "$(git rev-parse dev)" = "$(git rev-parse origin/dev)" ]
expect "merged closes the open issue" gh_called 'issue close 9 *'

# Merged into a milestone's integration branch (ADR 0024): the branch is in that base, not in dev, and the issue in the branch name is
# closed, since GitHub closes issues only on a merge into the default branch (master)
new_repo
git push -q origin dev:milestone/3-kmp
git worktree add -q -b feat/9-x "$tmp/wt" dev
git -C "$tmp/wt" commit -q --allow-empty -m "feat: x"
git -C "$tmp/wt" push -q origin feat/9-x:milestone/3-kmp
gh_rule 0 'pr view 9 *' "$(answer "$(BASE=milestone/3-kmp pr_json MERGED false feat/9-x abc '' '' | sed 's/"closingIssuesReferences":\[[^]]*\]/"closingIssuesReferences":[]/')")"
gh_rule 0 'issue view 9 *' "echo '{\"state\":\"OPEN\"}'"
gh_rule 0 'issue close 9 *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "merged into a milestone exits 0" [ "$code" = 0 ]
expect "merged into a milestone removes the worktree" [ ! -d "$tmp/wt" ]
expect "merged into a milestone deletes the branch" ! git show-ref --verify --quiet refs/heads/feat/9-x
expect "merged into a milestone closes the branch's issue" gh_called 'issue close 9 *'

# Merged into dev, which is not the default branch (#1444): GitHub links no issue, so the issue in the branch name is closed
new_repo
git worktree add -q -b feat/9-x "$tmp/wt" dev
git -C "$tmp/wt" commit -q --allow-empty -m "feat: x"
git -C "$tmp/wt" push -q origin feat/9-x:dev
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json MERGED false feat/9-x abc '' '' | sed 's/"closingIssuesReferences":\[[^]]*\]/"closingIssuesReferences":[]/')")"
gh_rule 0 'issue view 9 *' "echo '{\"state\":\"OPEN\"}'"
gh_rule 0 'issue close 9 *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "merged into dev exits 0" [ "$code" = 0 ]
expect "merged into dev closes the branch's issue" gh_called 'issue close 9 *'

# A merged sync pull request (dev into a milestone branch, milestone.sh sync): dev and its checkout stay
new_repo
git push -q origin dev:milestone/3-kmp
git switch -q --detach
git worktree add -q "$tmp/wt" dev
gh_rule 0 'pr view 9 *' "$(answer "$(BASE=milestone/3-kmp pr_json MERGED false dev abc '' '' | sed 's/"closingIssuesReferences":\[[^]]*\]/"closingIssuesReferences":[]/')")"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a merged sync pull request exits 0" [ "$code" = 0 ]
expect "a merged sync pull request keeps dev" git show-ref --verify --quiet refs/heads/dev
expect "a merged sync pull request keeps dev's worktree" [ -d "$tmp/wt" ]
expect "a merged sync pull request closes no issue" ! gh_called 'issue close*'

# A merged milestone pull request (a milestone branch into dev, milestone.sh finish): the local milestone branch stays
new_repo
git branch milestone/3-kmp dev && git push -q -u origin milestone/3-kmp
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json MERGED false milestone/3-kmp abc '' '' | sed 's/"closingIssuesReferences":\[[^]]*\]/"closingIssuesReferences":[]/')")"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a merged milestone pull request exits 0" [ "$code" = 0 ]
expect "a merged milestone pull request keeps the milestone branch" git show-ref --verify --quiet refs/heads/milestone/3-kmp
expect "a merged milestone pull request closes no issue" ! gh_called 'issue close*'

# Merged, but the worktree has uncommitted work: it stays, and so does the branch
new_repo
merged_branch feat/9-x "$tmp/wt"
touch "$tmp/wt/notes.txt"
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json MERGED false feat/9-x abc '' '')")"
gh_rule 0 'issue view 9 *' "echo '{\"state\":\"CLOSED\"}'"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a dirty worktree exits 1" [ "$code" = 1 ]
expect "a dirty worktree stays" [ -f "$tmp/wt/notes.txt" ]
expect "the branch of a dirty worktree stays" git show-ref --verify --quiet refs/heads/feat/9-x
expect "a closed issue is not closed again" ! gh_called 'issue close*'

# Merged, but the branch has a commit after the merge: it stays
new_repo
merged_branch feat/9-x "$tmp/wt"
git -C "$tmp/wt" commit -q --allow-empty -m "chore: later"
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json MERGED false feat/9-x abc '' '')")"
gh_rule 0 'issue view 9 *' "echo '{\"state\":\"CLOSED\"}'"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a commit after the merge exits 1" [ "$code" = 1 ]
expect "a branch with a commit after the merge stays" git show-ref --verify --quiet refs/heads/feat/9-x

# Open: auto-merge only for a ready pull request whose latest review approves its head, unless its tier is skip
for case in "draft|true|$approve|head" "no review|false||head" \
    "changes requested|false|Verdict: request changes, reviewed by M (V), round 1, risk low|head" "old head|false|$approve|old" \
    "another author|false|$approve|head|someone"; do
    name=${case%%|*}
    rest=${case#*|}
    draft=${rest%%|*}
    rest=${rest#*|}
    review=${rest%%|*}
    rest=${rest#*|}
    commit=${rest%%|*}
    author=me
    case $rest in *"|"*) author=${rest#*|} ;; esac
    new_repo
    gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN "$draft" feat/9-x head "$review" "$commit" "$author")")"
    diff_rule sharedLogic/src/commonMain/kotlin/a/Foo.kt
    gh_rule 0 'pr edit *' "true"
    gh_rule 0 'pr merge *' "true"
    sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
    expect "$name exits 1" [ "$code" = 1 ]
    expect "$name is not merged" ! gh_called 'pr merge*'
done

new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head "$approve" head)")"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "an approved low-risk head exits 0" [ "$code" = 0 ]
expect "auto-merge is tied to the reviewed head" gh_called 'pr merge 9 --auto --merge --match-head-commit head'

# A milestone's branch merges into dev only once every issue of the milestone is closed (#1199), draft or ready, approved or not
for draft in true false; do
    new_repo
    gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN "$draft" milestone/3-kmp head "$approve" head)")"
    gh_rule 0 'api repos/{owner}/{repo}/milestones/3' "echo '{\"open_issues\":2}'"
    gh_rule 0 'pr merge *' "true"
    err=$(sh "$finish" 9 2>&1 > /dev/null) && code=0 || code=$?
    expect "a milestone with open issues (draft $draft) exits 1" [ "$code" = 1 ]
    expect "a milestone with open issues (draft $draft) is not merged" ! gh_called 'pr merge*'
    expect "a milestone with open issues (draft $draft) names how many are open" has "$err" "2 open issues"
done
# A milestone that cannot be read (gh fails, or answers without a count) is not merged either
for case in "1|true" "0|echo '{}'"; do
    new_repo
    gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false milestone/3-kmp head "$approve" head)")"
    gh_rule "${case%%|*}" 'api repos/{owner}/{repo}/milestones/3' "${case#*|}"
    gh_rule 0 'pr merge *' "true"
    err=$(sh "$finish" 9 2>&1 > /dev/null) && code=0 || code=$?
    expect "an unreadable milestone (gh exits ${case%%|*}) exits 1" [ "$code" = 1 ]
    expect "an unreadable milestone (gh exits ${case%%|*}) is not merged" ! gh_called 'pr merge*'
    expect "an unreadable milestone (gh exits ${case%%|*}) says so" has "$err" "could not read milestone 3"
done
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false milestone/3-kmp head "$approve" head)")"
gh_rule 0 'api repos/{owner}/{repo}/milestones/3' "echo '{\"open_issues\":0}'"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a finished milestone exits 0" [ "$code" = 0 ]
expect "a finished milestone is merged" gh_called 'pr merge 9 --auto --merge --match-head-commit head'
# A work pull request into a milestone branch asks nothing about the milestone
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(BASE=milestone/3-kmp pr_json OPEN false feat/9-x head "$approve" head)")"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a work pull request into a milestone exits 0" [ "$code" = 0 ]
expect "a work pull request into a milestone asks nothing about the milestone" ! gh_called 'api *'

# Risk no longer waits for a person: a high-risk approval merges too, and the pull request is labelled risk:high
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head 'Verdict: approve, reviewed by M (V), round 1, risk high' head)")"
diff_rule sharedLogic/src/commonMain/kotlin/a/Foo.kt
gh_rule 0 'pr edit *' "true"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "an approved high-risk head exits 0" [ "$code" = 0 ]
expect "an approved high-risk head is queued for auto-merge" gh_called 'pr merge 9 --auto --merge --match-head-commit head'
expect "an approved high-risk head is labelled risk:high" gh_called 'pr edit 9 *--add-label risk:high*'

# A skip head (docs only) needs no review
new_repo
base_has_tier
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head '' '')")"
diff_rule docs/testing.md
gh_rule 0 'pr edit *' "true"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a skip head without a review exits 0" [ "$code" = 0 ]
expect "a skip head is queued for auto-merge" gh_called 'pr merge 9 --auto --merge --match-head-commit head'

# A pull request into dev classifies with dev as it is on origin now, not as this checkout last fetched it
new_repo
base_has_tier
git update-ref refs/remotes/origin/dev HEAD~1
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head '' '')")"
diff_rule docs/testing.md
gh_rule 0 'pr edit *' "true"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a skip head into a stale origin/dev exits 0" [ "$code" = 0 ]

# A skip head is still not merged as a draft
new_repo
base_has_tier
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN true feat/9-x head '' '')")"
diff_rule docs/testing.md
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a skip draft exits 1" [ "$code" = 1 ]
expect "a skip draft is not merged" ! gh_called 'pr merge*'

# When the diff cannot be read, the head needs a review
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head '' '')")"
gh_rule 1 'pr diff 9*' "echo 'HTTP 502' >&2"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "an unreadable diff without a review exits 1" [ "$code" = 1 ]
expect "an unreadable diff without a review is not merged" ! gh_called 'pr merge*'

# Without review-tier.sh in the base, a docs head still needs a review: the pull request's own copy never decides its review
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head '' '')")"
diff_rule docs/testing.md
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a docs head without the base's review-tier.sh exits 1" [ "$code" = 1 ]
expect "a docs head without the base's review-tier.sh is not merged" ! gh_called 'pr merge*'

# An approval at a lower tier than the head's does not merge it; one at its tier does
for case in "light|1" "deep|0"; do
    new_repo
    base_has_tier
    gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head "Verdict: approve, reviewed by M (V), round 1, risk low, tier ${case%|*}" head)")"
    diff_rule .github/workflows/ci.yml
    gh_rule 0 'pr edit *' "true"
    gh_rule 0 'pr merge *' "true"
    sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
    expect "a tier ${case%|*} approval of a deep head exits ${case#*|}" [ "$code" = "${case#*|}" ]
done

# A later round needs only the tier of what changed since a review at the pull request's tier (#1088)
for case in "sharedLogic/src/jvmTest/kotlin/a/FooTest.kt|0" ".github/workflows/y.yml|1"; do
    new_repo
    base_has_tier
    git checkout -q -b feat/9-x
    mkdir -p .github/workflows && echo a > .github/workflows/x.yml && git add .github && git commit -q -m "ci: x"
    c1=$(git rev-parse HEAD)
    p=${case%|*}
    mkdir -p "$(dirname "$p")" && echo b > "$p" && git add "$p" && git commit -q -m "test: y"
    c2=$(git rev-parse HEAD)
    git push -q origin HEAD:refs/pull/9/head
    git checkout -q dev
    reviews="[{\"author\":{\"login\":\"me\"},\"body\":\"Verdict: request changes, reviewed by M (V), round 1, risk low, tier deep, commit $c1\\\\nsummary\",\"commit\":{\"oid\":\"$c1\"}},{\"author\":{\"login\":\"me\"},\"body\":\"Verdict: approve, reviewed by M (V), round 2, risk low, tier light, commit $c2\\\\nsummary\",\"commit\":{\"oid\":\"$c2\"}}]"
    gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x "$c2" '' '' | sed "s|\"reviews\":\[\]|\"reviews\":$reviews|")")"
    gh_rule 0 'pr edit *' "true"
    gh_rule 0 'pr merge *' "true"
    sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
    expect "a light approval after a deep review of a change to $p exits ${case#*|}" [ "$code" = "${case#*|}" ]
done

# An approval whose verdict names another commit than the head does not merge it: a push during the review moved the head
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head "$approve, commit abc1234" head)")"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "an approval of another commit exits 1" [ "$code" = 1 ]
expect "an approval of another commit is not merged" ! gh_called 'pr merge*'

# A base copy of review-tier.sh older than the rounds prints no review=, so the round needs the pull request's tier
new_repo
mkdir -p scripts/dev
printf '#!/bin/sh\necho tier=deep\necho agent=reviewer-deep\n' > scripts/dev/review-tier.sh
git add scripts && git commit -q -m "chore: old review tier" && git push -q origin dev
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head "Verdict: approve, reviewed by M (V), round 2, risk low, tier light" head)")"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a light approval under an old base copy of a deep head exits 1" [ "$code" = 1 ]

# A milestone base cut before the rounds prints no review=, so dev's copy, the one the reviewer runs, decides the round (#1097)
for case in "sharedLogic/src/jvmTest/kotlin/a/FooTest.kt|0" ".github/workflows/y.yml|1"; do
    new_repo
    base_has_tier
    git checkout -q -b milestone/3-kmp
    printf '#!/bin/sh\necho tier=deep\necho agent=reviewer-deep\n' > scripts/dev/review-tier.sh
    git add scripts && git commit -q -m "chore: old review tier" && git push -q origin milestone/3-kmp
    git checkout -q -b feat/9-x
    mkdir -p .github/workflows && echo a > .github/workflows/x.yml && git add .github && git commit -q -m "ci: x"
    c1=$(git rev-parse HEAD)
    p=${case%|*}
    mkdir -p "$(dirname "$p")" && echo b > "$p" && git add "$p" && git commit -q -m "test: y"
    c2=$(git rev-parse HEAD)
    git push -q origin HEAD:refs/pull/9/head
    git checkout -q dev
    reviews="[{\"author\":{\"login\":\"me\"},\"body\":\"Verdict: request changes, reviewed by M (V), round 1, risk low, tier deep, commit $c1\\\\nsummary\",\"commit\":{\"oid\":\"$c1\"}},{\"author\":{\"login\":\"me\"},\"body\":\"Verdict: approve, reviewed by M (V), round 2, risk low, tier light, commit $c2\\\\nsummary\",\"commit\":{\"oid\":\"$c2\"}}]"
    gh_rule 0 'pr view 9 *' "$(answer "$(BASE=milestone/3-kmp pr_json OPEN false feat/9-x "$c2" '' '' | sed "s|\"reviews\":\[\]|\"reviews\":$reviews|")")"
    gh_rule 0 'pr edit *' "true"
    gh_rule 0 'pr merge *' "true"
    err=$(sh "$finish" 9 2>&1 > /dev/null) && code=0 || code=$?
    expect "a light approval of a change to $p into a milestone base older than the rounds exits ${case#*|}" [ "$code" = "${case#*|}" ]
    # why: the milestone's own copy would refuse it too, but only dev's names the change since the deep review
    [ "${case#*|}" = 0 ] || expect "a refused round into a milestone names the change since the review" has "$err" "the change since"
done

# --wait: queues auto-merge, waits until GitHub merged it, then cleans up
new_repo
merged_branch feat/9-x "$tmp/wt"
git push -q origin --delete feat/9-x
echo OPEN > "$FAKE_GH/state"
gh_rule 0 'pr view 9 *' "if [ \"\$(cat $FAKE_GH/state)\" = OPEN ]; then $(answer "$(pr_json OPEN false feat/9-x head "$approve" head)"); else $(answer "$(pr_json MERGED false feat/9-x head "$approve" head)"); fi"
gh_rule 0 'pr merge *' "echo MERGED > $FAKE_GH/state"
gh_rule 0 'issue view 9 *' "echo '{\"state\":\"CLOSED\"}'"
sh "$finish" 9 --wait > /dev/null 2>&1 && code=0 || code=$?
expect "--wait exits 0 once merged" [ "$code" = 0 ]
expect "--wait cleans up after the merge" [ ! -d "$tmp/wt" ]

# --wait stops when the check failed, since auto-merge then never merges
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head "$approve" head me FAILURE)")"
gh_rule 0 'pr merge *' "true"
sh "$finish" 9 --wait > /dev/null 2>&1 && code=0 || code=$?
expect "--wait exits 1 on a failed check" [ "$code" = 1 ]

# --wait does not abort on a stale review or review-gate failure while review.yml refreshes the status after an approval
new_repo
merged_branch feat/9-x "$tmp/wt"
git push -q origin --delete feat/9-x
echo OPEN > "$FAKE_GH/state"
stale_review='[{"context":"review","state":"FAILURE"},{"name":"review-gate","status":"COMPLETED","conclusion":"FAILURE"}]'
open_stale=$(pr_json OPEN false feat/9-x head "$approve" head | sed "s|\"statusCheckRollup\":\[\]|\"statusCheckRollup\":$stale_review|")
gh_rule 0 'pr view 9 *' "if [ \"\$(cat $FAKE_GH/state)\" = OPEN ]; then $(answer "$open_stale"); else $(answer "$(pr_json MERGED false feat/9-x head "$approve" head)"); fi"
gh_rule 0 'pr merge *' "echo MERGED > $FAKE_GH/state"
gh_rule 0 'issue view 9 *' "echo '{\"state\":\"CLOSED\"}'"
sh "$finish" 9 --wait > /dev/null 2>&1 && code=0 || code=$?
expect "--wait ignores stale review failure while waiting for merge" [ "$code" = 0 ]

# A pull request in conflict never merges: --wait stops on it at once, and auto-merge is not queued for it
new_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json OPEN false feat/9-x head "$approve" head me '' DIRTY)")"
gh_rule 0 'pr merge *' "true"
err=$(sh "$finish" 9 2>&1 > /dev/null) && code=0 || code=$?
expect "a conflict exits 1" [ "$code" = 1 ]
expect "a conflict names the conflict" has "$err" "conflict"
expect "a conflict names the base" has "$err" "merge dev into"
expect "a conflict is not queued for auto-merge" ! gh_called 'pr merge*'
new_repo
echo CLEAN > "$FAKE_GH/merge-state"
gh_rule 0 'pr view 9 *' "if [ \"\$(cat $FAKE_GH/merge-state)\" = CLEAN ]; then $(answer "$(pr_json OPEN false feat/9-x head "$approve" head)"); else $(answer "$(pr_json OPEN false feat/9-x head "$approve" head me '' DIRTY)"); fi"
gh_rule 0 'pr merge *' "echo DIRTY > $FAKE_GH/merge-state"
# why: FINISH_INTERVAL is 0, so without the conflict check this would poll on; timeout then ends it with 124, which fails the exit-1 expectation
err=$(timeout 20 sh "$finish" 9 --wait 2>&1 > /dev/null) && code=0 || code=$?
expect "--wait exits 1 on a conflict" [ "$code" = 1 ]
expect "--wait names the conflict" has "$err" "conflict"

# Closed without merging: nothing is touched
new_repo
merged_branch feat/9-x "$tmp/wt"
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json CLOSED false feat/9-x abc '' '')")"
sh "$finish" 9 > /dev/null 2>&1 && code=0 || code=$?
expect "closed exits 1" [ "$code" = 1 ]
expect "closed keeps the worktree" [ -d "$tmp/wt" ]

# --sweep: only branches whose remote branch is gone and which are in origin/dev
new_repo
merged_branch feat/1-gone "$tmp/wt"
git push -q origin --delete feat/1-gone
merged_branch feat/2-gone-later
git push -q origin --delete feat/2-gone-later
git branch feat/3-unmerged dev && git push -q -u origin feat/3-unmerged
git commit -q --allow-empty -m "chore: unmerged" && git branch -f feat/3-unmerged HEAD && git reset -q --hard HEAD~1
git push -q -f origin feat/3-unmerged && git push -q origin --delete feat/3-unmerged
git branch feat/4-never-pushed dev
merged_branch feat/5-still-on-origin
gh_rule 0 '*' "true"
sh "$finish" --sweep > /dev/null 2>&1 && code=0 || code=$?
expect "--sweep exits 0" [ "$code" = 0 ]
expect "--sweep removes a merged worktree" [ ! -d "$tmp/wt" ]
expect "--sweep deletes a merged gone branch" ! git show-ref --verify --quiet refs/heads/feat/1-gone
expect "--sweep deletes a merged gone branch with no worktree" ! git show-ref --verify --quiet refs/heads/feat/2-gone-later
expect "--sweep keeps an unmerged branch" git show-ref --verify --quiet refs/heads/feat/3-unmerged
expect "--sweep keeps a branch never pushed" git show-ref --verify --quiet refs/heads/feat/4-never-pushed
expect "--sweep keeps a branch still on origin" git show-ref --verify --quiet refs/heads/feat/5-still-on-origin
expect "--sweep keeps dev" git show-ref --verify --quiet refs/heads/dev
expect "--sweep needs no gh" [ ! -s "$FAKE_GH/calls" ]

# --sweep: a gone branch merged into a milestone's integration branch goes too (ADR 0024)
new_repo
git branch feat/6-in-milestone dev && git push -q -u origin feat/6-in-milestone
git commit -q --allow-empty -m "feat: in a milestone" && git branch -f feat/6-in-milestone HEAD && git reset -q --hard HEAD~1
git push -q origin feat/6-in-milestone:milestone/3-kmp && git push -q origin --delete feat/6-in-milestone
sh "$finish" --sweep > /dev/null 2>&1 && code=0 || code=$?
expect "--sweep with a milestone exits 0" [ "$code" = 0 ]
expect "--sweep deletes a gone branch merged into a milestone" ! git show-ref --verify --quiet refs/heads/feat/6-in-milestone

finish_tests
