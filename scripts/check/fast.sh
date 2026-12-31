#!/bin/sh
# Runs the CI checks that take seconds, so a push does not wait a CI run to learn about a commit header, a doc link or a line
# ktlint would format (#681). CI still runs all of them; the compile runs after it in the pre-push hook (scripts/check/compile.sh), and
# Gradle tests, detekt and Android lint stay in CI (docs/testing.md).
# - the commit lint and the test-commit lint on <base>..HEAD
# - scripts/check/docs.sh and scripts/check/agents.sh
# - scripts/check/verification.sh: a dependency change carries gradle/verification-metadata.xml
# - the shell tests of scripts/dev/tests and scripts/ci when a path they read changed (the checks job's conditions; it runs the
#   gate, fixed commit, pr-agent trigger and desktop paths tests every time, this script when scripts/ci or .github changed)
# - ktlint on the Kotlin files Spotless checks (<module>/src/**/*.kt, <module>/*.gradle.kts and the root *.gradle.kts) that differ from the merge base,
#   at the version in gradle/libs.versions.toml, with the rules in .editorconfig (Spotless reads the same file)
# Usage: sh scripts/check/fast.sh [--fix] [<base ref>]   (default base: origin/dev)
#        sh scripts/check/fast.sh --pin   (CI: fails when the ktlint pin below is not the version in gradle/libs.versions.toml)
# --fix first regenerates what a script owns (docs/adr/README.md from scripts/check/adr-index.sh, and scripts/check/agents.sh --write),
# then lets ktlint format those files in place instead of only reporting them. The pre-push hook runs it without --fix.
set -eu
cd "$(git rev-parse --show-toplevel)"

# why: the jar runs with the user's rights, so it must be the exact file that was reviewed; a ktlint bump updates this pin, and
# the CI checks job runs --pin so a bump that forgets it fails there
pinned=1.8.0
sha256=369ad2b789f95a011f807e1fcb690ccef80bd7cd014fd139e73ae82dcc0baeab
version=$(sed -n 's/^ktlint = "\(.*\)"$/\1/p' gradle/libs.versions.toml)
if [ "${1:-}" = --pin ]; then
    [ "$version" = "$pinned" ] && exit 0
    echo "fast.sh pins ktlint $pinned, gradle/libs.versions.toml has $version: update pinned and sha256 in scripts/check/fast.sh (the .sha256 next to the jar on Maven Central)" >&2
    exit 1
fi

fix=
[ "${1:-}" = --fix ] && { fix=--format; shift; }
ref=${1:-origin/dev}
base=$(git merge-base "$ref" HEAD) || { echo "fast.sh: no merge base with $ref; run git fetch origin, or pass a base ref" >&2; exit 1; }
failed=

# why: these files are generated, so an agent should never type the commands that regenerate them
if [ -n "$fix" ]; then
    index=$(sh scripts/check/adr-index.sh)
    [ "$index" = "$(cat docs/adr/README.md)" ] || { printf '%s\n' "$index" > docs/adr/README.md; echo "fast.sh: regenerated docs/adr/README.md"; }
    sh scripts/check/agents.sh --write > /dev/null 2>&1 || true
fi

run() {
    name=$1
    shift
    "$@" || failed="$failed $name"
}

run commits sh scripts/check/commits.sh "$base..HEAD"
run test-commits sh scripts/check/test-commits.sh "$base..HEAD"
run scopes python3 scripts/check/scopes.py
run docs sh scripts/check/docs.sh "$base"
run agents sh scripts/check/agents.sh
run verification sh scripts/check/verification.sh "$base"

# why: the shell tests take seconds and the checks job runs them on the same paths (ci.yml), so a red one costs a CI run (#1022);
# their output shows only when one fails
# why: the committed range, as the checks job reads it; the working tree would count a file a test regenerated in its own copy
changed() { ! git diff --quiet "$base" HEAD -- "$@"; }
# why: a git hook exports GIT_DIR and friends, which would point the tests' throwaway repositories at this one
quiet() {
    # shellcheck disable=SC2046 # one name per word
    out=$(unset $(git rev-parse --local-env-vars); "$@" 2>&1) || {
        printf '%s\n' "$out" >&2
        return 1
    }
}
if changed scripts/dev scripts/check scripts/hooks scripts/release .claude/hooks .claude/settings.json .github/workflows/cache-cleanup.yml .github/workflows/review.yml; then
    for t in scripts/dev/tests/*-test.sh; do [ -f "$t" ] && run "$(basename "$t" .sh)" quiet sh "$t"; done
fi
if changed scripts/ci/affected.sh scripts/ci/affected-test.sh '*.gradle.kts'; then run affected-test quiet sh scripts/ci/affected-test.sh; fi
if changed scripts/ci/nightly.sh scripts/ci/nightly-test.sh scripts/ci/affected.sh .github/workflows/release.yml .github/workflows/ios.yml .github/workflows/nightly-report.yml '*.gradle.kts'; then run nightly-test quiet sh scripts/ci/nightly-test.sh; fi
if changed scripts/ci .github; then
    run gate-test quiet sh scripts/ci/gate-test.sh
    run fixed-commit-test quiet sh scripts/ci/fixed-commit-test.sh
    run pr-agent-trigger-test quiet sh scripts/ci/pr-agent-trigger-test.sh
    run desktop-paths-test quiet sh scripts/ci/desktop-paths-test.sh
fi

# why: the same files Spotless's kotlin and kotlinGradle targets cover in each subproject (build.gradle.kts), in build-logic's convention
# project (#756) and the root project's build scripts; spikes are no subprojects, so CI formats nothing there
# why: the pattern also takes an include behind a condition, as iosApp's `if (...) include(":iosApp")`: CI's ios job checks its format (#1750)
modules=$(sed -n 's/^\(if (.*) \)\{0,1\}include(\(.*\))$/\2/p' settings.gradle.kts | tr -d '": ' | tr ',' '\n' | paste -sd '|' -)
[ -n "$modules" ] || { echo "fast.sh: found no one-line include(...) in settings.gradle.kts, so it cannot tell which Kotlin files Spotless checks" >&2; exit 1; }
files=$({ git diff --name-only --diff-filter=d "$base" -- '*.kt' '*.kts'; git ls-files --others --exclude-standard -- '*.kt' '*.kts'; } |
    grep -E "^(build\.gradle\.kts|settings\.gradle\.kts|(build-logic/convention|$(printf '%s' "$modules" | tr -d ':'))/(src/.*\.kt|[^/]*\.gradle\.kts))$" || true)

ktlint() {
    if [ "$version" != "$pinned" ]; then
        echo "fast.sh: ktlint $version in gradle/libs.versions.toml, but this script pins $pinned: update pinned and sha256 (the .sha256 next to the jar on Maven Central)" >&2
        return 1
    fi
    command -v java >/dev/null || { echo "fast.sh: ktlint needs java on PATH (git push --no-verify skips this hook; CI still checks)" >&2; return 1; }
    jar=${XDG_CACHE_HOME:-$HOME/.cache}/tyba/ktlint-cli-$version-all.jar
    if [ ! -f "$jar" ]; then
        mkdir -p "$(dirname "$jar")"
        curl -fsSL --retry 3 -o "$jar.part" "https://repo1.maven.org/maven2/com/pinterest/ktlint/ktlint-cli/$version/ktlint-cli-$version-all.jar" || {
            rm -f "$jar.part"
            echo "fast.sh: could not download ktlint (offline? git push --no-verify skips this hook; CI still checks)" >&2
            return 1
        }
        echo "$sha256  $jar.part" | sha256sum -c --quiet - || { rm -f "$jar.part"; return 1; }
        mv "$jar.part" "$jar"
    fi
    # why: ktlint's bundled Kotlin compiler calls sun.misc.Unsafe, which JDK 24 and later warn about on every run
    unsafe=
    java --sun-misc-unsafe-memory-access=allow -version >/dev/null 2>&1 && unsafe=--sun-misc-unsafe-memory-access=allow
    # shellcheck disable=SC2086 # one argument per file; the paths hold no spaces (Spotless targets)
    java $unsafe -jar "$jar" --relative $fix $files
}

if [ -n "$files" ]; then
    run ktlint ktlint
fi

if [ -n "$failed" ]; then
    echo "fast.sh failed:$failed" >&2
    case $failed in *verification*) [ -n "$fix" ] || echo "run sh scripts/dev/verification.sh, then commit gradle/verification-metadata.xml and gradle/verification-keyring.keys" >&2 ;; esac
    case $failed in *ktlint*) [ -n "$fix" ] || echo "run sh scripts/check/fast.sh --fix to format the Kotlin files, then commit" >&2 ;; esac
    exit 1
fi
echo "fast.sh: passed"
