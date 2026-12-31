#!/bin/sh
# Checks every tracked Markdown file: each relative link, and each `path` in backticks that starts with a top-level
# directory of the repo (or that sits next to the Markdown file, as in a skill), must name a file or directory that
# exists. CHANGELOG.md and the generated About changelog are history and are left out, and so are paths a build or a
# tool writes (any `build/` directory and the ones in `generated`). Skills pinned in skills-lock.json are left out as well:
# they are upstream copies that skills.sh rewrites on update, and their links point into the upstream repo. So are the delegated-run records in .agent-delegate/, whose paths a later
# merge can remove. Also fails on
# an ADR over 450 words, and while docs/adr/README.md is not what scripts/check/adr-index.sh prints. Prints one line per miss and exits 1 if there is any.
# Usage: sh scripts/check/docs.sh [<base ref>]
# With a base ref (CI passes the pull request's base), it passes at once when nothing it reads changed in the working tree since the
# merge base (so an uncommitted edit counts, #1047): no
# Markdown file, no deleted or renamed file (a path a doc names may be gone), no new top-level directory (it widens what counts as
# a path) and neither this script nor adr-index.sh (#482).
set -eu
cd "$(git rev-parse --show-toplevel)"

if [ $# -eq 1 ] && base=$(git merge-base "$1" HEAD); then
    reads=$(git diff --no-renames --name-status "$base" |
        awk -F'\t' '$1 == "D" || $2 ~ /\.md$/ || $2 == "scripts/check/docs.sh" || $2 == "scripts/check/adr-index.sh"')
    if [ -z "$reads" ] && [ "$(git ls-tree -d --name-only "$base")" = "$(git ls-tree -d --name-only HEAD)" ]; then
        echo "docs.sh: nothing it reads changed since $1, skipped"
        exit 0
    fi
fi

misses=$(mktemp)
trap 'rm -f "$misses"' EXIT

generated=' app/androidApp/src/release/generated '
vendored=$(sed -n 's|^    "\([^"]*\)": {$|.agents/skills/\1/|p' skills-lock.json)
tops=$(git ls-files | sed -n 's|^\([^/]*\)/.*|\1|p' | sort -u | tr '\n' ' ')
cores=$(git ls-files core | sed -n 's|^\(core/[^/]*\)/.*|\1|p' | sort -u | tr '\n' ' ')

# why: .agent-delegate/ holds records of past delegated runs (tyba-flow); a path a handoff named can be gone after a later merge
git ls-files '*.md' | grep -v -e '^CHANGELOG\.md$' -e '/composeResources/' -e '^\.agent-delegate/' | grep -vF -e "${vendored:-//none//}" | while IFS= read -r file; do
    awk -v tops=" $tops" -v cores=" $cores" -v generated="$generated" '
        /^[ \t]*(```|~~~)/ { fenced = !fenced; next }
        fenced { next }
        {
            line = $0
            while (match(line, /\]\([^)]+\)/)) {
                target = substr(line, RSTART + 2, RLENGTH - 3)
                line = substr(line, RSTART + RLENGTH)
                sub(/^</, "", target); sub(/>$/, "", target)
                sub(/[ \t].*$/, "", target)
                if (target ~ /^(https?:|mailto:|#)/) continue
                sub(/#.*$/, "", target)
                if (target != "") print NR "\tlink\t" target
            }
            line = $0
            while (match(line, /`[^`]+`/)) {
                span = substr(line, RSTART + 1, RLENGTH - 2)
                line = substr(line, RSTART + RLENGTH)
                if (span !~ /\// || span ~ /[ *?<>{}$|\\]/ || span ~ /\.\.\./) continue
                if (("/" span "/") ~ /\/build\//) continue
                first = span; sub(/\/.*$/, "", first)
                if (index(tops, " " first " ") == 0) continue
                # why: the docs also write `core/Theme.kt` for a file of a module'"'"'s own `core` package
                split(span, part, "/")
                if (first == "core" && index(cores, " core/" part[2] " ") == 0) continue
                skip = 0
                n = split(generated, g, " ")
                for (i = 1; i <= n; i++) if (index(span, g[i]) == 1) skip = 1
                if (skip) continue
                sub(/:[0-9].*$/, "", span); sub(/#.*$/, "", span); sub(/\/$/, "", span)
                print NR "\tpath\t" span
            }
        }
    ' "$file" | while IFS="$(printf '\t')" read -r n kind target; do
        case "$kind" in
            link) resolved="$(dirname "$file")/$target" ;;
            path) resolved="$target"; [ -e "$resolved" ] || resolved="$(dirname "$file")/$target" ;;
        esac
        [ -e "$resolved" ] || echo "$file:$n: $kind to a missing $target"
    done
done | sort -t: -k1,1 -k2,2n > "$misses"

for adr in docs/adr/[0-9][0-9][0-9][0-9]-*.md; do
    words=$(wc -w < "$adr" | tr -d ' ')
    [ "$words" -le 450 ] || echo "$adr: $words words, over the 450 limit; move the specification to the topic doc" >> "$misses"
done
sh scripts/check/adr-index.sh | cmp -s - docs/adr/README.md || echo "docs/adr/README.md: out of date, run sh scripts/check/adr-index.sh > docs/adr/README.md" >> "$misses"

if [ -s "$misses" ]; then
    cat "$misses"
    echo "$(wc -l < "$misses" | tr -d ' ') problems in the docs" >&2
    exit 1
fi
