#!/bin/sh
# SessionStart hook (.claude/settings.json): lists the merged work left on disk, so a new session sees it without being asked (#696).
# A local branch counts when its remote branch is gone (GitHub deletes it on merge) and it is in origin/dev; the worktree it sits in
# is named too. It reads only local refs, as of the last fetch, changes nothing and prints nothing when nothing is left.
set -eu
common=$(git rev-parse --path-format=absolute --git-common-dir 2> /dev/null) || exit 0
cd "$common/.."
git rev-parse -q --verify origin/dev > /dev/null || exit 0
list=
for branch in $(git for-each-ref --format='%(refname:short) %(upstream:track)' refs/heads | sed -n 's/ \[gone\]$//p'); do
    case $branch in dev | master) continue ;; esac
    git merge-base --is-ancestor "$branch" origin/dev || continue
    path=$(git worktree list --porcelain | awk -v ref="branch refs/heads/$branch" '/^worktree / { p = substr($0, 10) } $0 == ref { print p }')
    list="$list
- $branch${path:+ (worktree $path)}"
done
[ -n "$list" ] || exit 0
echo "Merged work is still on disk (as of the last fetch):$list"
echo "Run sh scripts/dev/finish.sh --sweep to remove it; it keeps a worktree with uncommitted changes."
