#!/bin/sh
# Runs chosen Gradle tasks on a CI runner without a commit to a workflow, waits, and prints the answer (#1548, .github/workflows/probe.yml):
# one test many times on the JVM or the Android host, detekt, lint. It runs the pushed branch; exits 0 when every run passed. A run takes
# 3 to 45 min, so start it in the background.
# Usage: sh scripts/dev/probe.sh [--ref <branch>] [--times <n>] [--tests <filter>]... <task>...
#        sh scripts/dev/probe.sh --run <run id>   (waits for one that was started before, and prints its answer)
#   --ref    the branch to run (default: the current one); it must hold probe.yml
#   --times  how often to run the tests, 1 to 50 (default 1)
#   --tests  Gradle's test filter, for every task given, such as '*FeedTest' or '*FeedTest.opens'
#   <task>   :<module>:jvmTest, test, testAndroidHostTest (Android host), testDebugUnitTest (androidApp), detektChecks, lint, spotlessCheck or
#            verifyScreenshots; detektChecks, lint and spotlessCheck also without a module, for all of them
#   PROBE_INTERVAL  seconds between polls (default 60)
# To record goldens, use record-screenshots.yml (docs/testing.md).
set -euf
usage() { sed -n 's/^# \{0,1\}//; /^Usage:/,/^To record/p' "$0" >&2; exit 2; }

ref='' times=1 tests='' id=''
while [ $# -gt 0 ]; do
    case $1 in
        --ref | --times | --tests | --run) [ $# -gt 1 ] || usage ;;
    esac
    case $1 in
        --ref) ref=$2; shift 2 ;;
        --times) times=$2; shift 2 ;;
        --tests) tests="$tests $2"; shift 2 ;;
        --run) id=$2; shift 2 ;;
        -*) usage ;;
        *) break ;;
    esac
done

if [ -z "$id" ]; then
    [ $# -gt 0 ] || usage
    # why: a wrong name costs a second here and minutes on a runner
    TASKS="$*" TESTS=$tests TIMES=$times sh "$(dirname "$0")/../ci/probe.sh" check > /dev/null
    own=$(git branch --show-current)
    ref=${ref:-$own}
    [ -n "$ref" ] || usage
    pushed=$(git ls-remote origin "refs/heads/$ref" | cut -f1)
    [ -n "$pushed" ] || { echo "probe.sh: $ref is not on origin; push it first" >&2; exit 1; }
    [ "$ref" != "$own" ] || [ "$pushed" = "$(git rev-parse HEAD)" ] || echo "probe.sh: runs the pushed $pushed, not your HEAD" >&2
    url=$(gh workflow run probe.yml --ref "$ref" -f tasks="$*" -f tests="${tests# }" -f times="$times")
    id=$(printf '%s\n' "$url" | sed -n 's|.*/actions/runs/\([0-9][0-9]*\).*|\1|p')
    [ -n "$id" ] || { echo "probe.sh: started, but gh named no run: $url" >&2; exit 1; }
    echo "probe.sh: started run $id; to come back to it: sh scripts/dev/probe.sh --run $id" >&2
fi
case $id in *[!0-9]*) usage ;; esac

while :; do
    # why: a failed poll says nothing about the run
    state=$(gh run view "$id" --json status,conclusion --jq '.status + " " + .conclusion' 2> /dev/null || true)
    case $state in 'completed '*) break ;; esac
    sleep "${PROBE_INTERVAL:-60}"
done

dir=${XDG_CACHE_HOME:-$HOME/.cache}/tyba/probe/$id
# why: a run started again replaces its answer
rm -rf "$dir"
mkdir -p "$dir"
# why: a job that failed before the tasks ran has no answer, only its log
gh run download "$id" -n probe -D "$dir" > /dev/null 2>&1 || true
if [ -s "$dir/answer.md" ]; then
    cat "$dir/answer.md"
    printf '\nLogs and reports: %s\n' "$dir"
else
    echo "probe.sh: run $id left no answer (${state#* }):"
    gh run view "$id" --log-failed 2>&1 | tail -n 20
fi
[ "$state" = 'completed success' ]
