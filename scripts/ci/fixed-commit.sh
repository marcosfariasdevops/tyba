#!/bin/sh
# Puts a fixed commit in the working tree of a CI job and keeps .github and scripts/ci of the branch that runs it, so benchmark.yml measures
# this branch's CI on code that does not change (#1543). HEAD is the fixed commit; in a full clone origin/<base ref> becomes the base, which
# affected.sh and the checks compare with as on a pull request.
# Usage: FIXED_COMMIT=<sha> FIXED_BASE=<sha> FIXED_BASE_REF=<branch name> sh scripts/ci/fixed-commit.sh   (after actions/checkout)
set -eu
cd "$(dirname "$0")/../.."
: "${FIXED_COMMIT:?}" "${FIXED_BASE:?}" "${FIXED_BASE_REF:?}"
for sha in "$FIXED_COMMIT" "$FIXED_BASE"; do
    printf '%s\n' "$sha" | grep -Eqx '[0-9a-f]{40}' || { echo "fixed-commit.sh: not a full commit SHA: $sha" >&2; exit 2; }
done
own=$(git rev-parse HEAD)
if [ "$(git rev-parse --is-shallow-repository)" = true ]; then
    git fetch -q --depth=1 origin "$FIXED_COMMIT"
else
    # why: the checks job has every branch and tag, and the other jobs wait for it. GitHub also serves a fork's commits by SHA from this
    # repository; those must not run here with this repository's caches and secrets
    for sha in "$FIXED_COMMIT" "$FIXED_BASE"; do
        [ -n "$(git for-each-ref --contains "$sha" --count=1 2> /dev/null)" ] || { echo "fixed-commit.sh: $sha is on no branch or tag of this repository" >&2; exit 1; }
    done
    git update-ref "refs/remotes/origin/$FIXED_BASE_REF" "$FIXED_BASE"
fi
git checkout -q --detach "$FIXED_COMMIT"
rm -rf .github scripts/ci
git checkout -q "$own" -- .github scripts/ci
echo "fixed-commit.sh: $FIXED_COMMIT with the CI of $own"
