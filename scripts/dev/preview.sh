#!/bin/sh
# A preview pull request (AG-04 of the ci-optimization skill, #1550): a throwaway branch with several open pull requests merged
# together, opened as a draft into dev, since only a pull request into dev runs the full gate. It shows what the light gate leaves out
# before the branches are merged. It is never merged or reviewed; whoever made it closes it after its answer.
# - make <pr> <pr>...: merges the pull requests, which share one base (a milestone's branch or dev), onto that base, pushes
#   chore/<n>-gate-preview (n is the first one's issue) and opens the draft. Stops when a preview of that base is open already
# - refresh <preview> [<pr>...]: merges in what its base and its pull requests got since, and the pull requests named; without
#   anything new it pushes nothing. A push cancels the preview's running gate, so refresh after its answer
# - close <preview>: cancels its unfinished runs, closes it and deletes its branch
# A conflict, between two pull requests or with dev, stops make and refresh, which name the files and push nothing. The merges are made without a worktree
# or a local branch, so start.sh and pr.sh, which work on an issue's own branch, are not used. make prints the pull request's url.
# Usage: sh scripts/dev/preview.sh make <pr> <pr>... --body-file <file>   (the file ends with the line naming the tool, AGENTS.md)
#        sh scripts/dev/preview.sh refresh <preview> [<pr>...]
#        sh scripts/dev/preview.sh close <preview>
set -eu
usage() {
    echo "usage: sh scripts/dev/preview.sh make <pr> <pr>... --body-file <file> | refresh <preview> [<pr>...] | close <preview>" >&2
    exit 2
}
stop() {
    echo "preview.sh: $1" >&2
    exit 1
}
[ $# -gt 0 ] || usage
cmd=$1
shift
body=
prs=
while [ $# -gt 0 ]; do
    case $1 in
        --body-file) [ $# -ge 2 ] || usage; body=$2; shift 2 ;;
        '' | *[!0-9]*) usage ;;
        *) prs="$prs $1"; shift ;;
    esac
done
# why: each once, since make 51 51 names one pull request
# shellcheck disable=SC2086,SC2046 # numbers, one word each
set -- $(printf '%s\n' $prs | awk 'NF && !seen[$0]++')
case $cmd in
    make) [ $# -ge 2 ] || usage; [ -f "$body" ] || stop "make needs --body-file <file>" ;;
    refresh) [ $# -ge 1 ] || usage ;;
    close) [ $# = 1 ] || usage ;;
    *) usage ;;
esac
text=$(mktemp)
trap 'rm -f "$text"' EXIT

# read_preview <pr>: its state, branch, base and pull requests; anything but a preview stops the script
read_preview() {
    json=$(gh pr view "$1" --json state,headRefName,body)
    state=$(printf '%s' "$json" | jq -r .state)
    branch=$(printf '%s' "$json" | jq -r .headRefName)
    # why: exactly the name make gives, since a work branch such as chore/12-fix-gate-preview would be closed and deleted
    printf '%s\n' "$branch" | grep -Eqx 'chore/[0-9]+-gate-preview' || stop "#$1 is not a preview ($branch)"
    printf '%s' "$json" | jq -r .body | tr -d '\r' > "$text"
    # why: the first such line is the script's own; the given text comes after it
    line=$(sed -n '/^Preview of [^ ]*:/{p;q;}' "$text")
    base=$(printf '%s' "$line" | sed 's/^Preview of \([^ ]*\):.*/\1/')
    listed=$(printf '%s' "$line" | sed 's/^Preview of [^ ]*://' | tr -d '#')
}

# merge <commit> <what>: the tree of $tip merged with it in $merged, or stops on a conflict
merge() {
    merged=$(git merge-tree --write-tree --name-only --no-messages "$tip" "$1") && got=0 || got=$?
    [ "$got" -le 1 ] || stop "git could not merge $2"
    [ "$got" = 0 ] || stop "$2 conflicts with what was merged before it; nothing was pushed. Files:
$(printf '%s\n' "$merged" | sed 1d)"
}

# fits_dev: stops when the preview conflicts with dev
# why: GitHub starts no run for a pull request in conflict with its base, so ci.sh would wait for ever
fits_dev() {
    merge refs/remotes/origin/dev "dev (sync it into $base first)"
}

# add <commit> <what>: merges it into $tip
add() {
    ! git merge-base --is-ancestor "$1" "$tip" || return 0
    merge "$1" "$2"
    tip=$(git commit-tree "$merged" -p "$tip" -p "$1" -m "chore(gate): merge $2 into the preview")
}

# add_pr <pr>: merges its head, with $base set from the first one, $n from the first that names an issue and $names collecting them
add_pr() {
    json=$(gh pr view "$1" --json state,baseRefName,headRefName,isCrossRepository)
    head=$(printf '%s' "$json" | jq -r .headRefName)
    # why: a branch of this repository runs with its token and caches, which a fork's code must not get
    [ "$(printf '%s' "$json" | jq -r .isCrossRepository)" = false ] || stop "#$1 comes from a fork, so it is not merged into a branch here"
    into=$(printf '%s' "$json" | jq -r .baseRefName)
    if [ -z "$base" ]; then
        base=$into
        tip=$(git rev-parse -q --verify "origin/$base^{commit}") || stop "origin has no $base"
    fi
    [ "$into" = "$base" ] || stop "#$1 goes into $into, not into $base like the others"
    case $(printf '%s' "$json" | jq -r .state) in
        OPEN) ;;
        # why: a merged one comes in with the base
        MERGED) echo "preview.sh: #$1 is merged, so it comes with $base" >&2; return 0 ;;
        *) stop "#$1 is closed; close the preview and make a new one without it" ;;
    esac
    commit=$(git rev-parse -q --verify "refs/remotes/origin/$head^{commit}") || stop "origin has no $head (#$1)"
    add "$commit" "#$1"
    names="$names #$1"
    [ -n "$n" ] || n=$(printf '%s' "$head" | sed -n '/^milestone\//d; s|^[a-z]*/\([0-9][0-9]*\)-.*|\1|p')
}
base=
n=
names=

if [ "$cmd" = close ]; then
    read_preview "$1"
    if [ "$state" != OPEN ]; then
        # why: a later preview can have the same branch name
        newer=$(gh pr list --head "$branch" --state open --json url)
        newer=$(printf '%s' "$newer" | jq -r '.[0].url // empty')
        [ -z "$newer" ] || stop "#$1 is closed already, and $branch belongs to $newer now"
    fi
    runs=$(gh run list --branch "$branch" --limit 50 --json databaseId,status)
    # why: before the pull request closes, since closing it starts the run that deletes its caches
    for run in $(printf '%s' "$runs" | jq -r '.[] | select(.status != "completed") | .databaseId'); do
        # why: a run can end between the list and the cancel
        gh run cancel "$run" > /dev/null 2>&1 && echo "preview.sh: cancelled run $run" >&2 || echo "preview.sh: could not cancel run $run" >&2
    done
    [ "$state" != OPEN ] || gh pr close "$1" > /dev/null
    left=$(git ls-remote --heads origin "refs/heads/$branch")
    [ -z "$left" ] || git push -q origin --delete "$branch"
    echo "preview.sh: closed #$1 and deleted $branch" >&2
    exit 0
fi

git fetch -q --prune origin
if [ "$cmd" = refresh ]; then
    preview=$1
    shift
    read_preview "$preview"
    [ "$state" = OPEN ] || stop "#$preview is not open"
    [ -n "$base" ] || stop "the description of #$preview has no line \"Preview of <base>: #<pr>...\""
    old=$(git rev-parse -q --verify "refs/remotes/origin/$branch^{commit}") || stop "origin has no $branch"
    tip=$old
    into=$(git rev-parse -q --verify "refs/remotes/origin/$base^{commit}") || stop "origin has no $base"
    add "$into" "$base"
    # shellcheck disable=SC2086 # numbers, one word each
    for pr in $(printf '%s\n' $listed "$@" | awk 'NF && !seen[$0]++'); do add_pr "$pr"; done
    if [ "$tip" != "$old" ]; then
        fits_dev
        git push -q origin "$tip:refs/heads/$branch"
    fi
    # why: also without a push, so a named one whose commits are in already gets its later fixes on the next refresh
    if [ $# -gt 0 ]; then
        sed -i "0,/^Preview of [^ ]*:.*/s||Preview of $base:$names|" "$text"
        gh pr edit "$preview" --body-file "$text" > /dev/null
    fi
    if [ "$tip" = "$old" ]; then
        echo "preview.sh: #$preview has everything already; no run started" >&2
        exit 0
    fi
    echo "preview.sh: refreshed #$preview; sh scripts/dev/ci.sh $preview waits for its answer" >&2
    exit 0
fi

for pr; do add_pr "$pr"; done
[ "${names#*#*#}" != "$names" ] || stop "a preview needs two open pull requests"
[ -n "$n" ] || stop "no branch of these pull requests names an issue"
# why: one proof has one owner; a second preview of the same base would run the same gate beside it
open=$(gh pr list --state open --limit 100 --json url,headRefName,body)
open=$(printf '%s' "$open" | jq -r --arg base "$base" '.[] | select((.headRefName | test("^chore/[0-9]+-gate-preview$")) and (.body | contains("Preview of " + $base + ":"))) | .url')
[ -z "$open" ] || stop "$base has a preview already, $open: refresh it, or ask its owner"
branch=chore/$n-gate-preview
left=$(git ls-remote --heads origin "refs/heads/$branch")
[ -z "$left" ] || stop "origin still has $branch from an earlier preview; run close on that one first"
fits_dev
{
    printf 'Closes #%s\n\nPreview of %s:%s\n\n' "$n" "$base" "$names"
    # shellcheck disable=SC2016 # the backticks are Markdown
    printf 'Throwaway (`sh scripts/dev/preview.sh`): runs the full gate on these pull requests merged together. Never merge or review it; whoever made it closes it after its answer.\n\n'
    cat "$body"
} > "$text"
git push -q origin "$tip:refs/heads/$branch"
if ! url=$(gh pr create --base dev --head "$branch" --draft --title "chore(gate): preview of $base with$names (do not merge)" --body-file "$text"); then
    git push -q origin --delete "$branch"
    stop "gh pr create failed; $branch is deleted again"
fi
echo "$url"
echo "preview.sh: sh scripts/dev/ci.sh ${url##*/} waits for its answer; then sh scripts/dev/preview.sh close ${url##*/}" >&2
