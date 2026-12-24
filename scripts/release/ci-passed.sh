#!/bin/sh
# Waits up to an hour for ci.yml's push run on a commit and fails unless it passed, so a release starts only from a green commit (#1752).
# tag-release.yml asks before the owner approves the notes, release.yml's gate again on the tag, which may come from a computer.
# Usage: sh scripts/release/ci-passed.sh <commit>   (needs gh and GITHUB_REPOSITORY; CI_INTERVAL is the seconds between looks, default 30)
set -eu
sha=${1:?usage: ci-passed.sh <commit>}
for _ in $(seq 1 120); do
  runs=$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/ci.yml/runs?head_sha=$sha&event=push" --jq '.workflow_runs[] | "\(.status) \(.conclusion)"')
  if printf '%s\n' "$runs" | grep -q '^completed success$'; then
    echo "ci.yml passed on $sha"
    exit 0
  fi
  if [ -n "$runs" ] && ! printf '%s\n' "$runs" | grep -qv '^completed '; then
    echo "ci.yml did not pass on $sha: fix master, then release again" >&2
    exit 1
  fi
  echo "waiting for ci.yml on $sha"
  sleep "${CI_INTERVAL:-30}"
done
echo "no finished ci.yml run on $sha after an hour" >&2
exit 1
