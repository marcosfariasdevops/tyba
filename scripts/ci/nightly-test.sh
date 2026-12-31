#!/bin/sh
# why: nightly.sh decides which nightly jobs run, so a wrong answer silently drops fuzzing, PIT or the release builds; CI runs this (#459)
# Usage: sh scripts/ci/nightly-test.sh
set -eu
cd "$(dirname "$0")/../.."
failed=0
NIGHTLY_STATE=$(mktemp -d)
export NIGHTLY_STATE
trap 'rm -rf "$NIGHTLY_STATE"' EXIT

# expect <commit last passed, or "" for none> <commit now> <expected run= value> <module>...
expect() {
    job=${NIGHTLY_TEST_JOB:-job}
    last=$1
    rm -f "$NIGHTLY_STATE/$job.sha"
    [ -z "$1" ] || echo "$1" > "$NIGHTLY_STATE/$job.sha"
    head=$2 want=$3
    shift 3
    got=$(NIGHTLY_HEAD=$head sh scripts/ci/nightly.sh changed "$job" "$@")
    if [ "$got" != "run=$want" ]; then
        printf 'FAIL last %s, now %s, modules %s\n  want: run=%s\n  got:  %s\n' "${last:-none}" "$head" "$*" "$want" "$got"
        failed=1
    fi
}

# 629680ae changes only sharedLogic's tests; fea53d28 changes only docs/build-performance.md
expect "" 629680ae true core:sharedLogic
expect 629680ae 629680ae false core:sharedLogic
expect 629680ae^ 629680ae true core:sharedLogic
expect fea53d28^ fea53d28 false core:sharedLogic
expect fea53d28^ fea53d28 false app:androidApp app:desktopApp
# why: androidApp depends on sharedLogic, so a sharedLogic change runs the release builds too
expect 629680ae^ 629680ae true app:androidApp app:desktopApp
expect 0000000000000000000000000000000000000000 629680ae true core:sharedLogic
NIGHTLY_FORCE=1 expect 629680ae 629680ae true core:sharedLogic

# 539abeaf changes only packaging/flatpak/tyba.sh.
NIGHTLY_TEST_JOB=flatpak-arm64 expect 539abeaf^ 539abeaf true app:desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect fea53d28^ fea53d28 false app:desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect 629680ae^ 629680ae false app:desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect bcc41e29^ bcc41e29 true app:desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect "" 539abeaf true app:desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 NIGHTLY_FORCE=1 expect 539abeaf 539abeaf true app:desktopApp
expect 539abeaf^ 539abeaf false app:desktopApp

# The iOS workflow follows the ios= line of affected.sh, not check=, whose tasks never name iosApp (#1690)
NIGHTLY_TEST_JOB=ios expect 629680ae^ 629680ae true
NIGHTLY_TEST_JOB=ios expect fea53d28^ fea53d28 false
NIGHTLY_TEST_JOB=ios expect 539abeaf^ 539abeaf false
NIGHTLY_TEST_JOB=ios expect "" fea53d28 true
# changing <path>: a commit no branch holds, which changes that file alone on top of fea53d28
changing() {
    export GIT_INDEX_FILE="$NIGHTLY_STATE/index"
    git read-tree fea53d28
    git update-index --add --cacheinfo "100644,$(echo 'build: {}' | git hash-object -w --stdin),$1"
    tree=$(git write-tree)
    unset GIT_INDEX_FILE
    git -c user.name=test -c user.email=test@example.invalid commit-tree "$tree" -p fea53d28 -m "$1"
}
NIGHTLY_TEST_JOB=ios expect fea53d28 "$(changing config/detekt/detekt.yml)" false
NIGHTLY_TEST_JOB=ios expect fea53d28 "$(changing scripts/ios/proof.sh)" true
NIGHTLY_TEST_JOB=ios expect fea53d28 "$(changing .github/workflows/ios.yml)" true
NIGHTLY_TEST_JOB=ios expect fea53d28 "$(changing scripts/package/device-library.sh)" true
for module in app/desktopApp app/desktop-webview; do
    NIGHTLY_TEST_JOB=flatpak-arm64 expect fea53d28 "$(changing "$module/src/test/kotlin/OneTest.kt")" false app:desktopApp
    NIGHTLY_TEST_JOB=flatpak-arm64 expect fea53d28 "$(changing "$module/src/main/kotlin/One.kt")" true app:desktopApp
done

# Capture what the nightly passes to Gradle without running the mutation tests.
fixture="$NIGHTLY_STATE/fixture"
mkdir -p "$fixture/scripts/ci"
cp scripts/ci/nightly.sh "$fixture/scripts/ci/"
cat > "$fixture/gradlew" <<'EOF'
#!/bin/sh
printf '%s\n' "$@" >> "$PIT_INVOCATIONS"
EOF
chmod +x "$fixture/gradlew"
calls="$NIGHTLY_STATE/pit-arguments"
GIT_DIR=$(git rev-parse --absolute-git-dir) NIGHTLY_FORCE=1 PIT_GROUPS='player trackers' \
    PIT_INVOCATIONS="$calls" sh "$fixture/scripts/ci/nightly.sh" pitest
pkg=io.gitlab.marcosfariasdev.tyba.sharedlogic
want=":core:sharedLogic:pitest
-Ppitest.packages=player.*
-Ppitest.targetTests=$pkg.player.*,$pkg.watch.WatchPlaybackTest
-Ppitest.threshold=65
:core:sharedLogic:pitest
-Ppitest.packages=trackers.*
-Ppitest.targetTests=$pkg.trackers.*
-Ppitest.threshold=59"
got=$(cat "$calls")
if [ "$got" != "$want" ]; then
    printf 'FAIL PIT group selection\n  want:\n%s\n  got:\n%s\n' "$want" "$got"
    failed=1
fi

# report <open issues as JSON> <conclusion> <the gh calls that write, one per line>
report() {
    : > "$NIGHTLY_STATE/gh-calls"
    PATH="$NIGHTLY_STATE/bin:$PATH" GH_REPO=owner/repo OPEN_ISSUES=$1 GH_CALLS="$NIGHTLY_STATE/gh-calls" \
        sh scripts/ci/nightly.sh report desktop "$2" 42 > /dev/null 2>&1 && code=0 || code=$?
    got=$(cat "$NIGHTLY_STATE/gh-calls")
    # why: an issue list gh cannot read (no JSON here) must stop the report, not open a second issue
    [ "$1" = unreadable ] && want_code=1 || want_code=0
    if [ "$got" != "$3" ] || [ $((code != 0)) != $want_code ]; then
        printf 'FAIL report %s with open issues %s (exit %s)\n  want: %s\n  got:  %s\n' "$2" "$1" "$code" "$3" "$got"
        failed=1
    fi
}
mkdir -p "$NIGHTLY_STATE/bin"
cat > "$NIGHTLY_STATE/bin/gh" <<'EOF'
#!/bin/sh
case "$1 $2" in
    "issue list")
        while [ "$1" != --jq ]; do shift; done
        printf '%s' "$OPEN_ISSUES" | jq -r "$2"
        ;;
    "api "*) echo "- package-macos-x64: failure" ;;
    "issue create") echo "issue create $4 $8" >> "$GH_CALLS" ;;
    *) echo "$1 $2 $3" >> "$GH_CALLS" ;;
esac
EOF
chmod +x "$NIGHTLY_STATE/bin/gh"
other='{"number":6,"title":"The nightly run of nightly fails"}'
own='{"number":7,"title":"The nightly run of desktop fails"}'
create="label create nightly
issue create The nightly run of desktop fails owner"
report "[]" success ""
report "[$other]" success ""
report "[$other,$own]" success "issue close 7"
report "[]" failure "$create"
report "[$other]" failure "$create"
for conclusion in failure cancelled timed_out; do report "[$other,$own]" "$conclusion" "issue comment 7"; done
report unreadable failure ""

# repeat <the output> <how many times the failed jobs start again> <attempt>=<conclusion>:<its jobs as JSON>...
# Each attempt after the first shows only once the one before it was started again, after looks that do not find it ended yet
repeat() {
    want=$1 want_calls=$2
    shift 2
    run=$(mktemp -d "$NIGHTLY_STATE/run.XXXXXX")
    echo "${1%%=*}" > "$run/attempt"
    for a; do
        b=${a#*=}
        echo "${b%%:*}" > "$run/conclusion.${a%%=*}"
        echo "{\"jobs\":[${b#*:}]}" > "$run/jobs.${a%%=*}"
    done
    touch "$run/calls" "$run/looks"
    got=$(PATH="$NIGHTLY_STATE/repeat:$PATH" GH_REPO=owner/repo GH_RUN="$run" REPEAT_INTERVAL=0 \
        timeout 20 sh scripts/ci/nightly.sh repeat 42 2> /dev/null) || got="exit $?"
    calls=$(wc -l < "$run/calls")
    if [ "$got" != "$want" ] || [ "$calls" -ne "$want_calls" ]; then
        printf 'FAIL repeat %s\n  want: %s, %s repeats\n  got:  %s, %s repeats\n' "$*" "$want" "$want_calls" "$got" "$calls"
        failed=1
    fi
}
mkdir -p "$NIGHTLY_STATE/repeat"
cat > "$NIGHTLY_STATE/repeat/gh" <<'EOF'
#!/bin/sh
cd "$GH_RUN" || exit 1
attempt=$(cat attempt)
case "$*" in
    "api -X POST repos/owner/repo/actions/runs/42/rerun-failed-jobs")
        # the first request to repeat an attempt fails
        [ -e "refused.$attempt" ] || { touch "refused.$attempt"; exit 1; }
        echo again >> calls
        echo $((attempt + 1)) > attempt
        # the looks after a repeat: the old attempt still, a failed request, a running attempt
        printf 'stale\nerror\nrunning\n' >> looks ;;
    "api repos/owner/repo/actions/runs/42/jobs?per_page=100 --jq "*)
        # the first look at an attempt's jobs fails
        [ -e "asked.$attempt" ] || { touch "asked.$attempt"; exit 1; }
        jq -r "$4" "jobs.$attempt" ;;
    "api repos/owner/repo/actions/runs/42 --jq "*)
        look=$(head -n 1 looks)
        sed -i 1d looks
        case $look in
            error) exit 1 ;;
            running) run="{\"run_attempt\":$attempt,\"status\":\"in_progress\",\"conclusion\":null}" ;;
            stale) run="{\"run_attempt\":$((attempt - 1)),\"status\":\"completed\",\"conclusion\":\"failure\"}" ;;
            *) run="{\"run_attempt\":$attempt,\"status\":\"completed\",\"conclusion\":\"$(cat "conclusion.$attempt")\"}" ;;
        esac
        echo "$run" | jq -r "$4" ;;
    *) exit 99 ;;
esac
EOF
chmod +x "$NIGHTLY_STATE/repeat/gh"
lost='{"conclusion":"cancelled","runner_id":0,"steps":[]}'
green='{"conclusion":"success","runner_id":7,"steps":[{}]}'
red='{"conclusion":"failure","runner_id":7,"steps":[{}]}'
stopped='{"conclusion":"cancelled","runner_id":7,"steps":[{}]}'
left_out='{"conclusion":"skipped","runner_id":0,"steps":[]}'
repeat conclusion=success 1 "1=failure:$green,$lost" "2=success:$green"
repeat conclusion=success 2 "1=failure:$lost,$red" "2=failure:$lost" "3=success:$green"
repeat conclusion=failure 3 "1=failure:$lost" "2=failure:$lost" "3=failure:$lost" "4=failure:$lost"
repeat conclusion=failure 1 "1=failure:$lost" "2=failure:$red"
repeat conclusion=cancelled 1 "1=failure:$lost" "2=cancelled:$lost"
repeat conclusion=failure 0 "1=failure:$green,$red"
repeat conclusion=failure 0 "1=failure:$stopped,$left_out"
repeat conclusion=failure 0 "4=failure:$green,$lost"

# why: GitHub sends no event for a run GITHUB_TOKEN started, so without these a release loses its repeat and nobody sees it (#1770)
for workflow in release ios; do
    grep -q 'gh workflow run nightly-report.yml --ref "$GITHUB_REF_NAME" -f run-id="$GITHUB_RUN_ID"' ".github/workflows/$workflow.yml" || {
        echo "FAIL $workflow.yml does not ask nightly-report.yml to watch it"
        failed=1
    }
done
grep -q '^      run-id:$' .github/workflows/nightly-report.yml || { echo "FAIL nightly-report.yml takes no run-id"; failed=1; }

[ $failed = 0 ] && echo "nightly.sh: all cases pass"
exit $failed
