#!/bin/sh
# why: scripts/check/review-gate.sh backs .github/workflows/review.yml, publishing the review status from review-tier.sh (#1263)
# Usage: sh scripts/dev/tests/review-gate-test.sh
. "$(dirname "$0")/lib.sh"
gate=$scripts/check/review-gate.sh

pr_json() {
    reviews='[]'
    if [ -n "$3" ]; then
        reviews="[{\"author\":{\"login\":\"${5:-me}\"},\"authorAssociation\":\"${6:-OWNER}\",\"state\":\"COMMENTED\",\"body\":\"$3\\\\nsummary\",\"commit\":{\"oid\":\"$4\"}}]"
    fi
    printf '{"author":{"login":"me"},"baseRefName":"%s","headRefOid":"%s","reviews":%s}' "$1" "$2" "$reviews"
}

answer() {
    printf "printf '%%s\\\\n' '%s'" "$1"
}

setup_gate_repo() {
    new_repo
    mkdir -p scripts/dev scripts/check
    cp "$scripts/dev/review-tier.sh" scripts/dev/
    cp "$gate" scripts/check/
    git add scripts && git commit -q -m "chore: install review gate" && git push -q origin dev
}

diff_rule() {
    gh_rule 0 'pr diff 9*' "printf 'diff --git a/%s b/%s\\n' '$1' '$1'"
}

# Skip tier passes without a review and never edits PR labels
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 '' '')")"
diff_rule docs/testing.md
out=$(sh scripts/check/review-gate.sh --pr 9 --head abc1234 2>&1) && code=0 || code=$?
expect "skip tier without review exits 0" [ "$code" = 0 ]
expect "skip tier prints skip" has "$out" "skip"
expect "review-gate does not edit PR labels" ! gh_called 'pr edit*'

# Standard tier without review fails and names reviewer
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 '' '')")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
out=$(sh scripts/check/review-gate.sh --pr 9 --head abc1234 2>&1) && code=0 || code=$?
expect "standard tier without review exits 1" [ "$code" = 1 ]
expect "missing review names reviewer" has "$out" "reviewer"

# Request changes fails
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 'Verdict: request changes, reviewed by M (V), round 1, risk low, tier standard, commit abc1234' abc1234)")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
sh scripts/check/review-gate.sh --pr 9 --head abc1234 > /dev/null 2>&1 && code=0 || code=$?
expect "request changes exits 1" [ "$code" = 1 ]

# Untrusted external PR author (authorAssociation NONE) cannot self-approve on a public repo
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 'Verdict: approve, reviewed by M (V), round 1, risk low, tier standard, commit abc1234' abc1234 me NONE)")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
sh scripts/check/review-gate.sh --pr 9 --head abc1234 > /dev/null 2>&1 && code=0 || code=$?
expect "external PR author self-approval exits 1" [ "$code" = 1 ]

# Untrusted non-author reviewer fails
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 'Verdict: approve, reviewed by M (V), round 1, risk low, tier standard, commit abc1234' abc1234 stranger NONE)")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
sh scripts/check/review-gate.sh --pr 9 --head abc1234 > /dev/null 2>&1 && code=0 || code=$?
expect "untrusted reviewer exits 1" [ "$code" = 1 ]

# Approved by OWNER on matching short head passes and preserves short SHA in output
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 'Verdict: approve, reviewed by M (V), round 1, risk low, tier standard, commit abc1234' abc1234 me OWNER)")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
out=$(sh scripts/check/review-gate.sh --pr 9 --head abc1234 2>&1) && code=0 || code=$?
expect "author approval on head exits 0" [ "$code" = 0 ]
expect "author approval mentions approved" has "$out" "approved at standard for head abc1234"

# Approved by collaborator passes
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 'Verdict: approve, reviewed by M (V), round 1, risk low, tier standard, commit abc1234' abc1234 helper COLLABORATOR)")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
sh scripts/check/review-gate.sh --pr 9 --head abc1234 > /dev/null 2>&1 && code=0 || code=$?
expect "collaborator approval exits 0" [ "$code" = 0 ]

# Stale commit in verdict fails
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 'Verdict: approve, reviewed by M (V), round 1, risk low, tier standard, commit deadbeef' abc1234)")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
sh scripts/check/review-gate.sh --pr 9 --head abc1234 > /dev/null 2>&1 && code=0 || code=$?
expect "verdict naming another commit exits 1" [ "$code" = 1 ]

# Lower tier approval on deep head fails; deep approval passes
for tc in "light|1" "deep|0"; do
    setup_gate_repo
    gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 "Verdict: approve, reviewed by M (V), round 1, risk low, tier ${tc%|*}, commit abc1234" abc1234)")"
    diff_rule .github/workflows/ci.yml
    sh scripts/check/review-gate.sh --pr 9 --head abc1234 > /dev/null 2>&1 && code=0 || code=$?
    expect "tier ${tc%|*} approval on deep head exits ${tc#*|}" [ "$code" = "${tc#*|}" ]
done

# Non-verdict review first line fails
setup_gate_repo
gh_rule 0 'pr view 9 *' "$(answer "$(pr_json dev abc1234 'Looks good to me' abc1234)")"
diff_rule core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
sh scripts/check/review-gate.sh --pr 9 --head abc1234 > /dev/null 2>&1 && code=0 || code=$?
expect "non-verdict review exits 1" [ "$code" = 1 ]

finish_tests
