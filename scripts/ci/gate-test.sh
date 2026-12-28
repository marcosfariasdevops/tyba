#!/bin/sh
# why: gate.sh is the required check, so a job that did not run its tasks must never pass it (#1505); CI runs this before it
# Usage: sh scripts/ci/gate-test.sh
set -eu
cd "$(dirname "$0")/../.."
failed=0

# needs <result of every job> <affected.sh outputs as a JSON object> [<job> <result>]...
needs() {
    all=$1 outputs=$2
    shift 2
    json=$(jq -cn --arg r "$all" --argjson o "$outputs" \
        '[ "checks", "configure", "static", "tests", "android-tests", "goldens", "lint", "compile", "compile-ui", "ios" ] | map({ (.): { result: $r, outputs: {} } }) | add | .checks.outputs = $o')
    while [ $# -gt 0 ]; do
        json=$(printf '%s' "$json" | jq -c --arg j "$1" --arg r "$2" 'if $r == "missing" then del(.[$j]) else .[$j].result = $r end')
        shift 2
    done
    printf '%s' "$json"
}

# expect <pass|fail> <case> <base branch> <needs JSON>
expect() {
    if out=$(NEEDS="$4" BASE_REF="$3" sh scripts/ci/gate.sh 2>&1); then got=pass; else got=fail; fi
    [ "$got" = "$1" ] || { printf 'FAIL %s: want %s, got %s\n%s\n' "$2" "$1" "$got" "$out"; failed=1; }
}

work='{"spotless":"a","static":"b","check":"c","lint":"d","compile":"e","android":"f","goldens":"g","ios":"h"}'
none='{"spotless":"","static":"","check":"","lint":"","compile":"","android":"","goldens":"","ios":""}'
jvm='{"spotless":"a","static":"b","check":"c","lint":"","compile":"e","android":"","goldens":"","ios":""}'

expect pass "full gate" dev "$(needs success "$work" compile skipped)"
expect pass "push" "" "$(needs success "$work" compile skipped)"
expect pass "docs only" dev "$(needs skipped "$none" checks success)"
expect pass "a module without lint, Android tests or goldens" dev "$(needs success "$jvm" compile skipped lint skipped android-tests skipped goldens skipped ios skipped)"
for j in configure static tests android-tests goldens lint ios; do
    for r in skipped cancelled failure missing; do
        expect fail "full gate, $j $r" dev "$(needs success "$work" compile skipped "$j" "$r")"
    done
done
expect fail "a job gate.sh does not know" dev "$(needs success "$work" compile skipped | jq -c '. + { extra: { result: "success", outputs: {} } }')"
expect fail "checks failed" dev "$(needs skipped "$none" checks failure)"
expect fail "checks cancelled" "" "$(needs skipped "$none" checks cancelled)"

light="tests skipped android-tests skipped goldens skipped"
# shellcheck disable=SC2086 # pairs of words
expect pass "light gate" milestone/1-a "$(needs success "$work" $light)"
# shellcheck disable=SC2086 # pairs of words
expect pass "light gate, formatting only" milestone/1-a "$(needs success '{"spotless":"a"}' $light compile skipped lint skipped)"
for j in configure compile static lint ios; do
    for r in skipped cancelled failure missing; do
        # shellcheck disable=SC2086 # pairs of words
        expect fail "light gate, $j $r" milestone/1-a "$(needs success "$work" $light "$j" "$r")"
    done
done

ui=$(printf '%s' "$work" | jq -c '.compile = ":sharedUI:compileKotlinJvm :sharedUI:compileTestKotlinJvm"')
# shellcheck disable=SC2086 # pairs of words
expect pass "light gate, sharedUI's tests" milestone/1-a "$(needs success "$ui" $light)"
for r in skipped cancelled failure missing; do
    # shellcheck disable=SC2086 # pairs of words
    expect fail "light gate, sharedUI's tests, compile-ui $r" milestone/1-a "$(needs success "$ui" $light compile-ui "$r")"
done
# shellcheck disable=SC2086 # pairs of words
expect pass "light gate without sharedUI" milestone/1-a "$(needs success "$work" $light compile-ui skipped)"
expect pass "full gate with sharedUI" dev "$(needs success "$ui" compile skipped compile-ui skipped)"

# why: a task the tests job leaves out and no other job is given would run nowhere behind a green gate, so it leaves out what they get
run=$(sed -n 's|^        run: \./gradlew --continue $TASKS \(-x .*ELSEWHERE.*\)$|\1|p' .github/workflows/ci.yml)
grep -Fq 'ELSEWHERE: ${{ needs.checks.outputs.android }} ${{ needs.checks.outputs.goldens }}' .github/workflows/ci.yml || run=
got=$(ELSEWHERE=':a:testAndroidHostTest :b:test  :a:verifyScreenshots' sh -c "echo $run")
want='-x detektChecks -x lint -x :a:testAndroidHostTest -x :b:test -x :a:verifyScreenshots'
[ "$got" = "$want" ] || { printf 'FAIL tests job leaves out: %s\n  want: %s\n' "$got" "$want"; failed=1; }
got=$(ELSEWHERE=' ' sh -c "echo $run")
[ "$got" = '-x detektChecks -x lint' ] || { echo "FAIL tests job with nothing elsewhere: $got"; failed=1; }

[ $failed = 0 ] && echo "gate.sh: all cases pass"
exit $failed
