#!/bin/sh
# Runs the desktop app under Compose Hot Reload on a throwaway data dir, build/hot/<name>, seeded with the fixture library the
# verify-tyba journey uses; the start-up refresh and the download queue are off. The user's own library is never opened.
# One hot run per worktree. Linux only: it finds the app by the data dir in its environment (/proc).
# Usage: sh scripts/dev/hot.sh start <name>   seeds a fresh library and opens the window; returns once it is up
#        sh scripts/dev/hot.sh stop <name>    closes that window and deletes its dir
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
usage() { sed -n '5,6p' "$0" >&2; exit 2; }
[ $# -eq 2 ] || usage
# why: stop deletes the dir the name makes, so a name is one plain word
case $2 in '' | *[!A-Za-z0-9_-]*) echo "hot.sh: a name holds only letters, digits, - and _" >&2; exit 2 ;; esac
[ -d /proc/self ] || { echo "hot.sh: needs Linux's /proc" >&2; exit 2; }
dir=$root/build/hot/$2

# pids <pattern>: the app processes whose data dir matches; the Gradle client and daemon do not count, so tyba-gradle never matches
pids() {
    for p in $(pgrep -u "$(id -u)" java); do
        { tr '\0' '\n' < "/proc/$p/environ"; } 2>/dev/null | grep -q "^XDG_DATA_HOME=$1\$" || continue
        { tr '\0' '\n' < "/proc/$p/cmdline"; } 2>/dev/null | grep -q '^-Dcompose\.reload\.' && echo "$p"
    done
    return 0
}

case $1 in
start)
    # why: the plugin keeps one pid file per project and kills the previous run, which would leave that run's dir behind
    running=$(pids "$root/build/hot/[A-Za-z0-9_-]*/data")
    [ -z "$running" ] || { echo "hot.sh: a hot run of this worktree is open (pids $(echo $running)); stop it first" >&2; exit 3; }
    rm -rf "$dir"
    mkdir -p "$dir/data" "$dir/cache"
    cd "$root"
    # why: the Kotlin daemon keeps its run files under XDG_DATA_HOME, so compiling after the export would start a second one
    sh scripts/dev/tyba-gradle --console=plain -q :app:desktopApp:testClasses
    export XDG_DATA_HOME="$dir/data" XDG_CACHE_HOME="$dir/cache" TYBA_FIXTURE=1
    sh scripts/dev/tyba-gradle --console=plain -q :app:desktopApp:hotSeed
    # why: hotRun would hold tyba-gradle's lock while the window is open, so no reload could run, and its timeout would kill the window
    sh scripts/dev/tyba-gradle --console=plain :app:desktopApp:hotRunAsync --mainClass io.gitlab.marcosfariasdev.tyba.desktop.MainKt \
        --stdout "$dir/stdout.txt" --stderr "$dir/stderr.txt"
    sleep "${TYBA_HOT_SETTLE:-5}"
    up=$(pids "$dir/data")
    [ -n "$up" ] || { echo "hot.sh: the app ended at start; the end of $dir/stderr.txt:" >&2; tail -20 "$dir/stderr.txt" >&2 || true; exit 1; }
    echo "hot run $2 is up (pids $(echo $up)), data $dir/data, output $dir/stdout.txt and stderr.txt" ;;
stop)
    for p in $(pids "$dir/data"); do kill "$p" 2>/dev/null || true; done
    i=0
    while [ -n "$(pids "$dir/data")" ] && [ $i -lt 20 ]; do sleep 0.5; i=$((i + 1)); done
    left=$(pids "$dir/data")
    [ -z "$left" ] || { echo "hot.sh: pids $(echo $left) did not end; $dir is kept" >&2; exit 1; }
    rm -rf "$dir"
    echo "stopped $2 and deleted $dir" ;;
*) usage ;;
esac
