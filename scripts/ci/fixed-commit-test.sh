#!/bin/sh
# why: a benchmark that builds the wrong tree or the old CI compares nothing, and one that takes a fork's commit runs it with this
# repository's secrets (#1543)
# Usage: sh scripts/ci/fixed-commit-test.sh
script=$(cd "$(dirname "$0")" && pwd)/fixed-commit.sh
. "$(dirname "$0")/../dev/tests/lib.sh"

# A benchmark is a workflow_dispatch and must save and delete no cache: every step of gradle-save asks for the event, and nothing else in the
# gate saves (actions/cache without /restore does, after the job)
github=$(cd "$(dirname "$script")/../../.github" && pwd)
expect "every step of gradle-save asks for a push" ! sh -c 'grep -E "^    - " "$1" | grep -Fvq "github.event_name == '"'push'"'"' _ "$github/actions/gradle-save/action.yml"
expect "gradle-save has steps" grep -Eq '^    - if:' "$github/actions/gradle-save/action.yml"
expect "nothing else in the gate saves a cache" ! grep -Eq 'uses: actions/cache(/save)?@' "$github/actions/gradle/action.yml" "$github/workflows/ci.yml"

new_repo
mkdir -p scripts/ci .github
echo old > .github/ci
echo old > scripts/ci/tool.sh
echo gone > scripts/ci/removed.sh
echo base > code
git add . && git commit -qm base
base=$(git rev-parse HEAD)
echo fixed > code
git commit -qam fixed
fixed=$(git rev-parse HEAD)
echo later > code
echo new > .github/ci
echo new > scripts/ci/tool.sh
git rm -q scripts/ci/removed.sh
cp "$script" scripts/ci/
git add . && git commit -qm later
git push -q origin dev
own=$(git rev-parse HEAD)

# fixed <clone> <commit>: runs the script in the clone
fixed() { (cd "$1" && FIXED_COMMIT=$2 FIXED_BASE=$base FIXED_BASE_REF=milestone/benchmark sh scripts/ci/fixed-commit.sh) > "$tmp/out" 2>&1; }

for kind in full shallow; do
    rm -rf "$tmp/job"
    if [ $kind = full ]; then git clone -q "file://$tmp/origin.git" "$tmp/job"; else git clone -q --depth 1 "file://$tmp/origin.git" "$tmp/job"; fi
    expect "$kind: it runs" fixed "$tmp/job" "$fixed"
    expect "$kind: HEAD is the fixed commit" [ "$(git -C "$tmp/job" rev-parse HEAD)" = "$fixed" ]
    expect "$kind: the code is the fixed commit's" [ "$(cat "$tmp/job/code")" = fixed ]
    expect "$kind: the workflows are the branch's" [ "$(cat "$tmp/job/.github/ci")" = new ]
    expect "$kind: scripts/ci is the branch's" [ "$(cat "$tmp/job/scripts/ci/tool.sh")" = new ]
    expect "$kind: a script the branch removed is gone" ! [ -e "$tmp/job/scripts/ci/removed.sh" ]
    expect "$kind: it names both commits" has "$(cat "$tmp/out")" "$fixed with the CI of $own"
    [ $kind = shallow ] || expect "the range holds only the fixed commit's change" [ "$(git -C "$tmp/job" diff --name-only origin/milestone/benchmark...HEAD)" = code ]
done

# A commit no branch holds, as a fork's pull request leaves in the repository
fork=$(git commit-tree -p "$own" -m fork "$own^{tree}")
git push -q origin "$fork:refs/pull/1/head"
rm -rf "$tmp/job"
git clone -q "file://$tmp/origin.git" "$tmp/job"
git -C "$tmp/job" fetch -q origin "$fork"
expect "a commit on no branch is refused" ! fixed "$tmp/job" "$fork"
expect "the refusal says why" has "$(cat "$tmp/out")" "is on no branch or tag"
expect "a branch name is refused" ! fixed "$tmp/job" dev
expect "an option is refused" ! fixed "$tmp/job" --force
finish_tests
