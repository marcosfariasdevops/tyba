#!/bin/sh
# why: every change to the CI is kept or taken out by this table, so a wrong median or a red run counted as fast decides wrong (#1543)
# Usage: sh scripts/dev/tests/benchmark-test.sh
. "$(dirname "$0")/lib.sh"
benchmark=$scripts/dev/benchmark.sh
export BENCHMARK_INTERVAL=0 XDG_CACHE_HOME="$tmp/cache"

# job <id> <name> <conclusion> <minute it starts> <minute it ends> [<minutes it waited before>]
job() {
    printf '{"id":%s,"name":"gate / %s","conclusion":"%s","created_at":"2026-01-01T00:%02d:00Z","started_at":"2026-01-01T00:%02d:00Z","completed_at":"2026-01-01T00:%02d:00Z"}' "$1" "$2" "$3" $(($4 - ${6:-0})) "$4" "$5"
}
# a_run <id> <title> <jobs, comma separated> [<attempt>]
a_run() {
    gh_rule 0 "run view $1 --json *" "echo '{\"displayTitle\":\"$2\",\"status\":\"completed\",\"attempt\":${4:-1}}'"
    gh_rule 0 "api repos/{owner}/{repo}/actions/runs/$1/jobs*" "echo '{\"jobs\":[$3]}'"
}
warm_log="cat <<'LOG'
2026-01-01T00:00:01.0000000Z Cache not found for input keys: gradle-home-compile-abc, gradle-home-compile-
2026-01-01T00:00:02.0000000Z Cache restored from key: gradle-build-tests-7bf6dfd6809c4067c977a20e0d9a56e501cdd30b
2026-01-01T00:00:03.0000000Z 10 actionable tasks: 6 executed, 3 from cache, 1 up-to-date
2026-01-01T00:00:04.0000000Z 1 actionable task: 1 from cache
LOG"

# The table: medians and spread of the green runs, a red one listed and left out
new_repo
a_run 1 'benchmark small warm 1 s' "$(job 11 checks success 0 1),$(job 12 compile success 2 8 1),$(job 13 lint skipped 1 1)"
a_run 2 'benchmark small warm 2 s' "$(job 21 checks success 0 1),$(job 22 compile success 1 9),$(job 23 check success 9 10)"
a_run 3 'benchmark small warm 3 s' "$(job 31 checks success 0 1),$(job 32 compile failure 1 40)"
gh_rule 0 '*jobs/12/logs' "$warm_log"
gh_rule 0 '*jobs/22/logs' "$warm_log"
gh_rule 0 '*jobs/*/logs' 'echo nothing'
out=$(sh "$benchmark" table 1 2 3 2>&1) && code=0 || code=$?
expect "a red run exits 1" [ "$code" = 1 ]
expect "the case's medians" has "$out" "| small | warm | 2 | 8.5 (7 to 10) | 8.5 (7 to 10) | 1 | 4 of 11 |"
expect "the job's medians" has "$out" "| small | warm | compile | 7 (6 to 8) | 1 | 4 of 11 |"
expect "a job without Gradle has no tasks" has "$out" "| small | warm | checks | 1 (1 to 1) | 0 | - |"
expect "a skipped job is left out" ! has "$out" "| lint |"
expect "a skipped job's log is not read" ! gh_called '*jobs/13/logs'
expect "a green run's row" has "$out" "| 1 | small | warm | green | 7 | 60 | 7 | 7bf6dfd6 |"
expect "a red run's row names the job" has "$out" "| 3 | small | warm | compile failure |"
sh "$benchmark" table 1 2 > /dev/null 2>&1 && code=0 || code=$?
expect "green runs exit 0" [ "$code" = 0 ]
expect "a run is asked for once" [ "$(grep -c '/runs/1/jobs' "$FAKE_GH/calls") $(grep -c 'jobs/12/logs' "$FAKE_GH/calls")" = "1 1" ]
expect "a job without Gradle has its log left alone" ! gh_called '*jobs/11/logs'
gh_rule 0 'run view 4 --json *' "echo '{\"displayTitle\":\"benchmark small warm 4 s\",\"status\":\"in_progress\"}'"
sh "$benchmark" table 4 > /dev/null 2>&1 && code=0 || code=$?
expect "a run that has not ended is refused" [ "$code" = 1 ]
expect "runs with the caches of one commit get no warning" ! has "$out" "different commits of dev"
a_run 5 'benchmark small warm 5 s' "$(job 51 checks success 0 1),$(job 52 compile success 1 3)" 2
out=$(sh "$benchmark" table 1 5 2>&1) && code=0 || code=$?
expect "a run started again exits 1" [ "$code" = 1 ]
expect "it is marked" has "$out" "| 5 | small | warm | attempt 2, left out |"
expect "and is in no median" has "$out" "| small | warm | 1 | 7 (7 to 7) |"
sed -i 's/7bf6dfd6809c4067c977a20e0d9a56e501cdd30b/1234567890c4067c977a20e0d9a56e501cdd30b0/' "$tmp/cache/tyba/benchmark/2/22.log"
out=$(sh "$benchmark" table 1 2 2>&1) || true
expect "caches of two commits of dev are said" has "$out" "different commits of dev (12345678 7bf6dfd6)"

# A job that waits while a longer one runs does not hold the run up
a_run 7 'benchmark full cold 7 s' "$(job 71 checks success 0 1),$(job 72 tests success 1 13),$(job 73 lint success 11 14 10)"
out=$(sh "$benchmark" table 7 2>&1) || true
expect "the wall time is the longest chain of jobs" has "$out" "| 7 | full | cold | green | 13 | 60 | 16 |"

# A run whose log cannot be read is left out whole, not counted by the jobs read before it
new_repo
a_run 9 'benchmark small warm 9 s' "$(job 92 compile success 1 7)"
a_run 8 'benchmark small warm 8 s' "$(job 81 checks success 0 1),$(job 82 compile success 1 3)"
gh_rule 0 '*jobs/92/logs' "$warm_log"
gh_rule 1 '*jobs/82/logs' 'echo rate limit >&2'
out=$(sh "$benchmark" table 9 8 2>&1) && code=0 || code=$?
expect "a run read in part exits 1" [ "$code" = 1 ]
expect "it is named" has "$out" "left out run 8"
expect "and is in no median" has "$out" "| small | warm | 1 | 6 (6 to 6) |"

# run: dispatches each case, finds it by its name and waits under the job limit
new_repo
cat > "$FAKE_GH/dispatch" <<'EOF'
n=$(($(cat "$FAKE_GH/n" 2> /dev/null || echo 100) + 1))
echo $n > "$FAKE_GH/n"
for a; do case $a in label=*) echo "{\"databaseId\":$n,\"attempt\":1,\"status\":\"completed\",\"displayTitle\":\"benchmark ${a#label=}\"}" >> "$FAKE_GH/runs" ;; esac; done
echo "https://github.com/o/r/actions/runs/$n"
EOF
gh_rule 0 'workflow run benchmark.yml *' 'sh "$FAKE_GH/dispatch" "$@"'
gh_rule 0 'run list --workflow benchmark.yml *' 'jq -s . "$FAKE_GH/runs"'
gh_rule 0 'run view * --json *' 'jq --argjson n "$3" "select(.databaseId == \$n)" "$FAKE_GH/runs"'
gh_rule 0 'api repos/*/jobs?per_page=100' "echo '{\"jobs\":[$(job 1 checks success 0 1)]}'"
gh_rule 0 '*jobs/*/logs' 'echo nothing'
rm -f "$FAKE_GH/runs" "$FAKE_GH/n"
out=$(sh "$benchmark" run --ref ci/1-a --runs 2 --jobs 6 small full 2>&1) && code=0 || code=$?
expect "green runs exit 0" [ "$code" = 0 ]
expect "two runs of two cases, cold and warm" [ "$(grep -c '^workflow run' "$FAKE_GH/calls")" = 8 ]
expect "it measures the branch" gh_called 'workflow run benchmark.yml --ref ci/1-a *'
expect "a small case is the light gate, cold" gh_called '*-f base=50a912456dc268c4f4491dab1246cf559813b093 -f gate=light -f cold=true *'
expect "a full case is the full gate, warm" gh_called '*-f base=954d62996e9f3f3360d0270a11783d5e7813a860 -f gate=full -f cold=false *'
expect "it says which run it started" has "$out" "started 101: small cold 1"
expect "a cold run has no misses to count" has "$out" "| small | cold | 2 | 1 (1 to 1) | 1 (1 to 1) | - | - |"
expect "the table covers both" has "$out" "| full | warm | 2 |"
# why: small takes 2 of the 6 jobs and full takes 6, so full must wait for small to end
expect "it waits before going over the limit" [ "$(sed -n '/^workflow run/=' "$FAKE_GH/calls" | sed -n 2p)" -gt "$(sed -n '/^run list/=' "$FAKE_GH/calls" | head -1)" ]

# A dispatch GitHub refuses costs its own run, not the table of the others
new_repo
gh_rule 1 'workflow run benchmark.yml * -f gate=full *' 'echo refused >&2'
gh_rule 0 'workflow run benchmark.yml *' 'echo https://github.com/o/r/actions/runs/1'
gh_rule 0 'run list --workflow benchmark.yml *' "echo '[{\"databaseId\":1,\"status\":\"completed\"}]'"
a_run 1 'benchmark small warm 1 s' "$(job 12 compile success 1 7)"
gh_rule 0 '*jobs/12/logs' "$warm_log"
out=$(sh "$benchmark" run --ref a --runs 1 --cache warm full small 2>&1) && code=0 || code=$?
expect "a refused dispatch exits 1" [ "$code" = 1 ]
expect "and is named" has "$out" 'could not start "full warm 1'
expect "the other run still has its table" has "$out" "| small | warm | 1 |"

new_repo
sh "$benchmark" run --ref a nosuch > /dev/null 2>&1 && code=0 || code=$?
expect "an unknown case exits 2" [ "$code" = 2 ]
expect "and dispatches nothing" [ ! -s "$FAKE_GH/calls" ]
sh "$benchmark" > /dev/null 2>&1 && code=0 || code=$?
expect "no command exits 2" [ "$code" = 2 ]
finish_tests
