#!/bin/sh
# why: a report for the kotlin-standards audit on when a package of sharedUI deserves its own module (#2399). It warns and leaves the
# decision to the owner, so it always exits 0. The rule: docs/build-performance.md#feature-modules.
# Per package: production files and lines, commits that touched it in the window, and what it imports from the rest of sharedUI and the
# other feature modules (read from import lines). "(app)" is a declaration of sharedUI's root package. ui-core's packages and the
# generated resources do not count. shell is the app frame, not a feature, so it has no row.
# Usage: sh scripts/dev/feature-modules.sh [<days of history, 90 by default>]
set -eu
days=${1:-90}
case $days in '' | *[!0-9]*) echo "usage: $0 [<days of history>]" >&2; exit 0 ;; esac
cd "$(git rev-parse --show-toplevel)"
base=io.gitlab.marcosfariasdev.tyba.sharedui

# why: these stay reachable from a feature module, which depends on ui-core alone
allowed="resources $(for d in app/ui-core/src/*Main/kotlin/*/; do [ -d "$d" ] && basename "$d"; done | sort -u | tr '\n' ' ')"
packages=$(for d in app/sharedUI/src/*Main/kotlin/*/; do [ -d "$d" ] && basename "$d"; done | sort -u | grep -vx shell || true)

[ "$(git rev-parse --is-shallow-repository)" = false ] || echo "warning: shallow clone, so the commit counts may be too low" >&2
echo "sharedUI packages, commits in the last $days days"
printf '%-16s %5s %6s %7s  %s\n' package files lines commits "imports that keep it in sharedUI"
for p in $packages; do
    set -- app/sharedUI/src/*Main/kotlin/"$p"
    files=$(find "$@" -name '*.kt' | wc -l)
    lines=$(find "$@" -name '*.kt' -exec cat {} + | wc -l)
    commits=$(git log --since="$days days ago" --format=%H -- ":(glob)app/sharedUI/src/*Main/kotlin/$p/**" ":(glob)sharedUI/src/*Main/kotlin/$p/**" | wc -l)
    imports=$(find "$@" -name '*.kt' -exec cat {} + | awk -v base="$base." -v own="$p" -v allowed="$allowed" '
        BEGIN { split(allowed, a, " "); for (i in a) skip[a[i]] = 1; skip[own] = 1 }
        $1 == "import" && index($2, base) == 1 {
            n = split(substr($2, length(base) + 1), part, ".")
            name = n == 1 ? "(app)" : part[1]
            if (!(name in skip)) count[name]++
        }
        END { for (name in count) print name ":" count[name] }' | sort | tr '\n' ' ')
    printf '%-16s %5d %6d %7d  %s\n' "$p" "$files" "$lines" "$commits" "${imports:-none}"
done | sort -k3,3nr -k1,1
echo
echo "A feature moves out of sharedUI once an edit in the shell costs over 15 s (the shell_abi and shell_non_abi medians of the"
echo "build-perf workflow), and only a package with no imports above can move. The owner decides."
