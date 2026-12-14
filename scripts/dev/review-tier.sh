#!/bin/sh
# Decides which model review a pull request gets, from the paths its diff touches (#998), so every tool and finish.sh read the same
# answer: skip (docs other than ADRs, READMEs, string resources whose placeholders stay the same), light (agent rules, skills, scripts
# outside the gate, tests only), standard (code, and any path it does not know) or deep (decisions, formats, build and gate setup,
# security). The highest tier of any path wins. A string resource whose placeholders change counts as code, since a wrong placeholder
# crashes the app at run time.
# Prints three lines: tier=<tier>, agent=<the reviewer agent to run, empty for skip> and reason=<the deciding path>: <why>.
# Usage: sh scripts/dev/review-tier.sh <git range> | - | --pr <n>   (-: a unified diff on stdin; --pr: gh pr diff, and labels the
#        pull request review:<tier>, which only warns when it fails)
set -euf

pr=
case $#:${1:-} in
    1:-) diff=$(cat) ;;
    2:--pr) pr=$2; diff=$(gh pr diff "$pr") || { echo "review-tier.sh: cannot read the diff of #$pr" >&2; exit 1; } ;;
    1:*) diff=$(git diff --no-renames "$1") ;;
    *) echo "usage: $0 <git range> | - | --pr <n>" >&2; exit 2 ;;
esac

# The paths of the diff, both sides of a rename, then the string resources whose placeholders changed, marked "placeholders <path>".
# A string's placeholders are compared by its name; plural items, which have none, by the multiset of each file's removed and added
# items.
paths=$(printf '%s\n' "$diff" | awk '
    function holders(s,    out, list, n, i, j, t) {
        n = 0
        while (match(s, /%([0-9]+\$)?[a-zA-Z]/)) { list[++n] = substr(s, RSTART, RLENGTH); s = substr(s, RSTART + RLENGTH) }
        for (i = 2; i <= n; i++) for (j = i; j > 1 && list[j - 1] > list[j]; j--) { t = list[j]; list[j] = list[j - 1]; list[j - 1] = t }
        out = ""
        for (i = 1; i <= n; i++) out = out " " list[i]
        return out
    }
    /^diff --git / {
        a = $3; b = $4; sub(/^a\//, "", a); sub(/^b\//, "", b)
        print a; if (b != a) print b
        file = b; strings = (file ~ /\/values[^\/]*\/strings\.xml$/)
        next
    }
    /^(---|\+\+\+) / { next }
    strings && /^[-+]/ {
        side = substr($0, 1, 1); line = substr($0, 2)
        if (match(line, /name="[^"]*"/)) {
            key = file SUBSEP substr(line, RSTART + 6, RLENGTH - 7)
            if (side == "-") old[key] = holders(line); else new[key] = holders(line)
        } else if (line ~ /<item/) {
            if (side == "-") olditems[file] = olditems[file] holders(line); else newitems[file] = newitems[file] holders(line)
        }
    }
    END {
        for (key in old) if ((key in new) && old[key] != new[key]) { split(key, k, SUBSEP); bad[k[1]] = 1 }
        for (f in olditems) if (holders(olditems[f]) != holders(newitems[f])) bad[f] = 1
        for (f in newitems) if (holders(olditems[f]) != holders(newitems[f])) bad[f] = 1
        for (f in bad) print "placeholders " f
    }')

placeholders=$(printf '%s\n' "$paths" | sed -n 's/^placeholders //p')

# tier_of <path>: "<rank> <tier> <why>", rank 0 to 3
tier_of() {
    case " $(printf '%s' "$placeholders" | tr '\n' ' ') " in *" $1 "*) echo "2 standard a string's placeholders changed"; return ;; esac
    case $1 in
        docs/adr/*) echo "3 deep a decision (ADR)" ;;
        extension-api/*) echo "3 deep the versioned extension API (ADR 0004)" ;;
        */schemas/*.json | *Migration*.kt) echo "3 deep a Room schema or migration" ;;
        build-logic/* | *build.gradle.kts | settings.gradle.kts | gradle/* | gradle.properties | .editorconfig) echo "3 deep the build setup" ;;
        .github/workflows/* | .github/actions/* | scripts/ci/* | scripts/hooks/* | config/* | .gitleaks.toml) echo "3 deep the gate" ;;
        scripts/dev/finish.sh | scripts/dev/pr.sh | scripts/dev/review-tier.sh) echo "3 deep the review and merge scripts" ;;
        .claude/hooks/* | .claude/settings.json | .codex/hooks.json | .agents/roles/*) echo "3 deep the agent guards and roles" ;;
        packaging/* | */AndroidManifest.xml) echo "3 deep the sandbox and permissions" ;;
        */values*/strings.xml) echo "0 skip a string resource" ;;
        AGENTS.md | */AGENTS.md | CLAUDE.md) echo "1 light agent rules" ;;
        .agents/* | .claude/* | .codex/* | .agent-scopes.toml | skills-lock.json | .serena/*) echo "1 light agent setup" ;;
        scripts/*) echo "1 light a script outside the gate" ;;
        testing/* | */src/*Test/* | */src/test/* | *Test.kt) echo "1 light tests" ;;
        spikes/* | .gitignore | .gitattributes | .antigravityignore | .pr_agent.toml | LICENSE) echo "1 light repository files" ;;
        .agent-delegate/* | .github/ISSUE_TEMPLATE/* | .github/*.md | docs/* | *.md) echo "0 skip documentation" ;;
        *) echo "2 standard code" ;;
    esac
}

rank=-1 tier=skip reason="nothing to review"
for path in $(printf '%s\n' "$paths" | grep -v '^placeholders ' || true); do
    # shellcheck disable=SC2046 # tier_of prints the rank, the tier and the reason as words
    set -- $(tier_of "$path")
    [ "$1" -gt "$rank" ] || continue
    rank=$1 tier=$2
    shift 2
    reason="$path: $*"
done

case $tier in
    skip) agent= ;;
    standard) agent=reviewer ;;
    *) agent=reviewer-$tier ;;
esac
echo "tier=$tier"
echo "agent=$agent"
echo "reason=$reason"

if [ -n "$pr" ]; then
    others=$(for t in skip light standard deep; do [ "$t" = "$tier" ] || printf 'review:%s,' "$t"; done)
    # why: the label only shows the tier in the pull request list; finish.sh recomputes it, so a missing label never blocks
    gh pr edit "$pr" --remove-label "${others%,}" --add-label "review:$tier" > /dev/null 2>&1 ||
        echo "review-tier.sh: could not label #$pr review:$tier (gh label create review:$tier)" >&2
fi
