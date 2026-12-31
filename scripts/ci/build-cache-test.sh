#!/bin/sh
# why: what build-cache.sh drops is built again by every later run, and what it keeps fills the quota (#1544); CI runs this
# Usage: sh scripts/ci/build-cache-test.sh
set -eu
cd "$(dirname "$0")/../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
failed=0

# entry <letter>: the name of a build cache entry, 32 hexadecimal digits
entry() { printf '%032d' 0 | tr 0 "$1"; }

# run <mode> <what Gradle reads> <what it writes>: base holds a and b, the pull request's own entry c and d
run() {
    rm -rf "$tmp/cache"
    mkdir "$tmp/cache"
    rm -f "$tmp"/build-cache-*
    export BUILD_CACHE="$tmp/cache" RUNNER_TEMP="$tmp"
    for e in a b; do echo "$e" > "$tmp/cache/$(entry "$e")"; done
    touch "$tmp/cache/gc.properties"
    sh scripts/ci/build-cache.sh base
    for e in c d; do echo "$e" > "$tmp/cache/$(entry "$e")"; done
    sh scripts/ci/build-cache.sh start
    # why: a directory mounted without access times (a developer's /tmp) would not show a read, so the test sets the time a read sets
    sleep 0.05
    for e in $2; do touch -a "$tmp/cache/$(entry "$e")"; done
    for e in $3; do echo "$e" > "$tmp/cache/$(entry "$e")"; done
    sh scripts/ci/build-cache.sh trim "$1" > /dev/null
}

expect() {
    got=$(find "$tmp/cache" -type f -printf '%f\n' | cut -c1 | sort | tr -d '\n')
    [ "$got" = "$2" ] || { printf 'FAIL %s: want %s, got %s\n' "$1" "$2" "$got"; failed=1; }
}

# g is gc.properties, which is no entry
run "" "a c" "e"
expect "a push keeps what was read or written" aceg
run "" "" ""
expect "a push that used nothing keeps everything" abcdg
run pull-request "a c" "e"
expect "a pull request leaves out its base's entries" ceg
run pull-request "" ""
expect "a pull request that used nothing keeps its own" cdg

# task <letter> <task> <modified>: an entry as Gradle packs it
task() {
    printf 'gradleVersion=9\nidentity=%s\n' "$2" > "$tmp/METADATA"
    tar czf "$tmp/cache/$(entry "$1")" -C "$tmp" METADATA
    touch -m -d "$3" "$tmp/cache/$(entry "$1")"
}
rm -rf "$tmp/cache"
mkdir "$tmp/cache"
task a '\:convention\:compileKotlin' 2026-01-01
task b '\:convention\:compileKotlin' 2026-01-02
task c '\:convention\:detektMain' 2026-01-01
task d '\:app\:sharedUI\:compileKotlinJvm' 2026-01-02
sh scripts/ci/build-cache.sh start
sleep 0.05
task e '\:app\:sharedUI\:compileKotlinJvm' 2026-01-03
sh scripts/ci/build-cache.sh trim > /dev/null
expect "the newest outputs of build-logic stay" bce

rm -rf "$tmp/cache"
sh scripts/ci/build-cache.sh base
sh scripts/ci/build-cache.sh start
sh scripts/ci/build-cache.sh trim pull-request || { echo "FAIL: a job without a build cache"; failed=1; }

[ $failed = 0 ] && echo "build-cache-test.sh: passed"
exit $failed
