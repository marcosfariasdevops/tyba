#!/bin/sh
# why: the job runs under the runner's 6 GB container cap, and the worker and fork settings are chosen by the container's peak
# memory (docs/build-performance.md, #482). Anonymous memory is what the cap cannot reclaim; the cgroup's memory.peak also counts
# page cache, so the sampler records the anonymous peak every second.
# Usage: sh scripts/ci/memory.sh start    (the first step: samples in the background until the container ends)
#        sh scripts/ci/memory.sh report   (the last step: prints the peaks and the OOM kills)
set -eu
cg=/sys/fs/cgroup
peak=/tmp/memory-anon-peak

case ${1:-} in
    start)
        [ -r "$cg/memory.stat" ] || { echo "memory.sh: no cgroup v2 memory.stat, not sampling"; exit 0; }
        echo 0 > "$peak"
        # why: setsid and nohup keep the sampler alive after this step's shell exits
        setsid nohup sh -c '
            max=0
            while :; do
                anon=$(awk "/^anon /{ print \$2 }" '"$cg"'/memory.stat)
                [ "$anon" -gt "$max" ] && { max=$anon; echo "$max" > '"$peak"'; }
                sleep 1
            done' > /dev/null 2>&1 &
        ;;
    report)
        [ -r "$cg/memory.stat" ] || { echo "memory.sh: no cgroup v2 memory.stat"; exit 0; }
        mb() { awk -v b="$1" 'BEGIN { printf "%.0f MB", b / 1048576 }'; }
        echo "anonymous peak: $(mb "$(cat "$peak" 2>/dev/null || echo 0)")"
        [ -r "$cg/memory.peak" ] && echo "memory.peak (with page cache): $(mb "$(cat "$cg/memory.peak")")"
        [ -r "$cg/memory.max" ] && echo "memory.max: $(cat "$cg/memory.max")"
        [ -r "$cg/memory.events" ] && echo "oom kills: $(awk '/^oom_kill /{ print $2 }' "$cg/memory.events")"
        exit 0
        ;;
    *)
        echo "usage: $0 start | report" >&2
        exit 2
        ;;
esac
