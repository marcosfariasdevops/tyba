#!/bin/sh
# Keeps master, dev and the tags the same on the local Forgejo (origin) and the public GitLab mirror (gitlab): each branch
# fast-forwards in whichever direction is behind, and tags go both ways. Nothing is forced; a branch that diverged fails
# the run. scripts/dev/setup.sh --sync-timer runs it every 10 minutes (tyba-sync.timer). sh scripts/release/sync-public.sh
set -eu
cd "$(dirname "$0")/../.."
local=${SYNC_LOCAL:-origin} public=${SYNC_PUBLIC:-gitlab}
git fetch -q "$local"
git fetch -q "$public"
status=0
for branch in master dev; do
  l=$(git rev-parse -q --verify "refs/remotes/$local/$branch" || true)
  p=$(git rev-parse -q --verify "refs/remotes/$public/$branch" || true)
  if [ "$l" = "$p" ]; then
    echo "$branch: in sync"
  elif [ -z "$p" ] || { [ -n "$l" ] && git merge-base --is-ancestor "$p" "$l"; }; then
    git push -q --no-verify "$public" "$l:refs/heads/$branch" && echo "$branch: $public fast-forwarded to $(git rev-parse --short "$l")"
  elif [ -z "$l" ] || git merge-base --is-ancestor "$l" "$p"; then
    git push -q --no-verify "$local" "$p:refs/heads/$branch" && echo "$branch: $local fast-forwarded to $(git rev-parse --short "$p")"
  else
    echo "$branch: $local and $public diverged; merge them by hand" >&2
    status=1
  fi
done
for remote in "$local" "$public"; do
  git push -q --no-verify --tags "$remote" || { echo "tags: cannot push to $remote" >&2; status=1; }
done
exit $status
