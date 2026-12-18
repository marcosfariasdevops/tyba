#!/bin/sh
# Fails when a non-merge commit in the range has a non-Conventional Commits header, a malformed Co-Authored-By trailer,
# or no issue reference (#n) on a non-revert commit. Usage: sh scripts/check/commits.sh origin/dev..HEAD
set -eu
cd "$(git rev-parse --show-toplevel)"
bad=0
for sha in $(git rev-list --no-merges "$1"); do
  header=$(git log -1 --format=%s "$sha")
  if ! printf '%s\n' "$header" | sh scripts/check/commit-header.sh 2>/dev/null; then
    echo "$(git log -1 --format='%h %s' "$sha")"
    bad=1
    continue
  fi
  body=$(git log -1 --format=%B "$sha")
  if printf '%s\n' "$body" | grep -Eiq '^Co-Authored-By:'; then
    if ! printf '%s\n' "$body" | grep -Eiq '^Co-Authored-By: [^<>]+ <[^ <>@]+@[^ <>@]+\.[^ <>@]+>$'; then
      echo "$(git log -1 --format='%h %s' "$sha") has a malformed Co-Authored-By trailer"
      bad=1
    fi
  fi
  case $header in 'Revert "'*) continue ;; esac
  if ! printf '%s\n' "$body" | grep -Eq '(^|[^[:alnum:]])#[0-9]+([^[:alnum:]_]|$)'; then
    echo "$(git log -1 --format='%h %s' "$sha") has no issue reference"
    bad=1
  fi
done
[ "$bad" = 0 ] || { echo "commits must use Conventional Commits headers, carry Refs #n, and use valid Co-Authored-By trailers when present (scripts/check/commit-header.sh)" >&2; exit 1; }
