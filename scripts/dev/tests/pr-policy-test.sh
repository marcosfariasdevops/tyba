#!/bin/sh
# why: pr-policy.py checks pull request branch naming, target base and Closes #n in CI (#1263)
# Usage: sh scripts/dev/tests/pr-policy-test.sh
. "$(dirname "$0")/lib.sh"
policy=$scripts/check/pr-policy.py

run_policy() {
    head=$1 base=$2 body=$3
    f="$tmp/pr-body.md"
    printf '%s\n' "$body" > "$f"
    python3 "$policy" --head "$head" --base "$base" --body-file "$f" > /dev/null 2>&1
}

expect "issue branch into dev with Closes passes" run_policy feat/12-seek dev "Closes #12"
expect "issue branch into milestone with fixes passes" run_policy fix/12-seek milestone/3-kmp "Fixes #12"
expect "issue branch into master fails" ! run_policy feat/12-seek master "Closes #12"
expect "fix branch into master passes, for a patch release" run_policy fix/12-seek master "Closes #12"
expect "fix branch into master missing Closes fails" ! run_policy fix/12-seek master "No link"
expect "issue branch missing Closes fails" ! run_policy feat/12-seek dev "Summary without issue link"
expect "issue branch closing wrong issue fails" ! run_policy feat/12-seek dev "Closes #99"
expect "milestone branch into dev passes" run_policy milestone/3-kmp dev "Milestone summary"
expect "milestone branch into master fails" ! run_policy milestone/3-kmp master "Milestone summary"
expect "dev into milestone sync passes" run_policy dev milestone/3-kmp "Sync dev"
expect "dev into master release passes" run_policy dev master "Release"
expect "non-standard branch name fails" ! run_policy my-random-branch dev "Closes #12"

finish_tests
