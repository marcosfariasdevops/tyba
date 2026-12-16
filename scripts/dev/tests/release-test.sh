#!/bin/sh
# why: scripts/release/tag.sh versions every release from the commits since the previous tag and keeps the notes' headings, and
# scripts/release/changelog.sh gives each release its own section in Settings > About (#1159)
# Usage: sh scripts/dev/tests/release-test.sh
. "$(dirname "$0")/lib.sh"

# release_repo: a repository on master with scripts/release, CHANGELOG.md up to 0.9.0, the v0.9.0 tag and an old alpha tag after it
release_repo() {
    rm -rf "$tmp/rel"
    git init -q -b master "$tmp/rel"
    cd "$tmp/rel"
    git config commit.gpgsign false
    git config tag.gpgsign false
    git config core.hooksPath /dev/null
    mkdir -p scripts/release
    cp "$scripts/release/tag.sh" "$scripts/release/changelog.sh" scripts/release/
    printf '# Changelog\n\nIntro.\n\n## 0.9.0 - 2026-11-21\n\n### Added\n\n- ui: old feature\n' > CHANGELOG.md
    git add -A
    git commit -q -m "chore: release 0.9.0"
    git tag -a v0.9.0 -m "Release 0.9.0"
    git commit -q --allow-empty -m "feat(ui): early feature"
    printf 'v0.10.0-alpha.1\n\n## Features\n\n- **ui:** early feature (abc1234)\n' | git tag -a --cleanup=verbatim v0.10.0-alpha.1 -F -
}

# release: runs tag.sh; prints its output
release() {
    sh scripts/release/tag.sh "$@" 2>&1
}

newest() {
    git -c versionsort.suffix=- tag -l 'v[0-9]*' --sort=-v:refname | head -n 1
}

notes() {
    git tag -l "$1" --format='%(contents:body)'
}

release_repo
git commit -q --allow-empty -m "feat(player): resume where you stopped"
git commit -q --allow-empty -m "fix(feed): keep the scroll position"
out=$(release) && code=0 || code=$?
expect "the first release exits 0" [ "$code" = 0 ]
expect "the first release after an alpha is the alpha's version, not another alpha" [ "$(newest)" = v0.10.0 ]
n=$(notes v0.10.0)
expect "the notes keep their headings" has "$n" "## Features"
expect "the notes keep the fixes heading" has "$n" "## Fixes"
expect "the first release lists every change since the last stable release" has "$n" "early feature"
expect "the notes list the new feature" has "$n" "resume where you stopped"
expect "the notes say nothing about alpha" ! has "$n" "alpha"

git commit -q --allow-empty -m "fix(sync): retry a dropped connection"
git commit -q --allow-empty -m "docs: explain sync"
release > /dev/null
expect "a fix bumps the patch" [ "$(newest)" = v0.10.1 ]
n=$(notes v0.10.1)
expect "the notes hold the new fix" has "$n" "retry a dropped connection"
expect "the notes leave out what the previous release had" ! has "$n" "resume where you stopped"
expect "the notes leave out commits that are not features, fixes or performance" ! has "$n" "explain sync"

git commit -q --allow-empty -m "feat(search): search by tag"
release > /dev/null
expect "a feature bumps the minor" [ "$(newest)" = v0.11.0 ]

git commit -q --allow-empty -m "feat(api)!: drop the v1 manifest"
release > /dev/null
expect "a breaking change bumps the minor below 1.0" [ "$(newest)" = v0.12.0 ]

git commit -q --allow-empty -m "chore: tidy"
out=$(release) && code=0 || code=$?
expect "nothing to release exits 0" [ "$code" = 0 ]
expect "nothing to release says so" has "$out" "nothing to release"
expect "nothing to release makes no tag" [ "$(newest)" = v0.12.0 ]

git commit -q --allow-empty -m "fix(ui): align the chips"
out=$(release --dry-run) && code=0 || code=$?
expect "--dry-run names the next release" has "$out" "v0.12.1"
expect "--dry-run makes no tag" [ "$(newest)" = v0.12.0 ]
release --channel alpha > /dev/null && code=0 || code=$?
expect "there is no --channel option" [ "$code" = 2 ]

log=$(sh scripts/release/changelog.sh)
expect "the changelog has a section per release" has "$log" "## 0.12.0 - "
expect "the changelog has the patch release" has "$log" "## 0.10.1 - "
expect "the changelog has the first release" has "$log" "## 0.10.0 - "
expect "the changelog keeps CHANGELOG.md's releases" has "$log" "## 0.9.0 - 2026-11-21"
expect "the changelog leaves out the alpha tags" ! has "$log" "alpha"
expect "the changelog turns the tag headings into types" has "$log" "### Fixes"
order=$(printf '%s\n' "$log" | sed -n 's/^## \([0-9.]*\) - .*/\1/p' | tr '\n' ' ')
expect "the changelog lists the newest release first" [ "$order" = "0.12.0 0.11.0 0.10.1 0.10.0 0.9.0 " ]
section=$(printf '%s\n' "$log" | sed -n '/^## 0.10.1 /,/^## 0.10.0 /p')
expect "a release's section holds only its own changes" ! has "$section" "resume where you stopped"

finish_tests
