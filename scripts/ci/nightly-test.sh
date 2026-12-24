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

# The iOS workflow follows the ios= line of affected.sh, not check=, whose tasks never name iosApp (#1690)
NIGHTLY_TEST_JOB=ios expect 629680ae^ 629680ae true
NIGHTLY_TEST_JOB=ios expect fea53d28^ fea53d28 false
NIGHTLY_TEST_JOB=ios expect 539abeaf^ 539abeaf false
NIGHTLY_TEST_JOB=ios expect "" fea53d28 true
# why: no commit changes the detekt config alone, so this makes one no branch holds
export GIT_INDEX_FILE="$NIGHTLY_STATE/index"
git read-tree fea53d28
git update-index --add --cacheinfo "100644,$(echo 'build: {}' | git hash-object -w --stdin),config/detekt/detekt.yml"
tree=$(git write-tree)
unset GIT_INDEX_FILE
detekt=$(git -c user.name=test -c user.email=test@example.invalid commit-tree "$tree" -p fea53d28 -m 'detekt config')
NIGHTLY_TEST_JOB=ios expect fea53d28 "$detekt" false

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

[ $failed = 0 ] && echo "nightly.sh: all cases pass"
exit $failed
