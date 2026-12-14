#!/bin/sh
# why: a git hook exports GIT_DIR, and fast.sh runs these tests from the pre-push hook; a test that inherited it ran git init --bare
# on the repository it names and set core.bare and core.hooksPath there (#1022)
# Usage: sh scripts/dev/tests/hook-env-test.sh
. "$(dirname "$0")/lib.sh"
victim="$tmp/victim"
git init -q "$victim"
GIT_DIR="$victim/.git" sh "$scripts/dev/tests/start-test.sh" >/dev/null 2>&1 || true
expect "a test run under a hook's GIT_DIR leaves that repository a work tree" [ "$(git --git-dir="$victim/.git" config --get core.bare)" = false ]
expect "a test run under a hook's GIT_DIR leaves its hooks alone" [ -z "$(git --git-dir="$victim/.git" config --get core.hooksPath)" ]
# why: fast.sh runs the scripts/ci tests through quiet(), which lib.sh does not cover; a stand-in test that writes the config of
# whatever repository its git finds must not reach the one the hook's GIT_DIR names
top=$(cd "$scripts/.." && pwd)
fx="$tmp/fx"
mkdir -p "$fx/scripts/check" "$fx/scripts/ci" "$fx/gradle"
echo 'ktlint = "1.8.0"' > "$fx/gradle/libs.versions.toml"
cp "$top/scripts/check/fast.sh" "$fx/scripts/check/"
printf '%s\n' "touch '$tmp/ran'" "cd '$tmp/other' && git init -q && git config core.bare true" > "$fx/scripts/ci/pr-agent-trigger-test.sh"
mkdir -p "$tmp/other"
cp "$fx/scripts/ci/pr-agent-trigger-test.sh" "$fx/scripts/ci/desktop-paths-test.sh"
git -C "$fx" init -q -b dev
git -C "$fx" config commit.gpgsign false
git -C "$fx" commit -q --allow-empty -m "chore: base"
git -C "$fx" add -A
git -C "$fx" commit -q -m "ci: change scripts/ci"
(cd "$fx" && GIT_DIR="$fx/.git" sh scripts/check/fast.sh HEAD~1 >/dev/null 2>&1) || true
expect "fast.sh runs the scripts/ci stand-in" [ -f "$tmp/ran" ]
expect "fast.sh keeps a hook's GIT_DIR from the scripts/ci tests" [ "$(git -C "$fx" config --get core.bare)" = false ]
finish_tests
