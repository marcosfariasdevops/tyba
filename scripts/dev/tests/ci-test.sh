#!/bin/sh
# why: agents wait on CI through scripts/dev/ci.sh, so a wrong reading of the checks would report a red run as green (#694)
# Usage: sh scripts/dev/tests/ci-test.sh
. "$(dirname "$0")/lib.sh"
ci=$scripts/dev/ci.sh
export CI_INTERVAL=0

pass='[{"name":"checks","bucket":"pass","link":"https://github.com/o/r/actions/runs/1/job/11"},{"name":"check","bucket":"pass","link":"https://github.com/o/r/actions/runs/1/job/12"}]'

# All checks pass
new_repo
gh_rule 0 'pr checks 7 *' "echo '$pass'"
out=$(sh "$ci" 7 2>&1) && code=0 || code=$?
expect "passing checks exit 0" [ "$code" = 0 ]
expect "passing checks say so" has "$out" passed

# A failed job prints its name, its link and the first actionable diagnostics
new_repo
gh_rule 0 'pr checks 7 *' "echo '[{\"name\":\"checks\",\"bucket\":\"pass\",\"link\":\"https://github.com/o/r/actions/runs/1/job/11\"},{\"name\":\"tests\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/123\"},{\"name\":\"check\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/12\"}]'"
gh_rule 0 'run view --job 123 --log-failed*' "printf 'tests\tstep\te: early diagnostic\ntests\tstep\te: early diagnostic\n'; seq 70 | sed 's/^/tests\tstep\tbuild output /'; printf 'tests\tstep\tProcess completed with exit code 1\n'"
out=$(sh "$ci" 7 2>&1) && code=0 || code=$?
expect "a failed check exits 1" [ "$code" = 1 ]
expect "a failed check names the job and its link" has "$out" "tests https://github.com/o/r/actions/runs/1/job/123"
expect "summary preserves the early error once" [ "$(printf '%s\n' "$out" | grep -c 'e: early diagnostic')" = 1 ]
expect "summary skips build chatter when it found a diagnostic" ! has "$out" "build output"
expect "a passing job's log is not read" ! gh_called '*--job 11 *'

out=$(timeout 5 sh "$ci" --full-log 7 2>&1) && code=0 || code=$?
expect "full log keeps the failed status" [ "$code" = 1 ]
expect "full log keeps early output" has "$out" "e: early diagnostic"
expect "full log keeps late output" has "$out" "build output 70"

# A previous CI_LOG_LINES override still requests a tail.
out=$(CI_LOG_LINES=1 sh "$ci" 7 2>&1) || true
expect "line override keeps the last line" has "$out" "Process completed with exit code 1"
expect "line override drops preceding diagnostics" ! has "$out" "early diagnostic"

# A Gradle task marker must not hide the assertion that follows it.
gh_rule 0 'run view --job 456 --log-failed*' "printf 'tests\tstep\t> Task :jvmTest FAILED\ntests\tstep\t    org.opentest4j.AssertionFailedError: expected 2 but was 1\n'"
gh_rule 1 'pr checks 9 *' "echo '[{\"name\":\"tests\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/456\"},{\"name\":\"check\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/12\"}]'"
out=$(sh "$ci" 9 2>&1) || true
expect "a task failure keeps the assertion message" has "$out" "expected 2 but was 1"

# The summary job failed alone: its log is the only one there is, so it is printed
new_repo
gh_rule 0 'pr checks 7 *' "echo '[{\"name\":\"check\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/12\"}]'"
gh_rule 0 'run view --job 12 --log-failed*' "printf 'check\tstep\tsummed up\n'"
out=$(sh "$ci" 7 2>&1) || true
expect "a summary job failing alone prints its log" has "$out" "summed up"

# The summary job failed with another: only the other's log is read
new_repo
gh_rule 0 'pr checks 7 *' "echo '[{\"name\":\"check\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/12\"},{\"name\":\"tests\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/123\"}]'"
gh_rule 0 'run view --job 123 --log-failed*' "printf 'tests\tstep\te: boom\n'"
gh_rule 0 'run view --job 12 --log-failed*' "printf 'check\tstep\tsummed up\n'"
out=$(sh "$ci" 7 2>&1) || true
expect "with another failure the summary job is named" has "$out" "FAIL check"
expect "with another failure the summary job's log is skipped" ! gh_called 'run view --job 12 *'
expect "with another failure its log is printed" has "$out" "e: boom"

# Pending, then passing: it waits
new_repo
gh_rule 0 'pr checks 7 *' "if [ -f \"$FAKE_GH/seen\" ]; then echo '$pass'; else touch \"$FAKE_GH/seen\"; echo '[{\"name\":\"checks\",\"bucket\":\"pending\",\"link\":\"x\"}]'; fi"
sh "$ci" 7 > /dev/null 2>&1 && code=0 || code=$?
expect "pending then passing exits 0" [ "$code" = 0 ]
expect "pending is asked again" [ "$(grep -c '^pr checks 7' "$FAKE_GH/calls")" = 2 ]

# CodeQL passed while the gate waits behind another run and reports no job: it waits for the check job
new_repo
rm -f "$FAKE_GH/seen"
gh_rule 0 'pr checks 7 *' "if [ -f \"$FAKE_GH/seen\" ]; then echo '$pass'; else touch \"$FAKE_GH/seen\"; echo '[{\"name\":\"CodeQL\",\"bucket\":\"pass\",\"link\":\"x\"}]'; fi"
sh "$ci" 7 > /dev/null 2>&1 && code=0 || code=$?
expect "a gate that has not started, then passing, exits 0" [ "$code" = 0 ]
expect "a gate that has not started is asked again" [ "$(grep -c '^pr checks 7' "$FAKE_GH/calls")" = 2 ]

# No checks reported yet: gh fails, and it waits for them
new_repo
rm -f "$FAKE_GH/seen"
gh_rule 1 'pr checks 7 *' "if [ -f \"$FAKE_GH/seen\" ]; then echo '$pass'; exit 0; else touch \"$FAKE_GH/seen\"; echo 'no checks reported on the branch' >&2; fi"
sh "$ci" 7 > /dev/null 2>&1 && code=0 || code=$?
expect "no checks yet then passing exits 0" [ "$code" = 0 ]

# Without a number, the current branch's pull request
new_repo
gh_rule 0 'pr view --json number*' "echo '{\"number\":8}'"
gh_rule 0 'pr checks 8 *' "echo '$pass'"
sh "$ci" > /dev/null 2>&1 && code=0 || code=$?
expect "the current branch's pull request is found" [ "$code" = 0 ]

# The review gate runs in parallel with CI and stays failing until a review is posted: ci.sh ignores review and review-gate
new_repo
gh_rule 0 'pr checks 7 *' "echo '[{\"name\":\"checks\",\"bucket\":\"pass\",\"link\":\"https://github.com/o/r/actions/runs/1/job/11\"},{\"name\":\"check\",\"bucket\":\"pass\",\"link\":\"https://github.com/o/r/actions/runs/1/job/12\"},{\"name\":\"review\",\"bucket\":\"fail\",\"link\":\"\"},{\"name\":\"review-gate\",\"bucket\":\"pending\",\"link\":\"https://github.com/o/r/actions/runs/1/job/13\"}]'"
out=$(timeout 5 sh "$ci" 7 2>&1) && code=0 || code=$?
expect "failing review status and pending review-gate do not fail ci.sh" [ "$code" = 0 ]
expect "ci.sh still reports passed" has "$out" passed

finish_tests
