#!/bin/sh
# Finishes a pull request, so an agent runs one command instead of merging and cleaning up by hand (#694):
# - open: a pull request in conflict with its base (dev, or a milestone's integration branch, ADR 0024) stops it with an error
#   (auto-merge never merges one); otherwise, when it is ready and either its head's review tier is skip (the base's
#   scripts/dev/review-tier.sh, #998, or for a milestone base dev's, #1097) or the latest review by its author's account (the
#   reviewer posts as that account, AGENTS.md, Review) on its head says "Verdict: approve" at the tier that round needs or above
#   (review-tier.sh's review=: the pull request's tier, or after a review at that tier the tier of what changed since, #1088) and,
#   when the verdict names a commit (", commit <sha>"), that commit is the head; a verdict that names none, from before #1088,
#   counts on the commit GitHub attached it to. Then it queues GitHub auto-merge, which merges once the required check passes; a
#   "risk high" verdict only labels it risk:high. Anything else stops, and the script says why
# - open, a milestone's branch into dev: stops while the milestone has an open issue, since the branch merges only once the
#   milestone's work is finished (#1199)
# - merged: removes the branch's worktree when it is clean, deletes the local branch when it is in its base on origin, fast-forwards
#   local dev (never switching a checkout) and closes any issue the pull request closes that is still open; into a milestone branch
#   that includes the issue in the branch name, since GitHub closes issues only on a merge into the default branch
# --sweep does the merged clean-up, offline of GitHub, for every local branch whose remote branch is gone (GitHub deletes it on merge)
# and which is in origin/dev or an origin/milestone/* branch. A dirty worktree, a commit after the merge and the main checkout's branch are kept and reported; that
# makes a run for one pull request exit 1, while --sweep still exits 0.
# Usage: sh scripts/dev/finish.sh [<pr>] [--wait]   (default: the current branch's pull request; --wait: after queuing auto-merge,
#                                                     wait until it merged and clean up; FINISH_INTERVAL seconds between polls, 60)
#        sh scripts/dev/finish.sh --sweep
set -eu
interval=${FINISH_INTERVAL:-60}
timeout=${FINISH_TIMEOUT:-3600}
pr=
wait=
sweep=
for arg; do
    case $arg in
        --wait) wait=1 ;;
        --sweep) sweep=1 ;;
        -*) echo "finish.sh: unknown option $arg" >&2; exit 2 ;;
        *) pr=$arg ;;
    esac
done
[ -n "$pr" ] || [ -n "$sweep" ] || pr=$(gh pr view --json number | jq -r .number)
caller=$(pwd -P)
# why: run from the main checkout, since the worktree it may remove can be the current directory
cd "$(git rev-parse --path-format=absolute --git-common-dir)/.."
main=$(pwd)
kept=

keep() {
    echo "finish.sh: kept $1" >&2
    kept=1
}

# clean_up <branch> <base>...: its worktree and the branch itself, when both are safe to delete (the branch is in one of the bases)
clean_up() {
    branch=$1
    shift
    # why: the integration branches are never a work branch to delete; a sync pull request (milestone.sh) has dev as its head
    case $branch in dev | master | milestone/*) return 0 ;; esac
    git show-ref --verify --quiet "refs/heads/$branch" || return 0
    in=
    for base; do
        if git merge-base --is-ancestor "$branch" "$base"; then in=1; break; fi
    done
    if [ -z "$in" ]; then
        keep "$branch: it has commits that are not in $*"
        return 0
    fi
    path=$(git worktree list --porcelain | awk -v ref="branch refs/heads/$branch" '/^worktree / { p = substr($0, 10) } $0 == ref { print p }')
    if [ "$path" = "$main" ]; then
        keep "$branch: the main checkout is on it (switch it to dev, then run this again)"
        return 0
    fi
    if [ -n "$path" ]; then
        if [ -n "$(git -C "$path" status --porcelain)" ]; then
            keep "$branch and $path: the worktree has uncommitted changes"
            return 0
        fi
        git worktree remove "$path"
        echo "finish.sh: removed $path"
        # why: a script cannot move its caller's shell out of the directory it just removed, so it says where to go
        case $caller/ in "$path"/*) echo "finish.sh: your shell was in $path; cd $main" ;; esac
    fi
    git branch -q -D "$branch"
    echo "finish.sh: deleted $branch"
}

# update_dev: local dev to origin/dev, fast-forward only, in whichever checkout has it
update_dev() {
    path=$(git worktree list --porcelain | awk '/^worktree / { p = substr($0, 10) } $0 == "branch refs/heads/dev" { print p }')
    if [ -n "$path" ]; then
        git -C "$path" merge -q --ff-only origin/dev || keep "dev: it cannot fast-forward to origin/dev in $path"
    elif git show-ref --verify --quiet refs/heads/dev; then
        git fetch -q . origin/dev:dev || keep "dev: it cannot fast-forward to origin/dev"
    fi
}

if [ -n "$sweep" ]; then
    git fetch -q --prune origin
    # why: a for loop, not a pipe into while, so keep() sets kept in this shell; branch names hold no spaces
    for branch in $(git for-each-ref --format='%(refname:short) %(upstream:track)' refs/heads | sed -n 's/ \[gone\]$//p'); do
        # why: clean_up itself skips dev, master and the milestone branches
        # shellcheck disable=SC2046 # branch names hold no spaces
        clean_up "$branch" origin/dev $(git for-each-ref --format='%(refname:short)' 'refs/remotes/origin/milestone/*')
    done
    update_dev
    # why: a branch kept on a sweep is reported, not a failure: an unmerged gone branch is someone's choice to keep
    exit 0
fi

# rank <tier>: review tiers in order, so an approval at a lower tier than the head's does not count
rank() {
    case $1 in skip) echo 0 ;; light) echo 1 ;; deep) echo 3 ;; *) echo 2 ;; esac
}

view() {
    gh pr view "$pr" --json number,state,isDraft,author,baseRefName,headRefName,headRefOid,reviews,statusCheckRollup,mergeStateStatus,closingIssuesReferences
}

# conflict: exit 1 when the pull request is in conflict with its base, since auto-merge never merges it then
conflict() {
    [ "$(printf '%s' "$json" | jq -r .mergeStateStatus)" = DIRTY ] || return 0
    echo "finish.sh: #$pr is in conflict with $base; merge $base into its branch, resolve, push, and run this again" >&2
    exit 1
}
json=$(view)
state=$(printf '%s' "$json" | jq -r .state)
base=$(printf '%s' "$json" | jq -r '.baseRefName // "dev"')

if [ "$state" = OPEN ]; then
    # why: a milestone's branch merges into dev only once all of the milestone's work is finished (ADR 0024, #1199); asked before the
    # draft check, whose advice to mark the pull request ready would be wrong here
    m=$(printf '%s' "$json" | jq -r .headRefName | sed -n 's|^milestone/\([0-9][0-9]*\)-.*|\1|p')
    if [ -n "$m" ] && [ "$base" = dev ]; then
        open=$(gh api "repos/{owner}/{repo}/milestones/$m" | jq -r '.open_issues // empty') || open=
        # why: a lookup that failed must stop the merge like an open issue does, never pass as none
        case $open in
            '' | *[!0-9]*) echo "finish.sh: could not read milestone $m, so #$pr is not merged" >&2; exit 1 ;;
            0) ;;
            *)
                echo "finish.sh: milestone $m has $open open issues (gh issue list --milestone $m); its branch merges into dev only once they are closed" >&2
                exit 1
                ;;
        esac
    fi
    if [ "$(printf '%s' "$json" | jq -r .isDraft)" = true ]; then
        echo "finish.sh: #$pr is a draft; mark it ready once the review findings are applied (gh pr ready $pr)" >&2
        exit 1
    fi
    # why: only the author's account posts the reviewer's verdict; a review by anyone else must not open the merge
    verdict=$(printf '%s' "$json" | jq -r '.headRefOid as $head | .author.login as $me | ([.reviews[] | select(.author.login == $me)] | last) // {}
        | select(.commit.oid == $head) | .body | split("\n")[0]')
    # why: the base's copy of review-tier.sh decides, so a pull request that changes it never decides its own review; for a milestone
    # base, dev's copy decides, the one the reviewer runs from the main checkout, since a milestone branch can lag behind dev's rules
    # and its rounds (#1097). Without a copy, or with a diff it cannot read, the head counts as code
    tier_ref=$base
    case $base in milestone/*) git fetch -q origin dev 2> /dev/null || true; git cat-file -e origin/dev:scripts/dev/review-tier.sh 2> /dev/null && tier_ref=dev ;; esac
    [ "$tier_ref" != "$base" ] || git fetch -q origin "$base" 2> /dev/null || true
    out=$(git show "origin/$tier_ref:scripts/dev/review-tier.sh" 2> /dev/null | sh -s -- --pr "$pr" 2> /dev/null) || out=''
    tier=$(printf '%s\n' "$out" | sed -n 's/^tier=//p')
    [ -n "$tier" ] || tier=standard
    # why: a base copy older than the rounds (#1088) prints no review=, and then the round needs the pull request's tier
    need=$(printf '%s\n' "$out" | sed -n 's/^review=//p')
    [ -n "$need" ] || need=$tier
    since=$(printf '%s\n' "$out" | sed -n 's/^since=/, the change since /p')
    case $verdict in
        "Verdict: approve"*)
            # why: GitHub attaches a review to the head when it is posted, so a push during the review would carry the approval to
            # code the reviewer never read; the commit the verdict names must be the head (#1088). A verdict that names no commit passes,
            # since "$named"* then matches any head
            named=$(printf '%s' "$verdict" | sed -n 's/.*commit \([0-9a-f]\{7,40\}\).*/\1/p')
            case $(printf '%s' "$json" | jq -r .headRefOid) in
                "$named"*) ;;
                *)
                    echo "finish.sh: #$pr was approved at commit $named, not at its head; review the head again" >&2
                    exit 1
                    ;;
            esac
            # why: a verdict without a tier predates the tiers, when every review was a standard one
            reviewed=$(printf '%s' "$verdict" | sed -n 's/.*tier \([a-z]*\).*/\1/p')
            if [ "$(rank "${reviewed:-standard}")" -lt "$(rank "$need")" ]; then
                agent=reviewer-$need
                [ "$need" != standard ] || agent=reviewer
                echo "finish.sh: #$pr was approved at tier ${reviewed:-standard}, but its head needs $need$since; run $agent" >&2
                exit 1
            fi
            ;;
        "Verdict: request changes"*) echo "finish.sh: #$pr has findings to fix first: $verdict" >&2; exit 1 ;;
        "")
            if [ "$tier" != skip ]; then
                agent=reviewer-$need
                [ "$need" != standard ] || agent=reviewer
                echo "finish.sh: #$pr has no review of its head, which needs $need$since (origin/$tier_ref's review-tier.sh); run $agent" >&2
                exit 1
            fi
            ;;
        *) echo "finish.sh: #$pr has a review whose first line is not a verdict: $verdict" >&2; exit 1 ;;
    esac
    # why: risk no longer holds the merge for a person, since one person makes every change; the label shows it in the list
    case $verdict in
        *"risk high"*) gh pr edit "$pr" --add-label risk:high > /dev/null 2>&1 || echo "finish.sh: could not label #$pr risk:high" >&2 ;;
        *"risk low"*) gh pr edit "$pr" --remove-label risk:high > /dev/null 2>&1 || true ;;
    esac
    conflict
    # why: auto-merge stays queued across pushes; tying it to the reviewed head keeps a later, unreviewed push from merging
    gh pr merge "$pr" --auto --merge --match-head-commit "$(printf '%s' "$json" | jq -r .headRefOid)"
    echo "finish.sh: auto-merge queued for #$pr; GitHub merges it once the check passes"
    [ -n "$wait" ] || { echo "finish.sh: run sh scripts/dev/finish.sh $pr again once it merged, to clean up"; exit 0; }
    waited=0
    while [ "$state" = OPEN ]; do
        # why: auto-merge never fires on a failed check, so waiting on would never end; review and review-gate are ignored here
        # because finish.sh already verified the head's verdict and review.yml may still be refreshing the status
        if printf '%s' "$json" | jq -e '[.statusCheckRollup[] | select((.name // .context // "") != "review" and (.name // .context // "") != "review-gate") | .conclusion // .state] | any(. == "FAILURE" or . == "CANCELLED" or . == "ERROR")' > /dev/null; then
            echo "finish.sh: a check of #$pr failed, so it will not merge; see sh scripts/dev/ci.sh $pr" >&2
            exit 1
        fi
        conflict
        [ "$waited" -lt "$timeout" ] || { echo "finish.sh: #$pr did not merge within $timeout s; auto-merge stays queued" >&2; exit 1; }
        sleep "$interval"
        waited=$((waited + interval))
        json=$(view)
        state=$(printf '%s' "$json" | jq -r .state)
    done
fi

if [ "$state" != MERGED ]; then
    echo "finish.sh: #$pr is $state, not merged; nothing was cleaned up" >&2
    exit 1
fi
git fetch -q --prune origin
head=$(printf '%s' "$json" | jq -r .headRefName)
clean_up "$head" "origin/$base"
update_dev
issues=$(printf '%s' "$json" | jq -r '.closingIssuesReferences[].number')
# why: GitHub links and closes issues only for a pull request into the default branch; one into a milestone branch closes its own
own=$(printf '%s' "$head" | sed -n 's|^[a-z]*/\([0-9][0-9]*\)-.*|\1|p')
[ "$base" = dev ] || [ -z "$own" ] || issues="$issues
$own"
for issue in $(printf '%s\n' "$issues" | sort -u); do
    if [ "$(gh issue view "$issue" --json state | jq -r .state)" = OPEN ]; then
        gh issue close "$issue" --comment "Done in #$pr."
        echo "finish.sh: closed #$issue"
    fi
done
[ -z "$kept" ] || exit 1
