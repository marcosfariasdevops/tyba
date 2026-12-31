#!/bin/sh
# why: caches.sh deletes caches, and a wrong choice leaves every job cold (#1544); CI runs this with a fake gh
# Usage: sh scripts/ci/caches-test.sh
set -eu
cd "$(dirname "$0")/../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
failed=0

cat > "$tmp/gh" <<'EOF'
#!/bin/sh
case "$1 $2" in
    'cache list') [ ! -f "$FAKE/list-fails" ] || exit 1; cat "$FAKE/list" ;;
    'cache delete') echo "$3" >> "$FAKE/deleted"; [ ! -f "$FAKE/delete-fails" ] ;;
    'pr list') echo '["refs/pull/7/merge"]' ;;
    'api repos/o/r/actions/runs/1') echo '{"created_at":"2026-01-02T00:00:00Z","run_started_at":"2026-01-03T00:00:00Z"}' | jq -r "$4" ;;
    'api --paginate') [ ! -f "$FAKE/api-fails" ] || { echo "HTTP 403: rate limit" >&2; exit 1; }; cat "$FAKE/all" ;;
    *) echo "unexpected gh $*" >&2; exit 2 ;;
esac
EOF
chmod +x "$tmp/gh"
export PATH="$tmp:$PATH" FAKE="$tmp" GH_REPO=o/r REF=refs/heads/dev RUN_ID=1

# expect <case> <ids deleted, separated by spaces> <command>...
expect() {
    name=$1 want=$2
    shift 2
    rm -f "$tmp/deleted"
    sh scripts/ci/caches.sh "$@" > "$tmp/out" 2>&1 || { echo "FAIL $name: exit $?"; cat "$tmp/out"; failed=1; }
    got=$([ ! -f "$tmp/deleted" ] || paste -sd' ' "$tmp/deleted")
    [ "$got" = "$want" ] || { printf 'FAIL %s: want "%s", got "%s"\n' "$name" "$want" "$got"; failed=1; }
}

cat > "$tmp/list" <<'EOF'
[{"id":1,"key":"gradle-home-old","createdAt":"2026-01-01T00:00:00Z"},
 {"id":2,"key":"gradle-home-older","createdAt":"2025-12-31T00:00:00Z"},
 {"id":3,"key":"gradle-home-new","createdAt":"2026-01-02T00:10:00Z"},
 {"id":4,"key":"gradle-home-newer-push","createdAt":"2026-01-02T00:05:00Z"}]
EOF
expect "what was there before this run goes" "1 2" superseded gradle-home- gradle-home-new
expect "nothing goes when the new entry is missing" "" superseded gradle-home- gradle-home-unsaved
touch "$tmp/delete-fails"
expect "a failed delete does not fail the job" "1 2" superseded gradle-home- gradle-home-new
rm "$tmp/delete-fails"
touch "$tmp/list-fails"
expect "a failed list deletes nothing" "" superseded gradle-home- gradle-home-new
rm "$tmp/list-fails"
expect "retired entries of dev stay" "" retired gradle-build-lint-
REF=refs/pull/7/merge expect "a pull request's retired entries go" "1 2" retired gradle-build-lint-

now=$(date -u +%Y-%m-%dT%H:%M:%SZ) old=2026-01-01T00:00:00Z
# cache <id> <ref> <key> <created> <MB>
cache() { printf '{"id":%s,"ref":"%s","key":"%s","created_at":"%s","size_in_bytes":%s000000}\n' "$@"; }
{
    cache 1 refs/heads/dev gradle-home-a $old 1500
    cache 2 refs/heads/milestone/33-x gradle-build-compile-a $old 100
    cache 3 refs/heads/master gradle-home-tests-a $old 900
    cache 4 refs/heads/chore/1-x gradle-build-lint-a $old 200
    cache 5 refs/heads/chore/1-x gradle-build-lint-b "$now" 200
    cache 6 refs/pull/7/merge gradle-pr-lint-a $old 100
    cache 7 refs/pull/8/merge gradle-pr-lint-a $old 100
    cache 8 refs/heads/master codeql-a $old 4
} > "$tmp/all"
expect "only old Gradle entries of refs that keep none are swept" "2 3 4 7" sweep

sha=0123456789012345678901234567890123456789
{
    cache 1 refs/heads/dev "codeql-overlay-base-database-2-aa-python-2.1-$sha-1-1" 2026-01-01T00:00:00Z 10
    cache 2 refs/heads/dev "codeql-overlay-base-database-2-aa-python-2.1-$sha-2-1" 2026-01-02T00:00:00Z 10
    cache 3 refs/heads/dev "codeql-overlay-base-database-2-aa-go-2.1-$sha-1-1" 2026-01-01T00:00:00Z 10
    cache 4 refs/heads/dev "codeql-dependencies-1-Linux-go" 2026-01-01T00:00:00Z 10
} > "$tmp/all"
expect "only superseded overlay-base databases go" "1" codeql

# checked <ok|bad> <case> <text the output must hold> [CACHE_LIMIT_MB]
checked() {
    if CACHE_LIMIT_MB=${4:-8000} sh scripts/ci/caches.sh check > "$tmp/out" 2>&1; then got=ok; else got=bad; fi
    { [ "$got" = "$1" ] && grep -Fq -- "$3" "$tmp/out"; } || { echo "FAIL $2: $got"; cat "$tmp/out"; failed=1; }
}
checked bad "missing entries" "dev has no gradle-build-static- entry"
{
    cache 1 refs/heads/dev gradle-home-a $old 1500
    cache 2 refs/heads/dev android-sdk-a $old 281
    for job in configure static tests android-tests goldens lint; do cache 3 refs/heads/dev "gradle-build-$job-a" $old 100; done
} > "$tmp/all"
touch "$tmp/api-fails"
checked bad "a failed call says so" "cannot list the caches"
! grep -q 'dev has no' "$tmp/out" || { echo "FAIL a failed call reads as missing entries"; failed=1; }
if sh scripts/ci/caches.sh sweep > /dev/null 2>&1; then echo "FAIL sweep passes a failed call"; failed=1; fi
rm "$tmp/api-fails"
checked ok "everything is there" "total: 2381 MB"
checked bad "over the limit" "2381 MB pass the limit of 2000 MB" 2000
sed -i s,refs/heads/dev,refs/heads/master, "$tmp/all"
checked bad "another ref's entry does not count" "dev has no gradle-home- entry"

[ $failed = 0 ] && echo "caches-test.sh: passed"
exit $failed
