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

# A failed job prints its name, its link and the end of its failed log
new_repo
gh_rule 0 'pr checks 7 *' "echo '[{\"name\":\"checks\",\"bucket\":\"pass\",\"link\":\"https://github.com/o/r/actions/runs/1/job/11\"},{\"name\":\"tests\",\"bucket\":\"fail\",\"link\":\"https://github.com/o/r/actions/runs/1/job/123\"}]'"
gh_rule 0 'run view --job 123 --log-failed*' "printf 'tests\tstep\tline one\ntests\tstep\te: boom\n'"
out=$(sh "$ci" 7 2>&1) && code=0 || code=$?
expect "a failed check exits 1" [ "$code" = 1 ]
expect "a failed check names the job and its link" has "$out" "tests https://github.com/o/r/actions/runs/1/job/123"
expect "a failed check prints its log" has "$out" "e: boom"
expect "a passing job's log is not read" ! gh_called '*--job 11 *'

# Pending, then passing: it waits
new_repo
gh_rule 0 'pr checks 7 *' "if [ -f \"$FAKE_GH/seen\" ]; then echo '$pass'; else touch \"$FAKE_GH/seen\"; echo '[{\"name\":\"checks\",\"bucket\":\"pending\",\"link\":\"x\"}]'; fi"
sh "$ci" 7 > /dev/null 2>&1 && code=0 || code=$?
expect "pending then passing exits 0" [ "$code" = 0 ]
expect "pending is asked again" [ "$(grep -c '^pr checks 7' "$FAKE_GH/calls")" = 2 ]

# No checks reported yet: gh fails, and it waits for them
new_repo
gh_rule 1 'pr checks 7 *' "if [ -f \"$FAKE_GH/seen\" ]; then echo '$pass'; exit 0; else touch \"$FAKE_GH/seen\"; echo 'no checks reported on the branch' >&2; fi"
sh "$ci" 7 > /dev/null 2>&1 && code=0 || code=$?
expect "no checks yet then passing exits 0" [ "$code" = 0 ]

# Without a number, the current branch's pull request
new_repo
gh_rule 0 'pr view --json number*' "echo '{\"number\":8}'"
gh_rule 0 'pr checks 8 *' "echo '$pass'"
sh "$ci" > /dev/null 2>&1 && code=0 || code=$?
expect "the current branch's pull request is found" [ "$code" = 0 ]

finish_tests
