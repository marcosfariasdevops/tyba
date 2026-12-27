#!/bin/sh
# The integration branch of a milestone (ADR 0024, #964): its pull requests go into milestone/<m>-<slug> under the light gate, and
# the branch reaches dev through one pull request under the full gate.
# - start <m>: makes milestone/<m>-<slug> on origin from origin/dev, the slug from the milestone's title; an existing one is reported
# - sync <m>: opens a pull request from dev into the branch, so the milestone's work meets what landed in dev meanwhile
# - finish <m>: opens the draft pull request from the branch into dev, which runs the full gate. Run it per wave of merged work, not
#   only at the end: test and static-check failures surface only there and in a preview (preview.sh)
# An open pull request for the same head and base is reported, not opened again. Prints the branch or the pull request's url.
# Usage: sh scripts/dev/milestone.sh start|sync|finish <m> [--body-file <file>] [--dry-run]   (sync and finish need --body-file;
#        --dry-run prints what it would do and changes nothing)
set -eu
cmd=
m=
body=
dry=
usage="usage: sh scripts/dev/milestone.sh start|sync|finish <m> [--body-file <file>] [--dry-run]"
while [ $# -gt 0 ]; do
    case $1 in
        --body-file) [ $# -ge 2 ] || { echo "$usage" >&2; exit 2; }; body=$2; shift 2 ;;
        --dry-run) dry=1; shift ;;
        -*) echo "milestone.sh: unknown option $1" >&2; exit 2 ;;
        *) if [ -z "$cmd" ]; then cmd=$1; else m=$1; fi; shift ;;
    esac
done
case $cmd in start | sync | finish) ;; *) echo "$usage" >&2; exit 2 ;; esac
case $m in '' | *[!0-9]*) echo "$usage" >&2; exit 2 ;; esac

# why: the trailing dash keeps milestone 1 from matching milestone/10-...
branch=$(git ls-remote --heads origin "refs/heads/milestone/$m-*" | sed -n '1s|.*refs/heads/||p')

if [ "$cmd" = start ]; then
    if [ -n "$branch" ]; then
        echo "milestone.sh: milestone $m already has $branch" >&2
        echo "$branch"
        exit 0
    fi
    milestone=$(gh api "repos/{owner}/{repo}/milestones/$m")
    [ "$(printf '%s' "$milestone" | jq -r .state)" = open ] || { echo "milestone.sh: milestone $m is not open" >&2; exit 1; }
    # why: the words that carry the meaning, at most four, as start.sh names a work branch
    slug=$(printf '%s' "$milestone" | jq -r .title | tr 'A-Z' 'a-z' | tr -cs 'a-z0-9' '\n' |
        grep -vxE 'a|an|the|to|of|and|or|for|in|on|by|with|it|its|is|from|into|at|as|' | head -n 4 | paste -sd - -)
    [ -n "$slug" ] || { echo "milestone.sh: the title of milestone $m leaves no word for the branch name" >&2; exit 1; }
    branch=milestone/$m-$slug
    git fetch -q origin dev
    if [ -n "$dry" ]; then
        echo "milestone.sh: would push origin/dev ($(git rev-parse --short origin/dev)) to $branch" >&2
    else
        git push -q origin "refs/remotes/origin/dev:refs/heads/$branch"
        echo "milestone.sh: made $branch from origin/dev" >&2
    fi
    echo "$branch"
    exit 0
fi

[ -n "$branch" ] || { echo "milestone.sh: milestone $m has no integration branch; run sh scripts/dev/milestone.sh start $m" >&2; exit 1; }
if [ "$cmd" = sync ]; then
    head=dev base=$branch title="chore(milestone): sync dev into $branch" draft=
else
    head=$branch base=dev title="chore(milestone): merge $branch into dev" draft=--draft
fi
existing=$(gh pr list --head "$head" --base "$base" --state open --json url | jq -r '.[0].url // empty')
if [ -n "$existing" ]; then
    echo "milestone.sh: $head into $base is open already" >&2
    echo "$existing"
    exit 0
fi
[ -f "$body" ] || { echo "milestone.sh: $cmd needs --body-file <file>" >&2; exit 1; }
if [ -n "$dry" ]; then
    echo "milestone.sh: would open \"$title\" from $head into $base${draft:+ as a draft}" >&2
    exit 0
fi
# shellcheck disable=SC2086 # draft is one flag or nothing
gh pr create --base "$base" --head "$head" $draft --title "$title" --body-file "$body"
