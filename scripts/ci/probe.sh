#!/bin/sh
# Runs chosen Gradle tasks in the job of .github/workflows/probe.yml, a test as often as asked, and says what failed (#1548). To start one
# from a dev machine use scripts/dev/probe.sh, which also runs the check below before it dispatches.
# Usage: TASKS='<task>...' [TESTS='<filter>...'] [TIMES=<n>] sh scripts/ci/probe.sh check | run | answer
#   check   refuses a task, filter or count that is not allowed; prints fallback=<the ci.yml job whose caches fit the tasks>
#   run     runs the tasks TIMES times and leaves each run's log and test results in build/probe/<n>; exits 1 when a run failed
#   answer  prints what the runs in build/probe say, and writes it to build/probe/answer.md and the job's summary
# TASKS: :<module>:<task> with one of $test_tasks or $other_tasks, or one of $root_tasks for every module
# TESTS and TIMES (1 to 50) go with test tasks only; each filter holds for each task, as Gradle's --tests
# why: the values come from whoever may start a workflow, so they are only ever words of these sets and characters, never shell or options
set -euf
export LC_ALL=C
cd "$(dirname "$0")/../.."
test_tasks='jvmTest test testAndroidHostTest testDebugUnitTest'
other_tasks='detektChecks lint spotlessCheck verifyScreenshots'
root_tasks='detektChecks lint spotlessCheck'
out=build/probe
TASKS=${TASKS:-} TESTS=${TESTS:-} TIMES=${TIMES:-1}

# The modules, from settings.gradle.kts as in affected.sh
modules=$(sed -n 's/^include(\(.*\))/\1/p' settings.gradle.kts | tr -d '": ' | tr ',' ' ')

refuse() { echo "probe.sh: $*" >&2; exit 2; }
# among <word> <words>: the word is one of them
among() { [ -n "$1" ] && case " $2 " in *" $1 "*) return 0 ;; esac; return 1; }
is_test() { among "${1##*:}" "$test_tasks"; }

check() {
    [ -n "$modules" ] || refuse "found no one-line include(...) in settings.gradle.kts"
    fallback=tests only_tests=1 count=0
    for task in $TASKS; do
        count=$((count + 1))
        case $task in
            :*:*)
                module=${task#:} name=${task#:*:}
                among "${module%%:*}" "$modules" || refuse "no module of the project in '$task'"
                among "$name" "$test_tasks $other_tasks" || refuse "'$task' is not allowed; the tasks are: $test_tasks $other_tasks"
                ;;
            *)
                name=$task
                among "$name" "$root_tasks" || refuse "'$task' is not allowed; without a module the tasks are: $root_tasks"
                ;;
        esac
        is_test "$task" || only_tests=''
        # why: lint's caches hold what no other job has, so it wins in a mixed list
        case $name in
            lint) fallback=lint ;;
            detektChecks | spotlessCheck) [ "$fallback" = lint ] || fallback=static ;;
        esac
    done
    [ $count -gt 0 ] || refuse "no task given"
    for filter in $TESTS; do
        case $filter in *[!A-Za-z0-9_.*]*) refuse "'$filter' is no test filter: letters, digits, _ . and * only" ;; esac
        [ -n "$only_tests" ] || refuse "a test filter goes with test tasks only"
    done
    case $TIMES in '' | 0* | *[!0-9]* | ???*) refuse "'$TIMES' is no count from 1 to 50" ;; esac
    [ "$TIMES" -le 50 ] || refuse "'$TIMES' is no count from 1 to 50"
    [ "$TIMES" = 1 ] || [ -n "$only_tests" ] || refuse "only test tasks run more than once"
}

# collect <directory of the run> <exit code>: its test results and, for the first three failed runs, the reports
collect() {
    for m in $modules; do
        [ ! -d "$m/build/test-results" ] || {
            mkdir -p "$1/test-results/$m"
            (cd "$m/build/test-results" && find . -name '*.xml' -exec cp --parents -t "$OLDPWD/$1/test-results/$m" {} +)
        }
        [ "$2" != 0 ] && [ "$bad" -lt 3 ] || continue
        for from in reports outputs/roborazzi; do
            [ ! -d "$m/build/$from" ] || { mkdir -p "$1/$from" && cp -r "$m/build/$from" "$1/$from/$m"; }
        done
    done
}

run() {
    args=''
    for task in $TASKS; do
        args="$args $task"
        # why: --rerun, or a pass from the build cache would count as a run
        ! is_test "$task" || args="$args --rerun$(for filter in $TESTS; do printf ' --tests %s' "$filter"; done)"
    done
    rm -rf "$out"
    n=1 bad=0
    while [ "$n" -le "$TIMES" ]; do
        dir=$out/$n
        mkdir -p "$dir"
        # why: results of the run before must not count again
        for m in $modules; do rm -rf "$m/build/test-results"; done
        start=$(date +%s)
        # shellcheck disable=SC2086 # one argument per word; check allows no other characters
        ./gradlew --console=plain --continue $args > "$dir/log" 2>&1 && code=0 || code=$?
        echo $(($(date +%s) - start)) > "$dir/seconds"
        collect "$dir" "$code"
        ran=1
        [ -z "$only_tests" ] || grep -rqs '<testcase' "$dir/test-results" || ran=''
        [ -n "$ran" ] || { [ "$code" != 0 ] || echo "probe.sh: no test ran" >> "$dir/log"; code=1; }
        # why: last, so a run without it is one the time limit stopped
        echo "$code" > "$dir/exit"
        [ "$code" = 0 ] || bad=$((bad + 1))
        echo "probe.sh: run $n of $TIMES: exit $code after $(cat "$dir/seconds") s"
        # why: what fails before any test (a compile error, a filter that matches nothing) fails the same way each time
        [ -n "$ran" ] || break
        n=$((n + 1))
    done
    [ $bad = 0 ]
}

answer() {
    mkdir -p "$out"
    python3 - "$out" > "$out/answer.md" <<'EOF'
import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

out = Path(sys.argv[1])
times = int(os.environ["TIMES"])
runs = sorted((d for d in out.iterdir() if d.is_dir()), key=lambda d: int(d.name))
ended = [d for d in runs if (d / "exit").exists()]
failed = [d for d in ended if (d / "exit").read_text().strip() != "0"]
counts, failures = [], {}
for d in ended:
    count = 0
    for f in sorted(d.glob("test-results/**/*.xml")):
        try:
            cases = list(ET.parse(f).getroot().iter("testcase"))
        except ET.ParseError:
            continue
        for case in cases:
            count += case.find("skipped") is None
            for tag in ("failure", "error"):
                for problem in case.findall(tag):
                    text = problem.get("message") or problem.text or ""
                    lines = [line.rstrip() for line in text.splitlines() if line.strip()][:4]
                    # the task is the results' directory: <run>/test-results/<module>/<task>/...
                    module, task = f.relative_to(d / "test-results").parts[:2]
                    name = f":{module}:{task} {case.get('classname')}.{case.get('name')}"
                    failures.setdefault(name, []).append((d.name, [line[:300] for line in lines]))
    counts.append(count)


def spread(values):
    return str(min(values)) if min(values) == max(values) else f"{min(values)} to {max(values)}"


asked = " ".join(os.environ["TASKS"].split() + [f"--tests {f}" for f in os.environ["TESTS"].split()])
if not runs:
    verdict = "nothing ran"
elif failed:
    verdict = f"{len(failed)} of {len(ended)} runs failed" if times > 1 else "failed"
elif len(ended) == times:
    verdict = f"all {times} runs passed" if times > 1 else "passed"
else:
    verdict = f"{len(ended)} runs passed"
if len(runs) > len(ended):
    verdict += f", and the time limit stopped run {runs[-1].name} of {times}"
elif runs and len(ended) < times:
    verdict += f"; the other {times - len(ended)} were not started, since no test ran"
print(f"**{verdict}**: `{asked}` at {os.environ.get('GITHUB_SHA', 'HEAD')[:8]}\n")
if ended:
    seconds = [int((d / "seconds").read_text()) for d in ended]
    took = f"{seconds[0]} s" + (f" for the first run, then {spread(seconds[1:])} s" if seconds[1:] else "")
    print((f"Tests in a run: {spread(counts)}. " if any(counts) else "") + f"Time: {took}.")
for name, hits in sorted(failures.items(), key=lambda item: -len(item[1])):
    in_runs = sorted({int(run) for run, _ in hits})
    print(f"\n- {len(in_runs)} of {len(ended)} (run {', '.join(map(str, in_runs))}): `{name}`\n")
    print("\n".join(f"      {line}" for line in hits[0][1]))
# what a run says when no test names the failure, and where the one that was stopped had got to
shown = failed[:1] if failed and not failures else runs[-1:] if len(runs) > len(ended) else []
for d in shown:
    log = [line.replace(os.getcwd() + "/", "") for line in (d / "log").read_text(errors="replace").splitlines()]
    says = re.compile(r"^(e|w): |FAILED|^\S+\.(kts?|java|xml):\d+|^> (?!Task |Configure |Run with )|^\* What went wrong|^probe\.sh: |error:")
    lines = [line for line in log if says.search(line)][:40] if d in failed else []
    print(f"\nThe log of run {d.name}:\n")
    print("\n".join(f"    {line[:300]}" for line in lines or log[-15:]))
EOF
    cat "$out/answer.md"
    [ -z "${GITHUB_STEP_SUMMARY:-}" ] || cat "$out/answer.md" >> "$GITHUB_STEP_SUMMARY"
}

case ${1:-} in
    check) check; echo "fallback=$fallback" ;;
    run) check; run ;;
    answer) check; answer ;;
    *) sed -n 's/^# \{0,1\}//; /^Usage:/,/^TESTS/p' "$0" >&2; exit 2 ;;
esac
