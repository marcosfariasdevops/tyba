#!/bin/sh
# why: the nightly shares the only runner with pull request CI, so it does only the work dev's changes call for and stops within a time
# budget (#459, ADR 0125). State lives in the runner's cache: the commit each job last passed and PIT's history per group.
# Usage:
#   sh scripts/ci/nightly.sh changed <job> <module>...  prints run=true|false: whether a module changed since <job> last passed
#   sh scripts/ci/nightly.sh passed <job>               records HEAD as the commit <job> last passed
#   sh scripts/ci/nightly.sh pitest                     runs the PIT groups that changed, the longest waiting first, within the budget
# NIGHTLY_STATE (default /ci-cache/tyba-nightly) holds the state; NIGHTLY_FORCE=1 runs every job and group whatever changed;
# PIT_BUDGET_MINUTES (default 20) bounds the pitest command; NIGHTLY_HEAD (default HEAD) is the commit changed compares, for the tests.
set -eu
cd "$(dirname "$0")/../.."
state=${NIGHTLY_STATE:-/ci-cache/tyba-nightly}

# why: the threshold is each group's percentage of killed mutants with the tests of its own packages (docs/testing.md); raise it when a
# group's score rises, never lower it. sync.* is left out because its mutation run does not finish (docs/testing.md). library.* is split
# by the first letter of its classes, so each part finishes within the budget and records its history.
groups='
subtitle-lock-crash subtitle.*,lock.*,crash.* 56
trackers trackers.* 45
player player.* 50
library-a-e library.A*,library.B*,library.C*,library.D*,library.E* 0
library-f-p library.F*,library.G*,library.H*,library.I*,library.J*,library.K*,library.L*,library.M*,library.N*,library.O*,library.P* 0
library-q-z library.Q*,library.R*,library.S*,library.T*,library.U*,library.V*,library.W*,library.X*,library.Y*,library.Z* 0
rest network.*,extension.*,download.*,diagnostics.*,integrations.* 0
'

# Whether a module in $2... changed since the commit recorded for job $1 (true when nothing is recorded or the commit is gone)
changed() {
    job=$1
    shift
    [ "${NIGHTLY_FORCE:-0}" = 1 ] && return 0
    [ -f "$state/$job.sha" ] || return 0
    last=$(cat "$state/$job.sha")
    git cat-file -e "$last^{commit}" 2>/dev/null || return 0
    tasks=$(sh scripts/ci/affected.sh "$last..${NIGHTLY_HEAD:-HEAD}" | sed -n 's/^check=//p')
    case " $tasks " in *" check "*) return 0 ;; esac
    for m in "$@"; do
        case " $tasks " in *" :$m:check "*) return 0 ;; esac
    done
    return 1
}

passed() {
    mkdir -p "$state"
    git rev-parse HEAD > "$state/$1.sha"
}

pitest() {
    mkdir -p "$state/pitest"
    budget=$(( ${PIT_BUDGET_MINUTES:-20} * 60 ))
    start=$(date +%s)
    failed=''
    # The groups whose last pass is oldest first, so a group the budget leaves out goes first the next night
    order=$(echo "$groups" | while read -r name packages threshold; do
        [ -n "$name" ] || continue
        f="$state/pitest-$name.sha"
        echo "$( [ -f "$f" ] && stat -c %Y "$f" || echo 0 ) $name $packages $threshold"
    done | sort -n | cut -d' ' -f2-)
    while read -r name packages threshold; do
        if ! changed "pitest-$name" sharedLogic; then
            echo "pitest $name: sharedLogic unchanged since $(cat "$state/pitest-$name.sha"), skipped"
            continue
        fi
        left=$(( budget - ($(date +%s) - start) ))
        if [ $left -lt 180 ]; then
            echo "pitest $name: budget spent, left for the next night"
            continue
        fi
        tests=$(echo "$packages" | tr ',' '\n' | sed 's/^/io.gitlab.marcosfariasdev.tyba.sharedlogic./; s/\.[A-Z]\*$/.*/' | sort -u | paste -sd,)
        history="$state/pitest/$name.history"
        rm -f "$history.new"
        echo "pitest $name: $packages (tests $tests, threshold $threshold, ${left}s left)"
        set -- -Ppitest.historyOut="$history.new"
        [ -f "$history" ] && set -- "$@" -Ppitest.historyIn="$history"
        t0=$(date +%s)
        code=0
        timeout "$left" ./gradlew :sharedLogic:pitest -Ppitest.packages="$packages" -Ppitest.targetTests="$tests" \
            -Ppitest.threshold="$threshold" "$@" </dev/null || code=$?
        echo "pitest $name: exit $code after $(( $(date +%s) - t0 ))s"
        # why: PIT writes the history only when its analysis ends, so a run the budget cuts off keeps the previous history
        [ $code -ne 124 ] && [ -s "$history.new" ] && mv "$history.new" "$history"
        if [ $code -eq 0 ]; then passed "pitest-$name"; elif [ $code -ne 124 ]; then failed="$failed $name"; fi
    done <<END
$order
END
    [ -z "$failed" ] || { echo "pitest failed:$failed"; exit 1; }
}

case ${1:-} in
    changed)
        shift
        if changed "$@"; then echo run=true; else echo run=false; fi
        ;;
    passed) passed "$2" ;;
    pitest) pitest ;;
    *) echo "usage: $0 changed <job> <module>... | passed <job> | pitest" >&2; exit 2 ;;
esac
