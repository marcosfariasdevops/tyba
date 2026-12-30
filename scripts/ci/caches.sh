#!/bin/sh
# The Actions caches within their 10 GB (#1544, docs/build-performance.md). Needs gh, jq and a token with actions: write.
# Usage:
#   sh scripts/ci/caches.sh superseded <prefix> <key>  deletes the entries of <prefix> on $REF created before this run ($RUN_ID),
#                                                      once <key> is in the list
#   sh scripts/ci/caches.sh retired <prefix>           deletes the entries of <prefix> on $REF, a pull request's, created before this run
#   sh scripts/ci/caches.sh sweep                      deletes the Gradle entries, over a day old, of refs that keep none, and runs codeql
#   sh scripts/ci/caches.sh codeql                     deletes CodeQL's overlay-base databases but the newest of each language
#   sh scripts/ci/caches.sh check                      fails when dev misses an entry or the total passes CACHE_LIMIT_MB (default 8000)
# GH_REPO names the repository.
set -eu

# why: a failed call must not read as a repository without caches
all() {
    gh api --paginate "repos/$GH_REPO/actions/caches?per_page=100" --jq '.actions_caches[]' || {
        echo "::error::caches: cannot list the caches, see the error above; nothing was checked or deleted" >&2; return 1; }
}

# Best effort: a cache that cannot be deleted (a fork's read-only token, one already gone) must not fail a job
delete() {
    while read -r id key; do
        echo "deleting $key"
        gh cache delete "$id" </dev/null || echo "::warning::caches: could not delete $key"
    done
}

superseded() {
    start=$(gh api "repos/$GH_REPO/actions/runs/$RUN_ID" --jq .created_at) || {
        echo "::warning::caches: cannot read when this run was created, nothing deleted"; return 0; }
    list=$(gh cache list --ref "$REF" --key "$1" --limit 100 --json id,key,createdAt) || {
        echo "::warning::caches: cannot list $1, nothing deleted"; return 0; }
    # why: the old entry is worth more than none, so it goes only when the new one is there
    printf '%s' "$list" | jq -e --arg k "$2" 'any(.[]; .key == $k)' > /dev/null || {
        echo "::warning::caches: $2 is not in the list, nothing deleted"; return 0; }
    # why: only what was there before this run: a push to dev runs beside the next one (no cancel), and a newer commit's entry must
    # survive the older run finishing last, or running again later (run_started_at is the newest attempt's)
    printf '%s' "$list" | jq -r --arg k "$2" --arg t "$start" '.[] | select(.key != $k and .createdAt < $t) | "\(.id) \(.key)"' | delete
}

# why: a pull request opened before #1544 holds gradle-build- entries of its own, and a restore looks at its own ref first, so they would
# stand in for its base's until it closes. Remove this, and its call in gradle-save, once none of those is open. The first run after it saves without what they hold, so the next one builds that again, once
retired() {
    case $REF in refs/pull/*) ;; *) echo "caches: $REF is no pull request, nothing deleted"; return 0 ;; esac
    start=$(gh api "repos/$GH_REPO/actions/runs/$RUN_ID" --jq .created_at) || {
        echo "::warning::caches: cannot read when this run was created, nothing deleted"; return 0; }
    list=$(gh cache list --ref "$REF" --key "$1" --limit 100 --json id,key,createdAt) || {
        echo "::warning::caches: cannot list $1, nothing deleted"; return 0; }
    printf '%s' "$list" | jq -r --arg t "$start" '.[] | select(.createdAt < $t) | "\(.id) \(.key)"' | delete
}

# why: master reads dev's entries and a branch's run by hand saves none, so what they hold is left over from before #1544 or from a
# changed workflow; a pull request closed with a conflict gets no cache-cleanup run
sweep() {
    open=$(gh pr list --state open --limit 500 --json number --jq '[.[] | "refs/pull/\(.number)/merge"]')
    before=$(date -u -d '1 day ago' +%Y-%m-%dT%H:%M:%SZ)
    list=$(all) || return 1
    printf '%s' "$list" | jq -r --argjson open "$open" --arg t "$before" 'select((.key | startswith("gradle-")) and .created_at < $t
        and .ref != "refs/heads/dev" and (.ref as $r | $open | index($r) | not))
        | "\(.id) \(.key)"' | delete
    codeql
}

# why: CodeQL's default setup saves an overlay-base database per language on every push to dev and deletes none: 280 entries held 2.7 GB and
# pushed the total past the limit (#2316). An analysis restores the newest entry whose key starts alike, up to the commit, so only that one is read
codeql() {
    list=$(all) || return 1
    printf '%s' "$list" | jq -rs 'map(select(.key | startswith("codeql-overlay-base-database-")))
        | group_by([.ref, (.key | sub("-[0-9a-f]{40}-.*$"; ""))])[] | sort_by(.created_at)[:-1][] | "\(.id) \(.key)"' | delete
}

check() {
    limit=${CACHE_LIMIT_MB:-8000}
    list=$(all) || return 1
    list=$(printf '%s' "$list" | jq -s .)
    failed=0
    for prefix in gradle-home- android-sdk- gradle-build-configure- gradle-build-static- gradle-build-tests- gradle-build-android-tests- \
        gradle-build-goldens- gradle-build-lint-; do
        printf '%s' "$list" | jq -e --arg p "$prefix" 'any(.[]; .ref == "refs/heads/dev" and (.key | startswith($p)))' > /dev/null || {
            echo "::error::caches: dev has no $prefix entry, so its jobs start cold; run dev's last ci run that ran Gradle again"
            failed=1
        }
    done
    printf '%s' "$list" | jq -r 'group_by(.ref) | map({ref: .[0].ref, mb: (map(.size_in_bytes) | add / 1000000 | floor), n: length})
        | sort_by(-.mb)[] | "\(.mb) MB in \(.n) entries: \(.ref)"'
    # why: a total past the limit says nothing about which writer grew, so dev's entries are listed by key, without their hashes (#2316)
    printf '%s' "$list" | jq -r 'map(select(.ref == "refs/heads/dev") | .kind = (.key | sub("-[0-9a-f]{16,}.*$"; "")))
        | group_by(.kind) | map({kind: .[0].kind, mb: (map(.size_in_bytes) | add / 1000000 | floor), n: length})
        | sort_by(-.mb)[] | "dev: \(.mb) MB in \(.n) entries: \(.kind)"'
    total=$(printf '%s' "$list" | jq 'map(.size_in_bytes) | (add // 0) / 1000000 | floor')
    echo "total: $total MB, limit $limit MB"
    [ "$total" -le "$limit" ] || {
        echo "::error::caches: $total MB pass the limit of $limit MB; past 10 GB GitHub evicts dev's entries"
        failed=1
    }
    return $failed
}

case ${1:-} in
    superseded) superseded "$2" "$3" ;;
    retired) retired "$2" ;;
    sweep) sweep ;;
    codeql) codeql ;;
    check) check ;;
    *) echo "usage: $0 superseded <prefix> <key> | retired <prefix> | sweep | codeql | check" >&2; exit 2 ;;
esac
