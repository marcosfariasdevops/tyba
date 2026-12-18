#!/bin/sh
# Evaluates the review gate for a pull request from the trusted checkout's scripts/dev/review-tier.sh (#1263).
# Prints a one-line status summary on stdout and exits 0 only when the head needs no review (skip) or has an approving
# verdict by the author or a trusted collaborator at the tier this round needs, naming the head commit when a commit is named.
# Usage: sh scripts/check/review-gate.sh --pr <n> [--head <sha>]
set -eu
pr=''
head=''
while [ $# -gt 0 ]; do
    case $1 in
        --pr) pr=$2; shift 2 ;;
        --head) head=$2; shift 2 ;;
        *) echo "usage: $0 --pr <n> [--head <sha>]" >&2; exit 2 ;;
    esac
done
[ -n "$pr" ] || { echo "usage: $0 --pr <n> [--head <sha>]" >&2; exit 2; }

root=$(cd "$(dirname "$0")/../.." && pwd)
rank() {
    case $1 in skip) echo 0 ;; light) echo 1 ;; deep) echo 3 ;; *) echo 2 ;; esac
}

json=$(gh pr view "$pr" --json author,baseRefName,headRefOid,reviews) || {
    echo "review-gate: could not read #$pr"
    exit 1
}
[ -n "$head" ] || head=$(printf '%s' "$json" | jq -r '.headRefOid // empty')
[ -n "$head" ] || { echo "review-gate: #$pr has no head commit"; exit 1; }

# why: review.yml runs with pull-requests: read, so --no-label skips the optional label edit
out=$(sh "$root/scripts/dev/review-tier.sh" --pr "$pr" --head "$head" --no-label 2> /dev/null) || out=''
tier=$(printf '%s\n' "$out" | sed -n 's/^tier=//p')
[ -n "$tier" ] || tier=standard
need=$(printf '%s\n' "$out" | sed -n 's/^review=//p')
[ -n "$need" ] || need=$tier
agent=reviewer-$need
[ "$need" != standard ] || agent=reviewer

# why: only the PR author or repository maintainers/collaborators may satisfy the review gate; dismissed reviews are ignored
verdict=$(printf '%s' "$json" | jq -r --arg head "$head" '.author.login as $me
    | ([.reviews[]? | select(.state != "DISMISSED" and (.author.login == $me or .authorAssociation == "OWNER" or .authorAssociation == "MEMBER" or .authorAssociation == "COLLABORATOR"))] | last) // {}
    | select((.commit.oid // "") == $head) | (.body // "") | split("\n")[0] // ""')

case $verdict in
    "Verdict: approve"*)
        named=$(printf '%s' "$verdict" | sed -n 's/.*commit \([0-9a-f]\{7,40\}\).*/\1/p')
        if [ -n "$named" ]; then
            case $head in
                "$named"*) ;;
                *)
                    echo "review-gate: #$pr verdict names commit $named, not head ${head%"${head#????????????}"}"
                    exit 1
                    ;;
            esac
        fi
        reviewed=$(printf '%s' "$verdict" | sed -n 's/.*tier \([a-z]*\).*/\1/p')
        reviewed=${reviewed:-standard}
        if [ "$(rank "$reviewed")" -lt "$(rank "$need")" ]; then
            echo "review-gate: #$pr approved at $reviewed, but needs $need (run $agent)"
            exit 1
        fi
        echo "review-gate: #$pr approved at $reviewed for head ${head%"${head#????????????}"}"
        exit 0
        ;;
    "Verdict: request changes"*)
        echo "review-gate: #$pr has findings to fix before merge"
        exit 1
        ;;
    "")
        if [ "$tier" = skip ]; then
            echo "review-gate: #$pr needs no review (skip)"
            exit 0
        fi
        echo "review-gate: #$pr needs $need review (run $agent)"
        exit 1
        ;;
    *)
        echo "review-gate: #$pr latest review has no valid verdict first line"
        exit 1
        ;;
esac
