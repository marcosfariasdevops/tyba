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
expect "" 629680ae true sharedLogic
expect 629680ae 629680ae false sharedLogic
expect 629680ae^ 629680ae true sharedLogic
expect fea53d28^ fea53d28 false sharedLogic
expect fea53d28^ fea53d28 false androidApp desktopApp
# why: androidApp depends on sharedLogic, so a sharedLogic change runs the release builds too
expect 629680ae^ 629680ae true androidApp desktopApp
expect 0000000000000000000000000000000000000000 629680ae true sharedLogic
NIGHTLY_FORCE=1 expect 629680ae 629680ae true sharedLogic

# 539abeaf changes only packaging/flatpak/tyba.sh.
NIGHTLY_TEST_JOB=flatpak-arm64 expect 539abeaf^ 539abeaf true desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect fea53d28^ fea53d28 false desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect 629680ae^ 629680ae false desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect bcc41e29^ bcc41e29 true desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 expect "" 539abeaf true desktopApp
NIGHTLY_TEST_JOB=flatpak-arm64 NIGHTLY_FORCE=1 expect 539abeaf 539abeaf true desktopApp
expect 539abeaf^ 539abeaf false desktopApp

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
want=":sharedLogic:pitest
-Ppitest.packages=player.*
-Ppitest.targetTests=$pkg.player.*,$pkg.watch.WatchPlaybackTest
-Ppitest.threshold=65
:sharedLogic:pitest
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

# repeat <attempt> <the run's jobs as JSON> <the output> <the gh calls that write>
repeat() {
    : > "$NIGHTLY_STATE/gh-calls"
    got=$(PATH="$NIGHTLY_STATE/repeat:$PATH" GH_REPO=owner/repo JOBS="{\"jobs\":[$2]}" GH_CALLS="$NIGHTLY_STATE/gh-calls" \
        sh scripts/ci/nightly.sh repeat 42 "$1" 2>&1) || got="exit $?"
    calls=$(cat "$NIGHTLY_STATE/gh-calls")
    if [ "$got" != "$3" ] || [ "$calls" != "$4" ]; then
        printf 'FAIL repeat attempt %s of %s\n  want: %s, %s\n  got:  %s, %s\n' "$1" "$2" "$3" "$4" "$got" "$calls"
        failed=1
    fi
}
mkdir -p "$NIGHTLY_STATE/repeat"
cat > "$NIGHTLY_STATE/repeat/gh" <<'EOF'
#!/bin/sh
case "$*" in
    *"-X POST"*) echo "$4" >> "$GH_CALLS" ;;
    *) while [ "$1" != --jq ]; do shift; done; printf '%s' "$JOBS" | jq -r "$2" ;;
esac
EOF
chmod +x "$NIGHTLY_STATE/repeat/gh"
lost='{"conclusion":"cancelled","runner_id":0,"steps":[]}'
green='{"conclusion":"success","runner_id":7,"steps":[{}]}'
red='{"conclusion":"failure","runner_id":7,"steps":[{}]}'
stopped='{"conclusion":"cancelled","runner_id":7,"steps":[{}]}'
left_out='{"conclusion":"skipped","runner_id":0,"steps":[]}'
again=repos/owner/repo/actions/runs/42/rerun-failed-jobs
repeat 1 "$green,$lost" repeated=true "$again"
repeat 3 "$lost,$red" repeated=true "$again"
repeat 4 "$green,$lost" repeated=false ""
repeat 1 "$green,$red" repeated=false ""
repeat 1 "$stopped,$left_out" repeated=false ""

[ $failed = 0 ] && echo "nightly.sh: all cases pass"
exit $failed
