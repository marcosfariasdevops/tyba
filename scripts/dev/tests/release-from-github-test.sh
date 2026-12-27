#!/bin/sh
# why: scripts/release/from-github.sh tags a release with nobody at a terminal, so it must refuse whenever GitHub would not wait for the
# owner's approval, and tag only the version whose notes the owner read (#1687)
# Usage: sh scripts/dev/tests/release-from-github-test.sh
. "$(dirname "$0")/lib.sh"

# release_repo <required reviewers>: a clone on master with v0.9.0 and a feature after it, and an environment with that many reviewers
release_repo() {
    # why: new_repo deletes the last repository, which is the current directory
    cd "$tmp"
    new_repo
    git switch -q -c master origin/master
    mkdir -p scripts/release
    cp "$scripts"/release/*.sh scripts/release/
    git add -A
    git commit -q -m "chore: release scripts"
    git tag -a v0.9.0 -m "v0.9.0"
    git commit -q --allow-empty -m "feat(player): resume where you stopped"
    git push -q origin master v0.9.0
    gh_rule 0 'api *environments/release*' "echo $1"
    gh_rule 0 'workflow run *' ':'
    gh_rule 0 'api *workflows/ci.yml/runs*' 'sed -n 1p "$FAKE_GH/ci"; [ "$(wc -l < "$FAKE_GH/ci")" -le 1 ] || sed -i 1d "$FAKE_GH/ci"'
    printf 'in_progress null\ncompleted success\n' > "$FAKE_GH/ci"
    : > "$tmp/summary"
    : > "$tmp/output"
}

run() {
    CI_INTERVAL=0 GITHUB_REPOSITORY=o/r GITHUB_REF=${ref:-refs/heads/master} GITHUB_STEP_SUMMARY="$tmp/summary" GITHUB_OUTPUT="$tmp/output" \
        sh scripts/release/from-github.sh "$@" > "$tmp/log" 2>&1
}

pushed() { git ls-remote --exit-code --tags origin "$1" > /dev/null; }

release_repo 1
expect "the preview passes" run preview
expect "the preview names the tag for the next job" has "$(cat "$tmp/output")" "tag=v0.10.0"
expect "the preview shows the notes" has "$(cat "$tmp/summary")" "resume where you stopped"
expect "the preview tags nothing" ! pushed v0.10.0
expect "the preview waits for ci.yml on the commit" [ "$(grep -c "ci.yml/runs?head_sha=$(git rev-parse HEAD)&event=push" "$FAKE_GH/calls")" = 2 ]
expect "the tag step passes" run tag v0.10.0
expect "the tag is on origin" pushed v0.10.0
expect "the tag holds the notes" has "$(git tag -l v0.10.0 --format='%(contents:body)')" "## Features"
expect "the release starts on the tag" gh_called 'workflow run release.yml --ref v0.10.0'

: > "$FAKE_GH/calls"
expect "a rerun after the tag exists passes" run tag v0.10.0
expect "a rerun starts the release again" gh_called 'workflow run release.yml --ref v0.10.0'

expect "nothing to release stops the preview" ! run preview

release_repo 1
echo 'completed failure' > "$FAKE_GH/ci"
expect "a commit whose ci.yml failed stops the preview" ! run preview
expect "the log says why" has "$(cat "$tmp/log")" "ci.yml did not pass on $(git rev-parse HEAD)"
expect "nobody is asked to approve it" ! has "$(cat "$tmp/output")" "tag="

release_repo 0
expect "an environment without a required reviewer stops the preview" ! run preview
expect "it names no tag" ! has "$(cat "$tmp/output")" "tag="
expect "it stops a rerun of the tag step alone" ! run tag v0.10.0
expect "that rerun pushes no tag" ! pushed v0.10.0

release_repo 1
ref=refs/heads/dev
expect "a run on another branch stops" ! run preview
ref=

release_repo 1
expect "a version other than the approved one is not tagged" ! run tag v0.11.0
expect "it pushes no tag" ! pushed v0.10.0
expect "it starts no release" ! gh_called 'workflow run *'

git tag -a v0.10.0 -m "v0.10.0" HEAD~1
expect "a tag on another commit is not released" ! run tag v0.10.0
expect "it starts no release for it" ! gh_called 'workflow run *'

finish_tests
