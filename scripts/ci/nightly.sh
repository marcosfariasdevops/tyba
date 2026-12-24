#!/bin/sh
# why: the release builds and PIT give the same result on the same code, so they run only when dev's changes call for them, and PIT
# stops within a time budget (#459, ADRs 0016, 0017). The state is the commit each job and each PIT group last passed; the nightly
# workflow keeps it between nights with actions/cache.
# Usage:
#   sh scripts/ci/nightly.sh changed <job> [<module>...]  prints run=true|false: whether a module changed since <job> last passed
#   sh scripts/ci/nightly.sh passed <job>               records HEAD as the commit <job> last passed
#   sh scripts/ci/nightly.sh pitest                     runs the PIT groups that changed, the longest waiting first, within the budget
# NIGHTLY_STATE (default $RUNNER_TEMP/tyba-nightly) holds the state; NIGHTLY_FORCE=1 runs every job and group whatever changed;
# PIT_BUDGET_MINUTES (default 20) bounds the pitest command and PIT_GROUPS (names separated by spaces, default all) limits it; NIGHTLY_HEAD (default HEAD) is the commit changed compares, for the tests.
set -eu
cd "$(dirname "$0")/../.."
state=${NIGHTLY_STATE:-${RUNNER_TEMP:-/tmp}/tyba-nightly}

# why: the threshold is each group's percentage of killed mutants (docs/testing.md). Raise it when a group's score rises, never lower
# it. It sits 2 points under the measured score, since timed-out mutants vary a little. sync.* is left out because its
# mutation run does not finish within the budget (docs/testing.md); the packages that held library.* are in no group yet.
# why: WatchPlaybackTest exercises PlayerController during a watch session. The optional last column adds tests without mutating their packages.
groups='
subtitle-lock-crash subtitle.*,lock.*,crash.* 67
trackers trackers.* 59
player player.* 65 watch.WatchPlaybackTest
rest network.*,extension.*,download.*,diagnostics.*,integrations.* 0
'

# Whether job $1 has changed inputs, including modules in $2... (true if nothing is recorded or the commit is gone)
changed() {
    job=$1
    shift
    [ "${NIGHTLY_FORCE:-0}" = 1 ] && return 0
    [ -f "$state/$job.sha" ] || return 0
    last=$(cat "$state/$job.sha")
    git cat-file -e "$last^{commit}" 2>/dev/null || return 0
    range="$last..${NIGHTLY_HEAD:-HEAD}"
    if [ "$job" = flatpak-arm64 ]; then
        paths=$(git diff --no-renames --name-only "$range" -- packaging/flatpak scripts/package scripts/release \
            .github/actions/flatpak .github/workflows/nightly.yml .github/workflows/release.yml) || exit 1
        [ -z "$paths" ] || return 0
        paths=$(git diff --no-renames --name-only "$range") || exit 1
        paths=$(printf '%s\n' "$paths" | sed -e '/^[^/]*\/src\/[^/]*Test\//d' -e '/^[^/]*\/src\/androidMain\//d' -e '/^desktopApp\/src\/test\//d')
        outputs=$(printf '%s\n' "$paths" | sh scripts/ci/affected.sh -) || exit 1
    else
        outputs=$(sh scripts/ci/affected.sh "$range") || exit 1
    fi
    # why: iosApp is no module of affected.sh, which names what the iOS app is built from in a line of its own (#1689, #1690)
    if [ "$job" = ios ]; then
        # why: a detekt config change names detekt alone there, and changes nothing the app is built from
        case $(printf '%s\n' "$outputs" | sed -n 's/^ios=//p') in *:iosApp:compileKotlin*) return 0 ;; esac
        return 1
    fi
    tasks=$(printf '%s\n' "$outputs" | sed -n 's/^check=//p')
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
    budget=$(( ${PIT_BUDGET_MINUTES:-20} * 60 ))
    start=$(date +%s)
    failed=''
    # why: the groups tried longest ago first, so a group the budget leaves out or cuts off goes first the next night and one that never
    # fits cannot take every night's budget
    mkdir -p "$state"
    order=$(echo "$groups" | while read -r name packages threshold extra; do
        [ -n "$name" ] || continue
        f="$state/pitest-$name.tried"
        echo "$( [ -f "$f" ] && stat -c %Y "$f" || echo 0 ) $name $packages $threshold $extra"
    done | sort -n | cut -d' ' -f2-)
    while read -r name packages threshold extra; do
        case " ${PIT_GROUPS:-$name} " in *" $name "*) ;; *) continue ;; esac
        if ! changed "pitest-$name" sharedLogic; then
            echo "pitest $name: sharedLogic unchanged since $(cat "$state/pitest-$name.sha"), skipped"
            continue
        fi
        left=$(( budget - ($(date +%s) - start) ))
        if [ $left -lt 180 ]; then
            echo "pitest $name: budget spent, left for the next night"
            continue
        fi
        tests=$(echo "$packages${extra:+,$extra}" | tr ',' '\n' | sed 's/^/io.gitlab.marcosfariasdev.tyba.sharedlogic./; s/\.[A-Z]\*$/.*/' | sort -u | paste -sd,)
        echo "pitest $name: $packages (tests $tests, threshold $threshold, ${left}s left)"
        touch "$state/pitest-$name.tried"
        t0=$(date +%s)
        code=0
        timeout "$left" ./gradlew :sharedLogic:pitest -Ppitest.packages="$packages" -Ppitest.targetTests="$tests" \
            -Ppitest.threshold="$threshold" </dev/null || code=$?
        echo "pitest $name: exit $code after $(( $(date +%s) - t0 ))s"
        if [ $code -eq 124 ]; then
            echo "pitest $name: cut off by the budget, tried again first the next night"
            # why: timeout stops the Gradle client, not the daemon and PIT's minions, which would hold the runner's memory beside the next group
            ./gradlew --stop </dev/null || true
        fi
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
