#!/bin/sh
# Runs the CI's jobs on fixed commits, cold and warm, and prints how long they took, so a change to the CI is judged on the same code
# before and after (#1543, .github/workflows/benchmark.yml, docs/build-performance.md). The workflows and scripts/ci measured are those of
# the pushed branch. A run takes 5 to 20 min; the table command prints the tables again from the run ids.
# Usage: sh scripts/dev/benchmark.sh run [--ref <branch>] [--runs <n>] [--cache cold|warm|both] [--jobs <n>] [small|large|full ...]
#        sh scripts/dev/benchmark.sh table <run id>...
#   --ref    the branch whose CI is measured (default: the current one)
#   --runs   runs of each case and cache state (default 3)
#   --jobs   jobs in flight at once (default 12: the account has 20 for everything)
#   BENCHMARK_INTERVAL  seconds between polls (default 60); a poll is one request for all runs
# What GitHub answers for a finished run stays in ~/.cache/tyba/benchmark, so a table asks for each run once.
# Exits 1 when a run failed; the medians count green runs only.
set -eu
usage() { sed -n 's/^# \{0,1\}//; /^Usage:/,/^Exits/p' "$0" >&2; exit 2; }

# fixed <case>: its gate, commit and base. The commits never change, or the tables stop comparing
fixed() {
    case $1 in
        small) echo light 55a5581b6b38707955f2456406202497ddc11232 50a912456dc268c4f4491dab1246cf559813b093 ;;
        large) echo light 534bc3963504a357e262a44a0e28d8c710706a71 01a9455e5fe5d1f97105304138eff622e71c57b1 ;;
        full) echo full 413ee4adb63c79d11e670dd3a8d57a60dfebaf88 954d62996e9f3f3360d0270a11783d5e7813a860 ;;
        *) echo "benchmark.sh: no case $1" >&2; return 2 ;;
    esac
}

# weight <gate>: the most jobs of it that run at once
weight() { if [ "$1" = full ]; then echo 6; else echo 2; fi; }

# reap: drops the finished runs from $active ("<id>:<weight> ...") and sets $used to the jobs of the rest
# why: one request for all runs. Every agent and script of a user shares 5,000 an hour
reap() {
    left='' used=0
    # why: a failed request must not end an hour of runs, so its runs count as still running
    completed=$(gh run list --workflow benchmark.yml --limit 100 --json databaseId,status 2> /dev/null | jq -r '.[] | select(.status == "completed") | .databaseId' || true)
    for a in $active; do
        printf '%s\n' "$completed" | grep -qx "${a%:*}" || { left="$left $a"; used=$((used + ${a#*:})); }
    done
    active=$left
}

# keep <file> <gh arguments...>: gh's answer in $store/<file>, asked for only once; a finished run does not change
keep() {
    [ -s "$store/$1" ] && return
    kept=$store/$1
    shift
    mkdir -p "$(dirname "$kept")"
    gh "$@" > "$kept.part" < /dev/null || { rm -f "$kept.part"; return 1; }
    mv "$kept.part" "$kept"
}

# jobs_of <run id>: one JSON object for each job that ran, with what its log says about caches and tasks
jobs_of() {
    keep "$1/run" run view "$1" --json displayTitle,status || { echo "benchmark.sh: cannot read run $1" >&2; exit 1; }
    title=$(jq -r .displayTitle "$store/$1/run")
    [ "$(jq -r .status "$store/$1/run")" = completed ] || { rm -f "$store/$1/run"; echo "benchmark.sh: run $1 has not ended" >&2; exit 1; }
    keep "$1/jobs" api "repos/{owner}/{repo}/actions/runs/$1/jobs?per_page=100" || { echo "benchmark.sh: no jobs for $1" >&2; exit 1; }
    jq -c '.jobs[] | select(.conclusion != "skipped")' "$store/$1/jobs" > "$work/jobs"
    while IFS= read -r job; do
        id=$(printf '%s' "$job" | jq -r .id)
        case $(printf '%s' "$job" | jq -r .name) in
            # why: these run no Gradle and restore no cache, so their logs are not worth a request
            'gate / checks' | 'gate / check') : > "$work/log" ;;
            # why: --allow-escape-sequences, or gh refuses to print a log with colours
            *) keep "$1/$id.log" api --allow-escape-sequences "repos/{owner}/{repo}/actions/jobs/$id/logs" || { echo "benchmark.sh: no log for job $id of $1" >&2; exit 1; }
                cp "$store/$1/$id.log" "$work/log" ;;
        esac
        # the lines read: "Cache not found for input keys: ...", "Cache restored from key: gradle-build-<job>-<sha>" and
        # "315 actionable tasks: 302 executed, 9 from cache, 4 up-to-date"
        log=$(awk '
            /Z Cache not found for input keys:/ { misses++ }
            /Z Cache restored from key: gradle-build-/ { from = substr($NF, length($NF) - 39, 8) }
            /Z [0-9]+ actionable tasks?:/ { tasks += $2; for (i = 5; i < NF; i++) if ($i == "from" && $(i + 1) ~ /^cache/) cached += $(i - 1) }
            END { printf "{\"misses\":%d,\"tasks\":%d,\"cached\":%d,\"from\":\"%s\"}", misses, tasks, cached, from }' "$work/log")
        printf '%s' "$job" | jq -c --argjson log "$log" --arg run "$1" --arg title "$title" '
            ($title | split(" ") | if .[0] == "benchmark" then . else [] end) as $t
            | { run: $run, case: ($t[1] // "?"), cache: ($t[2] // "?"), job: (.name | sub("^gate / "; "")), conclusion,
                start: (.started_at | fromdate), end: (.completed_at | fromdate), wait: ((.started_at | fromdate) - (.created_at | fromdate)) } + $log'
    done < "$work/jobs"
}

table() {
    : > "$work/all"
    for id in "$@"; do jobs_of "$id" >> "$work/all"; done
    # why: a run that was cancelled before a job started has nothing to show
    jq -rs '
        def median: sort | length as $n | if $n == 0 then null elif $n % 2 == 1 then .[($n - 1) / 2] else (.[$n / 2 - 1] + .[$n / 2]) / 2 end;
        def min1: . / 60 * 10 | round / 10;
        def spread: if length == 0 then "-" else "\(median | min1) (\(min | min1) to \(max | min1))" end;
        def share: if .tasks == 0 then "-" else "\(.cached) of \(.tasks)" end;
        def row: "| " + (map(tostring) | join(" | ")) + " |";
        . as $jobs
        | ($jobs | group_by(.run) | map({
            run: .[0].run, case: .[0].case, cache: .[0].cache, jobs: .,
            ok: (all(.[]; .conclusion == "success")),
            wall: ((map(.end) | max) - (map(.start) | min)),
            minutes: (map(.end - .start) | add), wait: (map(.wait) | max),
            misses: (map(.misses) | add), tasks: (map(.tasks) | add), cached: (map(.cached) | add),
            from: (map(.from) | map(select(. != "")) | unique | join(" ")) })
          | sort_by(.case, .cache, .run)) as $runs
        | ($runs | map(select(.ok)) | group_by([.case, .cache])) as $groups
        | (["Case", "Cache", "Green runs", "Wall, min", "Runner minutes", "Cache misses", "Tasks from cache"] | row), "|---|---|---|---|---|---|---|",
          ($groups[] | [.[0].case, .[0].cache, length, (map(.wall) | spread), (map(.minutes) | spread), (map(.misses) | median),
            ({ cached: (map(.cached) | median), tasks: (map(.tasks) | median) } | share)] | row),
          "", (["Case", "Cache", "Job", "Time, min", "Cache misses", "Tasks from cache"] | row), "|---|---|---|---|---|---|",
          ($groups[] | [.[].jobs[]] | group_by(.job) | sort_by(-(map(.end - .start) | median))[]
            | [.[0].case, .[0].cache, .[0].job, (map(.end - .start) | spread), (map(.misses) | median),
              ({ cached: (map(.cached) | median), tasks: (map(.tasks) | median) } | share)] | row),
          "", (["Run", "Case", "Cache", "Result", "Wall, min", "Runner minutes", "Longest wait for a runner, s", "Build cache of"] | row), "|---|---|---|---|---|---|---|---|",
          ($runs[] | [.run, .case, .cache, (if .ok then "green" else ([.jobs[] | select(.conclusion != "success") | "\(.job) \(.conclusion)"] | join(", ")) end),
            (.wall | min1), (.minutes | min1), .wait, (if .from == "" then "none" else .from end)] | row)
    ' "$work/all"
    jq -es 'length > 0 and all(.[]; .conclusion == "success")' "$work/all" > /dev/null
}

store=${XDG_CACHE_HOME:-$HOME/.cache}/tyba/benchmark
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
command=${1:-}
[ $# -eq 0 ] || shift
case $command in
    table) [ $# -gt 0 ] || usage; table "$@"; exit ;;
    run) ;;
    *) usage ;;
esac

ref='' runs=3 caches="cold warm" limit=12 interval=${BENCHMARK_INTERVAL:-60}
while [ $# -gt 0 ]; do
    case $1 in
        --ref | --runs | --cache | --jobs) [ $# -gt 1 ] || usage ;;
    esac
    case $1 in
        --ref) ref=$2; shift 2 ;;
        --runs) runs=$2; shift 2 ;;
        --jobs) limit=$2; shift 2 ;;
        --cache) case $2 in cold | warm) caches=$2 ;; both) ;; *) usage ;; esac; shift 2 ;;
        -*) usage ;;
        *) break ;;
    esac
done
[ $# -gt 0 ] || set -- small large full
for c in "$@"; do fixed "$c" > /dev/null || exit 2; done
[ -n "$ref" ] || ref=$(git branch --show-current)
[ -n "$ref" ] || usage

stamp=$(date -u +%m%d-%H%M%S)
active='' ids='' used=0 n=1
# why: every case once, then every case again, so a slow hour at GitHub does not fall on one case only
while [ "$n" -le "$runs" ]; do
    for cache in $caches; do
        for c in "$@"; do
            read -r gate commit base <<EOF
$(fixed "$c")
EOF
            w=$(weight "$gate")
            while [ -n "$active" ] && [ $((used + w)) -gt "$limit" ]; do sleep "$interval"; reap; done
            label="$c $cache $n $stamp"
            # gh prints the run's address
            url=$(gh workflow run benchmark.yml --ref "$ref" -f commit="$commit" -f base="$base" -f gate="$gate" \
                -f cold="$([ "$cache" = cold ] && echo true || echo false)" -f label="$label")
            id=$(printf '%s\n' "$url" | sed -n 's|.*/actions/runs/\([0-9][0-9]*\).*|\1|p')
            [ -n "$id" ] || { echo "benchmark.sh: gh named no run for \"$label\": $url" >&2; exit 1; }
            # why: on stderr as each starts, so the table can still be had when this script is stopped
            echo "started $id: $label" >&2
            active="$active $id:$w" ids="$ids $id" used=$((used + w))
        done
    done
    n=$((n + 1))
done
while [ -n "$active" ]; do sleep "$interval"; reap; done
# shellcheck disable=SC2086 # one id per word
table $ids
