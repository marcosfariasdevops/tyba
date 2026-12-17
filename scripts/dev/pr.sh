#!/bin/sh
# Pushes the current branch and opens its pull request, so an agent runs one command (#695). A branch that has an open pull request
# is only pushed. Otherwise it opens a draft into dev, or into the integration branch of the issue's milestone (milestone/<m>-<slug>
# on origin, ADR 0024; a milestone without one stops it, #1199), titled like the issue in the branch name (<type>/<n>-<slug>) unless --title
# names one, with the body from --body-file and "Closes #n" first when the body does not already close or fix #n. The body ends with the line
# that says which tool generated it (AGENTS.md); the script does not add it. Prints the pull request's url, and on stderr the review
# tier of the pushed head with the reviewer agent to run (scripts/dev/review-tier.sh, which also labels it review:<tier>, #998).
# Usage: sh scripts/dev/pr.sh [--title <title>] [--body-file <file>]   (--body-file is needed for a new pull request)
set -eu
here=$(dirname "$0")
title=
body=
while [ $# -gt 0 ]; do
    case $1 in
        --title) title=$2; shift 2 ;;
        --body-file) body=$2; shift 2 ;;
        *) echo "pr.sh: unknown argument $1" >&2; exit 2 ;;
    esac
done
branch=$(git symbolic-ref --short -q HEAD) || { echo "pr.sh: HEAD is detached; switch to the work branch" >&2; exit 1; }
n=$(printf '%s' "$branch" | sed -n 's|^[a-z]*/\([0-9][0-9]*\)-.*|\1|p')
[ -n "$n" ] || { echo "pr.sh: $branch is not a <type>/<n>-<slug> branch (never dev or master)" >&2; exit 1; }

open=$(gh pr list --head "$branch" --state open --json number,url,baseRefName)
existing=$(printf '%s' "$open" | jq -r '.[0].url // empty')
[ -n "$existing" ] || [ -f "$body" ] || { echo "pr.sh: a new pull request needs --body-file <file>" >&2; exit 1; }
# why: the base is settled before the push, so a refused pull request leaves nothing on origin
if [ -z "$existing" ]; then
    issue=$(gh issue view "$n" --json title,milestone)
    [ -n "$title" ] || title=$(printf '%s' "$issue" | jq -r .title)
    base=dev
    milestone=$(printf '%s' "$issue" | jq -r '.milestone.number // empty')
    if [ -n "$milestone" ]; then
        # why: the trailing dash keeps milestone 1 from matching milestone/10-...
        integration=$(git ls-remote --heads origin "refs/heads/milestone/$milestone-*" | sed -n '1s|.*refs/heads/||p')
        # why: a milestone's work reaches dev only through its integration branch (#1199)
        [ -n "$integration" ] || { echo "pr.sh: milestone $milestone of #$n has no integration branch; run sh scripts/dev/milestone.sh start $milestone" >&2; exit 1; }
        base=$integration
    fi
fi
git push -q -u origin "$branch"
# tier <url> <base>: the review tier of the pushed head against its base, and the tier this round needs (#1088), on stderr; the head
# is the local one, since GitHub's can lag a push just made. A failure only warns, since finish.sh recomputes it
tier() {
    git fetch -q origin "$2" 2> /dev/null || true
    sh "$here/review-tier.sh" --pr "${1##*/}" --head "$(git rev-parse HEAD)" >&2 ||
        echo "pr.sh: no review tier; run sh scripts/dev/review-tier.sh --pr ${1##*/}" >&2
}
if [ -n "$existing" ]; then
    echo "$existing"
    tier "$existing" "$(printf '%s' "$open" | jq -r '.[0].baseRefName // "dev"')"
    exit 0
fi

text=$(mktemp)
trap 'rm -f "$text"' EXIT
if grep -Eqi "(close[sd]?|fix(e[sd])?|resolve[sd]?) #$n([^0-9]|$)" "$body"; then
    cat "$body" > "$text"
else
    { printf 'Closes #%s\n\n' "$n"; cat "$body"; } > "$text"
fi
url=$(gh pr create --base "$base" --draft --title "$title" --body-file "$text")
echo "$url"
tier "$url" "$base"
